import { execFileSync } from 'node:child_process';
import { randomBytes, createHash } from 'node:crypto';
import { mkdir, mkdtemp, readFile, writeFile, rm } from 'node:fs/promises';
import { resolve, join } from 'node:path';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { createWriteStream } from 'node:fs';
import { encryptBackup, decryptBackup } from './backup-crypto.mjs';
import { ensureMobileNode } from './mobile-node.mjs';
import { dumpDatabase } from './db-dump.mjs';
ensureMobileNode();
const project='gfvqympaaglkplzbocbl';
const origin=`https://${project}.supabase.co`;
const base=resolve('.local/backups');
await mkdir(base,{recursive:true,mode:0o700});
const temp=await mkdtemp(join(base,'.backup-'));
const keyService='hypou-local-backup-encryption';
const secret=service=>execFileSync('security',['find-generic-password','-s',service,'-w'],{encoding:'utf8',stdio:['ignore','pipe','ignore']}).trim();
let key;
try { key=Buffer.from(secret(keyService),'base64'); }
catch {
  if(process.argv[2]==='verify') throw Error('Backup key is missing from macOS Keychain');
  key=randomBytes(32);
  // Supply the new credential over stdin, never in argv or application logs.
  execFileSync('security',['-i'],{input:`add-generic-password -a hypou -s ${keyService} -w ${key.toString('base64')}\n`,stdio:['pipe','ignore','ignore']});
  if(!Buffer.from(secret(keyService),'base64').equals(key)) throw Error('Unable to save backup encryption key');
}
if(key.length!==32) throw Error('Invalid backup encryption key');
try {
  if(process.argv[2]==='verify') {
    if(!process.argv[3]) throw Error('Provide the encrypted backup path');
    const archive=join(temp,'verified.tar');
    await decryptBackup(resolve(process.argv[3]),archive,key);
    const entries=execFileSync('tar',['-tf',archive],{encoding:'utf8'}).split('\n');
    for(const required of ['data.sql','schema.sql','manifest.json']) if(!entries.includes(`./${required}`)) throw Error(`Missing ${required}`);
    console.log(JSON.stringify({verified:true,encrypted:true,entries:entries.filter(Boolean).length}));
  } else {
    const access=secret('hypou-supabase-cli-token');
    const response=await fetch(`https://api.supabase.com/v1/projects/${project}/api-keys`,{headers:{Authorization:`Bearer ${access}`},signal:AbortSignal.timeout(30000)});
    if(!response.ok) throw Error(`Unable to authorize backup (${response.status})`);
    const keys=await response.json(); const service=keys.find(value=>value.name==='service_role')?.api_key;
    if(!service) throw Error('Backup storage credential unavailable');
    const headers={apikey:service,Authorization:`Bearer ${service}`,'Content-Type':'application/json'};
    const api=async(path,body)=>{
      const res=await fetch(origin+path,{headers,method:body?'POST':'GET',...(body?{body:JSON.stringify(body)}:{}),signal:AbortSignal.timeout(60000)});
      if(!res.ok) throw Error(`Storage backup request failed (${res.status})`);
      return res;
    };
    const snapshot=join(temp,'snapshot');await mkdir(snapshot,{mode:0o700});await mkdir(join(snapshot,'objects'),{mode:0o700});
    dumpDatabase(join(snapshot,'schema.sql'),['public','auth','storage']);
    dumpDatabase(join(snapshot,'data.sql'),['public','auth','storage'],true);
    const buckets=await (await api('/storage/v1/bucket')).json();const objects=[];
    for(const bucket of buckets) {
      const prefixes=[''];
      while(prefixes.length) {
        const prefix=prefixes.pop();let offset=0;
        for(;;) {
          const list=await (await api(`/storage/v1/object/list/${encodeURIComponent(bucket.id)}`,{prefix,limit:100,offset,sortBy:{column:'name',order:'asc'}})).json();
          for(const entry of list) {
            const name=prefix+entry.name;
            if(!entry.id) {prefixes.push(name+'/');continue;}
            const filename=createHash('sha256').update(bucket.id+'/'+name).digest('hex');
            const res=await api(`/storage/v1/object/authenticated/${encodeURIComponent(bucket.id)}/${name.split('/').map(encodeURIComponent).join('/')}`);
            await pipeline(Readable.fromWeb(res.body),createWriteStream(join(snapshot,'objects',filename),{flags:'wx',mode:0o600}));
            const bytes=await readFile(join(snapshot,'objects',filename));
            objects.push({bucket:bucket.id,name,file:filename,bytes:bytes.length,sha256:createHash('sha256').update(bytes).digest('hex'),contentType:res.headers.get('content-type')});
          }
          if(list.length<100) break;offset+=100;
        }
      }
    }
    await writeFile(join(snapshot,'manifest.json'),JSON.stringify({project,createdAt:new Date().toISOString(),buckets,objects}),{mode:0o600});
    const archive=join(temp,'snapshot.tar');execFileSync('tar',['-cf',archive,'-C',snapshot,'.'],{stdio:'pipe'});
    const output=join(base,`hypou-${new Date().toISOString().replace(/[:.]/g,'-')}.tar.aesgcm`);
    await encryptBackup(archive,output,key);
    console.log(JSON.stringify({backup:output,encrypted:true,objects:objects.length,bytes:objects.reduce((sum,o)=>sum+o.bytes,0)}));
  }
} finally { await rm(temp,{recursive:true,force:true});key.fill(0); }
