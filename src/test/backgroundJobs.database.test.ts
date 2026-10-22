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
