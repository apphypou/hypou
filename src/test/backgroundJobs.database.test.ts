// @vitest-environment node
import {beforeAll,afterAll,beforeEach,it,expect} from 'vitest';
import {PGlite} from '@electric-sql/pglite';
import {readFileSync} from 'node:fs';
let db:PGlite;
beforeAll(async()=>{
  db=new PGlite();
  await db.exec('CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role;');
  await db.exec(readFileSync('supabase/migrations/20260927123000_background_jobs.sql','utf8'));
  await db.exec(readFileSync('supabase/migrations/20260927135000_bound_background_concurrency.sql','utf8'));
  await db.exec(`
    CREATE SCHEMA auth;
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE
    AS $$ SELECT nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
    CREATE TABLE public.items (
      id uuid PRIMARY KEY, user_id uuid, status text, moderation_reason text,
      moderation_reason_code text, updated_at timestamptz, deleted_at timestamptz
    );
  `);
  await db.exec(readFileSync('supabase/migrations/20261116180000_read_item_moderation_receipt.sql','utf8'));
  await db.exec('GRANT SELECT, UPDATE ON public.items TO service_role');
  await db.exec(readFileSync('supabase/migrations/20261116190000_enqueue_current_item_moderation.sql','utf8'));
},30000);
afterAll(()=>db?.close());
beforeEach(()=>db.exec("RESET ROLE; TRUNCATE background_jobs; INSERT INTO background_jobs(kind,dedupe_key,payload) VALUES('moderation','a','{}'),('moderation','b','{}');"));
it('claims disjoint batches and fences an expired worker',async()=>{
  const a=(await db.query<any>('SELECT * FROM claim_background_jobs(1)')).rows[0];
  const b=(await db.query<any>('SELECT * FROM claim_background_jobs(1)')).rows[0];
  expect(a.id).not.toBe(b.id);
  await db.query("UPDATE background_jobs SET locked_until=now()-interval '1 second' WHERE id=$1",[a.id]);
  const retry=(await db.query<any>('SELECT * FROM claim_background_jobs(1)')).rows[0];
  expect(retry.id).toBe(a.id);expect(retry.lock_token).not.toBe(a.lock_token);
  expect((await db.query<any>('SELECT finish_background_job($1,$2,true) AS ok',[a.id,a.lock_token])).rows[0].ok).toBe(false);
  expect((await db.query<any>('SELECT finish_background_job($1,$2,true) AS ok',[retry.id,retry.lock_token])).rows[0].ok).toBe(true);
  expect((await db.query<any>('SELECT status FROM background_jobs WHERE id=$1',[a.id])).rows[0].status).toBe('done');
});
it('exhausted leases become visible failures rather than stuck running',async()=>{
  await db.exec("UPDATE background_jobs SET status='running',attempts=5,locked_until=now()-interval '1 second'");
  expect((await db.query('SELECT * FROM claim_background_jobs(3)')).rows).toHaveLength(0);
  expect((await db.query<any>('SELECT status,last_error FROM background_jobs')).rows.every(r=>r.status==='failed'&&r.last_error==='lease_expired')).toBe(true);
});
it('does not let authenticated clients claim or inject jobs',async()=>{
  await db.exec('SET ROLE authenticated');
  await expect(db.query('SELECT * FROM claim_background_jobs(3)')).rejects.toThrow(/permission denied/);
  await expect(db.query("INSERT INTO background_jobs(kind,dedupe_key,payload) VALUES('moderation','evil','{}')")).rejects.toThrow(/permission denied/);
});

it('caps aggregate claims even across several workers',async()=>{
 await db.exec("INSERT INTO background_jobs(kind,dedupe_key,payload) SELECT 'moderation',n::text,'{}'::jsonb FROM generate_series(1,10) n");
 expect((await db.query('SELECT * FROM claim_background_jobs(3)')).rows).toHaveLength(3);
 expect((await db.query('SELECT * FROM claim_background_jobs(3)')).rows).toHaveLength(3);
 expect((await db.query('SELECT * FROM claim_background_jobs(3)')).rows).toHaveLength(0);
});

