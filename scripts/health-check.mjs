import {ensureMobileNode} from './mobile-node.mjs';
ensureMobileNode();
let env=process.env;
// CI supplies the public configuration directly and needs no app dependencies.
if(!env.VITE_SUPABASE_URL||!env.VITE_SUPABASE_PUBLISHABLE_KEY){
 const {loadEnv}=await import('vite');
 env={...loadEnv('production',process.cwd(),'VITE_'),...process.env};
}
const backend=env.VITE_SUPABASE_URL;
const key=env.VITE_SUPABASE_PUBLISHABLE_KEY;
if(!backend||!key)throw new Error('Configure public Supabase environment');
const checks=[['database',`${backend}/rest/v1/items?select=id&limit=1`,{apikey:key}]];
if(process.env.HYPOU_SITE_URL) checks.push(['site',process.env.HYPOU_SITE_URL,{}]);
let failed=false;
for(const [name,url,headers] of checks){
 const start=performance.now();
 try{const response=await fetch(url,{headers,signal:AbortSignal.timeout(10000)});
  let valid=response.ok;
  if(name==='database'&&response.ok){
   const rows=await response.json().catch(()=>null);
   valid=Array.isArray(rows)&&rows.every(row=>row&&typeof row.id==='string');
  }else await response.arrayBuffer();
  console.log(JSON.stringify({name,status:response.status,valid,duration_ms:Math.round(performance.now()-start)}));if(!valid)failed=true;
 }catch{failed=true;console.log(JSON.stringify({name,error:'unavailable'}));}
}
if(failed)process.exitCode=1;
