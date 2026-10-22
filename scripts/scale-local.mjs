import {execFileSync} from 'node:child_process';
import {readFileSync, readdirSync, existsSync, writeFileSync, mkdtempSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {monitorEventLoopDelay} from 'node:perf_hooks';
import {createHash,createHmac} from 'node:crypto';
import {ensureMobileNode} from './mobile-node.mjs';
ensureMobileNode();
const container='supabase_db_hypou-scale-local';
async function tuneLocalRest() {
  const name='supabase_rest_hypou-scale-local';
  const [current]=JSON.parse(execFileSync('docker',['inspect',name],{encoding:'utf8'}));
  if(current.Config.Env.includes('PGRST_DB_POOL=40'))return;
  const networks=Object.keys(current.NetworkSettings.Networks);
  if(current.Mounts.length||Object.keys(current.HostConfig.PortBindings||{}).length||networks.length!==1||networks[0]!=='supabase_network_hypou-scale-local'){
    throw new Error('Unexpected disposable PostgREST configuration; refusing recreation');
  }
  const directory=mkdtempSync(join(tmpdir(),'hypou-rest-'));
  try {
    const envFile=join(directory,'environment');
    writeFileSync(envFile,[...current.Config.Env.filter(v=>!v.startsWith('PGRST_DB_POOL=')),'PGRST_DB_POOL=40'].join('\n')+'\n',{mode:0o600});
    execFileSync('docker',['stop',name],{stdio:'pipe'});
    execFileSync('docker',['rm',name],{stdio:'pipe'});
    const args=['run','--detach','--name',name,'--network',networks[0],'--env-file',envFile];
    for(const [key,value] of Object.entries(current.Config.Labels||{}))args.push('--label',`${key}=${value}`);
    if(current.Config.Entrypoint?.length)args.push('--entrypoint',current.Config.Entrypoint[0]);
    args.push(current.Config.Image,...(current.Config.Entrypoint?.slice(1)||[]),...(current.Config.Cmd||[]));
    execFileSync('docker',args,{stdio:'pipe'});
    execFileSync('docker',['restart','supabase_kong_hypou-scale-local'],{stdio:'pipe'});
    let healthy=false;
    for(let attempt=0;attempt<30;attempt++){
      const [gateway]=JSON.parse(execFileSync('docker',['inspect','supabase_kong_hypou-scale-local'],{encoding:'utf8'}));
      if(gateway.State.Health?.Status==='healthy'){healthy=true;break;}
      await new Promise(resolve=>setTimeout(resolve,1000));
    }
    if(!healthy)throw new Error('Local gateway did not become healthy after recreation');
    console.log('Disposable local PostgREST pool configured for 40 connections; production is unchanged');
  } finally {rmSync(directory,{recursive:true,force:true});}
}
function tuneLocalGateway() {
  const gateway='supabase_kong_hypou-scale-local';
  const path='/usr/local/kong/nginx.conf';
  const current=execFileSync('docker',['exec',gateway,'cat',path],{encoding:'utf8'});
  if(!/events\s*\{/.test(current))throw new Error('Unrecognized local gateway configuration');
  const configured=/worker_connections\s+\d+;/.test(current)
    ?current.replace(/worker_connections\s+\d+;/,'worker_connections 4096;')
    :current.replace(/events\s*\{/, 'events {\n    worker_connections 4096;');
  if(configured===current)return;
  execFileSync('docker',['exec','-i',gateway,'sh','-c',`cat > ${path}`],{input:configured});
  execFileSync('docker',['exec',gateway,'nginx','-t','-p','/usr/local/kong','-c','nginx.conf'],{stdio:'pipe'});
  execFileSync('docker',['exec',gateway,'nginx','-p','/usr/local/kong','-c','nginx.conf','-s','reload'],{stdio:'pipe'});
  console.log('Disposable local gateway configured for 4096 connections; production is unchanged');
}
const sql = input => execFileSync('docker',['exec','-i',container,'psql','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1','-At'],{input,encoding:'utf8',maxBuffer:4*1024*1024});
const command=process.argv[2];
if (command==='start') {
  const workdir='/tmp/hypou-scale-local';
  if (!existsSync(`${workdir}/supabase/config.toml`)) execFileSync('supabase',['init','--workdir',workdir],{stdio:'pipe'});
  const configPath=`${workdir}/supabase/config.toml`;
  writeFileSync(configPath,readFileSync(configPath,'utf8').replace('[auth.mfa.totp]\nenroll_enabled = false\nverify_enabled = false','[auth.mfa.totp]\nenroll_enabled = true\nverify_enabled = true'));
  execFileSync('supabase',['start','--workdir',workdir,'--exclude','studio,imgproxy,edge-runtime,logflare,vector,supavisor'],{stdio:'pipe',timeout:300000});
  await tuneLocalRest();
  tuneLocalGateway();
  console.log('Local Supabase ready at http://127.0.0.1:54321');
} else if (command==='tune') {
  await tuneLocalRest();
  tuneLocalGateway();
} else if (command==='storage') {
  const schemaPath=process.argv[3],bucketsPath=process.argv[4];
  if(!schemaPath||!bucketsPath)throw new Error('Provide the schema dump and bucket settings JSON');
  const policies=readFileSync(schemaPath,'utf8').match(/^CREATE POLICY .+ ON "storage"\."objects".*;$/gm)||[];
  if(!policies.length)throw new Error('No Storage policies found in the schema dump');
  const bucketResult=JSON.parse(readFileSync(bucketsPath,'utf8'));
  const buckets=JSON.stringify(bucketResult.rows).replace(/'/g,"''");
  if(!Array.isArray(bucketResult.rows)||!bucketResult.rows.length)throw new Error('No bucket settings found');
  sql(`BEGIN;
    DO $$ DECLARE p record; BEGIN FOR p IN SELECT policyname FROM pg_policies WHERE schemaname='storage' AND tablename='objects' LOOP EXECUTE format('DROP POLICY %I ON storage.objects',p.policyname); END LOOP; END $$;
    ${policies.join('\n')}
    INSERT INTO storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
      SELECT id,name,public,file_size_limit,allowed_mime_types FROM jsonb_to_recordset('${buckets}'::jsonb)
        AS b(id text,name text,public boolean,file_size_limit bigint,allowed_mime_types text[])
      ON CONFLICT(id) DO UPDATE SET public=excluded.public,file_size_limit=excluded.file_size_limit,allowed_mime_types=excluded.allowed_mime_types;
    COMMIT;`);
  console.log(`Restored ${policies.length} Storage policies and ${bucketResult.rows.length} bucket configurations in the disposable local database; no remote objects copied`);
} else if (command==='bootstrap') {
  const path=process.argv[3];
  const after=process.argv[4];
  if (!path || !/^\d{14}$/.test(after || '')) throw new Error('Use npm run db:local:bootstrap -- /tmp/public-schema.sql BASELINE_TIMESTAMP');
  // Explicitly fixed local container. Never accepts a database URL or linked project.
  sql('DROP SCHEMA public CASCADE; CREATE SCHEMA public; GRANT USAGE ON SCHEMA public TO postgres,anon,authenticated,service_role; GRANT ALL ON SCHEMA public TO postgres;');
  sql(readFileSync(path,'utf8'));
  for (const name of readdirSync('supabase/migrations').filter(n=>n.endsWith('.sql')&&n.slice(0,14)>after).sort()) {
    sql(readFileSync(`supabase/migrations/${name}`,'utf8')); console.log(`Applied ${name}`);
  }
  sql("UPDATE public.runtime_settings SET value='http://127.0.0.1:54321' WHERE name='storage_public_origin'; NOTIFY pgrst, 'reload schema';");
} else if (command==='seed') {
  sql(readFileSync('scripts/scale-fixture.sql','utf8'));
  console.log(sql("SELECT json_build_object('profiles',(SELECT count(*) FROM profiles),'items',(SELECT count(*) FROM items),'messages',(SELECT count(*) FROM messages));"));
} else if (command==='load') {
  const concurrency=Number(process.env.HYPOU_LOAD_USERS || 100);
  const seconds=Number(process.env.HYPOU_LOAD_SECONDS || 30);
  if (!Number.isInteger(concurrency)||concurrency<1||concurrency>1000||!Number.isFinite(seconds)||seconds<1||seconds>14400) throw new Error('Invalid load configuration');
  const status=JSON.parse(execFileSync('supabase',['status','--workdir','/tmp/hypou-scale-local','--output','json'],{encoding:'utf8',stdio:['ignore','pipe','ignore']}));
  const url=new URL(status.API_URL);
  if (!['127.0.0.1','localhost'].includes(url.hostname)) throw new Error('Load runner is local only');
  const uuid=value => { const h=createHash('md5').update(value).digest('hex');return `${h.slice(0,8)}-${h.slice(8,12)}-${h.slice(12,16)}-${h.slice(16,20)}-${h.slice(20)}`; };
  const encode=value=>Buffer.from(JSON.stringify(value)).toString('base64url');
  const token=user=>{const input=`${encode({alg:'HS256',typ:'JWT'})}.${encode({sub:user,role:'authenticated',aud:'authenticated',exp:Math.floor(Date.now()/1000)+seconds+300})}`;
    return `${input}.${createHmac('sha256',status.JWT_SECRET).update(input).digest('base64url')}`;};
  const samples={inbox:[],search:[],messages:[]};let failures=0;let total=0;const failureReasons={};
  const eventLoop=monitorEventLoopDelay({resolution:20});eventLoop.enable();
  const started=Date.now();
  const end=Date.now()+seconds*1000;
  const progress=setInterval(()=>console.error(JSON.stringify({phase:'progress',elapsed_seconds:Math.round((Date.now()-started)/1000),total,failures,error_rate:total?failures/total:0})),60000);
  progress.unref();
  await Promise.all(Array.from({length:concurrency},async(_,n)=>{
    const user=uuid(`scale-user-${n+1}`); const auth=token(user);let step=0;
    while(Date.now()<end){
      const kind=['inbox','search','messages'][step++%3];
      const path=kind==='inbox'?'/rest/v1/rpc/conversation_page':kind==='search'?'/rest/v1/items?select=id,name&status=eq.active&name=ilike.*fict%C3%ADcio*&limit=30':`/rest/v1/messages?select=id,created_at&conversation_id=eq.${uuid(`scale-conversation-${n+1}`)}&order=created_at.desc,id.desc&limit=50`;
      const start=performance.now();
      try{const response=await fetch(new URL(path,url),{method:kind==='inbox'?'POST':'GET',headers:{apikey:status.ANON_KEY,Authorization:`Bearer ${auth}`,'Content-Type':'application/json'},...(kind==='inbox'?{body:JSON.stringify({p_mode:'all',p_limit:30})}:{}),signal:AbortSignal.timeout(10000)});
        const rows=await response.json().catch(()=>null);if(!response.ok||!Array.isArray(rows)||rows.length===0){failures++;const code=typeof rows?.code==='string'&&/^[A-Z0-9_]{1,32}$/.test(rows.code)?`_${rows.code}`:'';const reason=response.ok?'empty_response':`http_${response.status}${code}`;failureReasons[reason]=(failureReasons[reason]||0)+1;}
      }catch(error){failures++;const code=error.cause?.code;const reason=typeof code==='string'&&/^[A-Z0-9_]{1,32}$/.test(code)?`${error.name}_${code}`:error.name||'network_error';failureReasons[reason]=(failureReasons[reason]||0)+1;}
      samples[kind].push(performance.now()-start);total++;
      await new Promise(resolve=>setTimeout(resolve,500+Math.random()*1000));
    }
  }));
  clearInterval(progress);
  eventLoop.disable();
  const metrics=Object.fromEntries(Object.entries(samples).map(([kind,values])=>{values.sort((a,b)=>a-b);return[kind,{requests:values.length,p95_ms:Math.round(values[Math.min(values.length-1,Math.floor(values.length*.95))]||0)}];}));
  console.log(JSON.stringify({scope:'LOCAL synthetic read workload; excludes media, calls and writes',runtime:{node:process.version,platform:process.platform,event_loop_p99_ms:Math.round(eventLoop.percentile(99)/1e6),event_loop_max_ms:Math.round(eventLoop.max/1e6)},concurrency,seconds,total,failures,failureReasons,error_rate:total?failures/total:1,metrics},null,2));
  if(!total||failures/total>=.01||Object.values(metrics).some(m=>m.p95_ms>1000))process.exitCode=1;
} else throw new Error('Expected start, tune, storage, bootstrap, seed or load');