it('reveals only the owner’s current moderation queue and excludes failed or stale work',async()=>{
  const item='10000000-0000-4000-8000-000000000001';
  const owner='10000000-0000-4000-8000-000000000002';
  const other='10000000-0000-4000-8000-000000000003';
  await db.query("INSERT INTO items(id,user_id,status,updated_at) VALUES($1,$2,'pending_moderation','2026-11-16T18:00:00.123456+00:00')",[item,owner]);
  await db.query("INSERT INTO background_jobs(kind,dedupe_key,payload) VALUES('moderation',$1,'{}')",[
    `moderation:${item}:2026-11-16T18:00:00.123456+00:00`,
  ]);
  const read=()=>db.query('SELECT * FROM my_item_moderation_receipt($1)',[item]);
  const asUser=async(user:string)=>{
    await db.exec("SET ROLE authenticated; SET TIMEZONE TO 'America/Sao_Paulo'");
    await db.query("SELECT set_config('request.jwt.claim.sub',$1,false)",[user]);
  };
  await asUser(owner);
  expect((await read()).rows).toEqual([{
    status:'pending_moderation',moderation_reason:null,moderation_reason_code:null,queued:true,
  }]);
  await expect(db.query('SELECT * FROM background_jobs')).rejects.toThrow(/permission denied/);
  await asUser(other);
  expect((await read()).rows).toEqual([]);
  await db.exec('RESET ROLE; SET ROLE anon');
  await expect(read()).rejects.toThrow(/permission denied/);
  await db.exec("RESET ROLE; UPDATE background_jobs SET status='failed'");
  await asUser(owner);
  expect((await read()).rows).toMatchObject([{queued:false}]);
  await db.exec("RESET ROLE; UPDATE background_jobs SET status='queued'; UPDATE items SET updated_at=updated_at+interval '1 second'");
  await asUser(owner);
  expect((await read()).rows).toMatchObject([{queued:false}]);
  await db.exec("RESET ROLE; UPDATE items SET status='active',moderation_reason='Aprovado'");
  await asUser(owner);
  expect((await read()).rows).toMatchObject([{status:'active',moderation_reason:'Aprovado',queued:false}]);
});

it('enqueues only the current eligible revision and preserves a single job across retries',async()=>{
  const item='20000000-0000-4000-8000-000000000001';
  const owner='20000000-0000-4000-8000-000000000002';
  const other='20000000-0000-4000-8000-000000000003';
  const current='2026-11-16T19:00:00.123456+00:00';
  const previous='2026-11-16T19:00:00.123455+00:00';
  await db.query("INSERT INTO items(id,user_id,status,updated_at) VALUES($1,$2,'pending_moderation',$3)",[item,owner,current]);
  const enqueue=(user:string,version:string)=>db.query<{queued:boolean}>(
    'SELECT enqueue_current_item_moderation($1,$2,$3,$4) AS queued',[item,user,version,'2026-09-27'],
  ).then(result=>result.rows[0].queued);
  await db.exec('SET ROLE authenticated');
  await expect(enqueue(owner,current)).rejects.toThrow(/permission denied/);
  await db.exec('RESET ROLE; SET ROLE service_role');
  expect(await enqueue(other,current)).toBe(false);
  expect(await enqueue(owner,previous)).toBe(false);
  expect(await enqueue(owner,current)).toBe(true);
  expect(await enqueue(owner,current)).toBe(true);
  const getJobs=()=>db.query("SELECT id,status,attempts,payload FROM background_jobs WHERE payload->>'item_id'=$1",[item]).then(result=>result.rows);
  const jobs=await getJobs();
  expect(jobs).toHaveLength(1);
  expect(jobs[0]).toMatchObject({status:'queued',payload:{item_id:item,user_id:owner,item_version:current}});
  await db.query("UPDATE background_jobs SET status='failed',attempts=5 WHERE payload->>'item_id'=$1",[item]);
  expect(await enqueue(owner,current)).toBe(true);
  expect(await getJobs()).toEqual(jobs);
  await db.query("UPDATE items SET status='paused' WHERE id=$1",[item]);
  expect(await enqueue(owner,current)).toBe(false);
  expect(await getJobs()).toEqual(jobs);
});
