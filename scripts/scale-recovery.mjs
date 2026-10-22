import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {mkdtempSync,openSync,closeSync,rmSync,statSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomUUID} from 'node:crypto';
import {ensureMobileNode} from './mobile-node.mjs';
ensureMobileNode();

// Fixed synthetic fixture only. No URL, linked project, or destination override.
const container='supabase_db_hypou-scale-local';
const restored=`hypou_recovery_${randomUUID().replaceAll('-','')}`;
const directory=mkdtempSync(join(tmpdir(),'hypou-recovery-'));
const backup=join(directory,'database.dump');
const sql=(db,query)=>execFileSync('docker',['exec','-i',container,'psql','-U','postgres','-d',db,'-v','ON_ERROR_STOP=1','-At'],{input:query,encoding:'utf8',maxBuffer:1024*1024});
const identifier=s=>'"'+s.replaceAll('"','""')+'"';
let tables;
const fingerprint=db=>{
 const result={};
 for(const table of tables){
  result[table]=JSON.parse(sql(db,`SELECT json_build_object('rows',count(*),'digest',md5(COALESCE(string_agg(digest,'' ORDER BY digest),'')))
   FROM (SELECT md5(to_jsonb(t)::text) AS digest FROM ${table} t) hashes;`));
 }
 return result;
};
const authorization=db=>JSON.parse(sql(db,`SELECT json_build_object(
 'policies',(SELECT json_agg(p ORDER BY schemaname,tablename,policyname) FROM pg_policies p WHERE schemaname IN ('public','storage')),
 'rls',(SELECT json_agg(json_build_array(n.nspname,c.relname,c.relrowsecurity,c.relforcerowsecurity) ORDER BY n.nspname,c.relname)
 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname IN ('public','storage') AND c.relkind='r'),
 'grants',(SELECT json_agg(to_jsonb(g)-'table_catalog' ORDER BY table_schema,table_name,grantee,privilege_type) FROM information_schema.role_table_grants g
 WHERE table_schema IN ('public','storage')));`));
let created=false;
try{
 tables=JSON.parse(sql('postgres',`SELECT json_agg(format('%I.%I',schemaname,tablename) ORDER BY schemaname,tablename)
  FROM pg_tables WHERE schemaname IN ('auth','public','storage');`));
 const source=fingerprint('postgres');
 assert.ok(source['public.profiles'].rows>=10000&&source['public.items'].rows>=100000&&source['public.messages'].rows>=1000000,'Seed the synthetic scale fixture first');
 const access=authorization('postgres');
 const started=performance.now();
 const fd=openSync(backup,'wx',0o600);
 try{execFileSync('docker',['exec',container,'pg_dump','-U','postgres','-d','postgres','--format=custom','--schema=auth','--schema=public','--schema=storage'],{stdio:['ignore',fd,'pipe']});}finally{closeSync(fd);}
 const backupMs=Math.round(performance.now()-started);
 sql('postgres',`CREATE DATABASE ${identifier(restored)} TEMPLATE template0;`);created=true;
 sql(restored,`DROP SCHEMA public; CREATE SCHEMA extensions;
 CREATE EXTENSION pg_trgm WITH SCHEMA extensions;
 CREATE EXTENSION pgcrypto WITH SCHEMA extensions;
 CREATE EXTENSION "uuid-ossp" WITH SCHEMA extensions;`);
 const restoreStarted=performance.now();
 const input=openSync(backup,'r');
 try{execFileSync('docker',['exec','-i',container,'pg_restore','-U','supabase_admin','-d',restored,'--exit-on-error'],{stdio:[input,'pipe','pipe'],encoding:'utf8'});}finally{closeSync(input);}
 const restoreMs=Math.round(performance.now()-restoreStarted);
 assert.deepEqual(fingerprint(restored),source,'Restored table contents differ');
 assert.deepEqual(authorization(restored),access,'Restored policies, grants or RLS differ');
 for(const user of [1,3]){
  const count=Number(sql(restored,`BEGIN; SET LOCAL ROLE authenticated;
   SELECT set_config('request.jwt.claim.sub',md5('scale-user-${user}')::uuid::text,true);
   SELECT count(*) FROM public.messages WHERE conversation_id=md5('scale-conversation-1')::uuid; ROLLBACK;`).trim().split('\n').at(-2));
  assert.ok(user===1?count>0:count===0,'Restored message authorization failed');
 }
 console.log(JSON.stringify({scope:'LOCAL synthetic database restore; excludes Storage object bytes, Vault secrets and production recovery',tables:tables.length,backup_bytes:statSync(backup).size,backup_ms:backupMs,restore_ms:restoreMs,contents_and_permissions:'PASS',participant_and_outsider:'PASS'},null,2));
}finally{
 try{if(created)sql('postgres',`DROP DATABASE ${identifier(restored)} WITH (FORCE);`);}
 finally{rmSync(directory,{recursive:true,force:true});}
}
