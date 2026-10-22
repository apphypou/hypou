import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

/** Use the CLI's temporary database login without requiring a Docker daemon. */
export function dumpDatabase(file, schemas=['public','storage'], dataOnly=false) {
  const cli=process.env.HYPOU_SUPABASE_CLI||'./scripts/supabase-hypou';
  const pgDump=process.env.HYPOU_PG_DUMP||'/opt/homebrew/opt/libpq/bin/pg_dump';
  if(!existsSync(pgDump)) {
    execFileSync(cli,['db','dump','--linked','--schema',schemas.join(','),...(dataOnly?['--data-only','--use-copy']:[]),'--file',file],{stdio:['ignore','ignore','pipe'],timeout:180000});
    return;
  }
  const dryRun=execFileSync(cli,['db','dump','--linked','--schema',schemas.join(','),'--dry-run'],{encoding:'utf8',stdio:['ignore','pipe','pipe'],timeout:60000});
  // shlex only decodes assignments; it never executes the generated shell script.
  const parser=`import sys,shlex,json\nresult={}\nfor line in sys.stdin:\n if line.startswith('export PG'):\n  pair=shlex.split(line.strip())[1];key,value=pair.split('=',1);result[key]=value\nprint(json.dumps(result))`;
  const connection=JSON.parse(execFileSync('python3',['-c',parser],{input:dryRun,encoding:'utf8',stdio:['pipe','pipe','pipe']}));
  for(const key of ['PGHOST','PGPORT','PGUSER','PGPASSWORD','PGDATABASE']) if(!connection[key]) throw Error('Missing temporary database connection configuration');
  execFileSync(pgDump,[dataOnly?'--data-only':'--schema-only','--quote-all-identifiers','--role','postgres',...schemas.map(schema=>`--schema=${schema}`),'--file',file],{
    env:{...process.env,...connection,PGSSLMODE:'require',PGCONNECT_TIMEOUT:'15'},stdio:['ignore','ignore','pipe'],timeout:180000,
  });
  if(!dataOnly) {
    const schema=readFileSync(file,'utf8').replace(/^CREATE (SCHEMA|TABLE|SEQUENCE) /gm,'CREATE $1 IF NOT EXISTS ')
      .replace(/^CREATE (VIEW|FUNCTION|TRIGGER) /gm,'CREATE OR REPLACE $1 ')
      .replace(/^\\(?:un)?restrict .*$/gm,'').replace(/^SET transaction_timeout = 0;$/gm,'');
    writeFileSync(file,schema,{mode:0o600});
  }
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href) {
  if(!process.argv[2]) throw Error('Provide a local output path');
  dumpDatabase(process.argv[2]);console.log('Database schema exported without exposing credentials');
}
