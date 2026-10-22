// @vitest-environment node
import {PGlite} from '@electric-sql/pglite';
import {beforeAll,afterAll,it,expect} from 'vitest';
import {readFileSync} from 'node:fs';
let db:PGlite;
const user='00000000-0000-4000-8000-000000000001';
beforeAll(async()=>{
 db=new PGlite();await db.exec(`CREATE ROLE anon;CREATE ROLE authenticated;CREATE SCHEMA auth;
 CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$ SELECT '${user}'::uuid $$;
 CREATE TABLE items(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),user_id uuid,name text,description text,category text,condition text,
 market_value integer,margin_up integer,margin_down integer,location text,status text,created_at timestamptz,updated_at timestamptz);
 CREATE TABLE item_images(id uuid DEFAULT gen_random_uuid(),item_id uuid,image_url text,position integer);
 CREATE TABLE swipes(swiper_id uuid,item_id uuid);
 CREATE TABLE blocked_users(blocker_id uuid,blocked_id uuid);
 INSERT INTO items(user_id,name,category,market_value,margin_up,margin_down,status,created_at)
 VALUES('${user}','own-1','a',10000,15,10,'active',now()),('${user}','own-2','b',20000,30,30,'active',now()),('${user}','own-3','b',6000,20,20,'active',now());
 INSERT INTO items(user_id,name,category,market_value,margin_up,margin_down,status,created_at)
 SELECT md5('owner-'||(n%5))::uuid,'candidate-'||n,CASE WHEN n%3=0 THEN 'a' ELSE 'b' END,1000+(n*791)%30000,15,10,
 CASE WHEN n%17=0 THEN 'inactive' ELSE 'active' END,'2026-01-01'::timestamptz+n*interval '1 minute' FROM generate_series(1,400) n;
 INSERT INTO swipes SELECT '${user}',id FROM items WHERE name IN('candidate-1','candidate-398');
 INSERT INTO blocked_users VALUES('${user}',md5('owner-4')::uuid);
 `);
 await db.exec(readFileSync('supabase/migrations/20260602182729_d9360846-1f00-4ff4-8dd4-7b03064b008f.sql','utf8').replace(/recommended_items/g,'recommended_items_reference'));
 await db.exec(readFileSync('supabase/migrations/20260927134000_indexed_recommendation_candidates.sql','utf8'));
},30000);
afterAll(()=>db?.close());
it.each([1,10,50,100])('preserves ranking, exclusions and match counts for a limit of %i',async limit=>{
 const before=await db.query('SELECT id,relevance_score,matched_item_id,matched_items_count FROM recommended_items_reference($1,$2)',[user,limit]);
 const after=await db.query('SELECT id,relevance_score,matched_item_id,matched_items_count FROM recommended_items($1,$2)',[user,limit]);
 expect(after.rows).toEqual(before.rows);
});
it('rejects a request for another user',async()=>{
 await expect(db.query('SELECT * FROM recommended_items($1,10)',['00000000-0000-4000-8000-000000000002'])).rejects.toThrow(/Unauthorized/);
});
