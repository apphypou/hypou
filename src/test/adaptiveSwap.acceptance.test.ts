// @vitest-environment node
import { afterAll, beforeAll, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import { createTradeDatabase, resetTradeDatabase, signIn, actors, items } from './helpers/tradeDatabase';
import type { PGlite } from '@electric-sql/pglite';
let db: PGlite;
const migration = 'supabase/migrations/20261003210000_adaptive_swap.sql';
beforeAll(async () => {
 db = await createTradeDatabase();
 await db.exec(`CREATE ROLE anon;
 ALTER TABLE items ADD COLUMN name text DEFAULT 'Produto', ADD COLUMN description text,
 ADD COLUMN category text DEFAULT 'Eletrônicos', ADD COLUMN condition text,
 ADD COLUMN margin_up integer DEFAULT 15, ADD COLUMN location text,
 ADD COLUMN created_at timestamptz DEFAULT now(), ADD COLUMN updated_at timestamptz DEFAULT now();
 CREATE TABLE profiles(user_id uuid PRIMARY KEY, location text, latitude double precision, longitude double precision);
 CREATE TABLE user_categories(user_id uuid,category text);
 CREATE TABLE wishlist_items(user_id uuid,name text,category text,brand_model text,is_active boolean);
 CREATE TABLE item_images(id uuid DEFAULT gen_random_uuid(),item_id uuid,image_url text,position integer);
 CREATE TABLE swipes(swiper_id uuid,item_id uuid,direction text,created_at timestamptz DEFAULT now());
 CREATE FUNCTION normalize_wishlist_text(text) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT lower($1) $$;`);
 await db.exec(readFileSync(migration, 'utf8'));
}, 30000);
afterAll(() => db?.close());
const feed = async (extra = {}) => {
 const r = await db.query<{ result: { items: Array<{id:string;user_id:string;matched_item_id:string|null;distance_km:number|null}>; expanded:boolean; has_more:boolean } }>(
 'SELECT adaptive_feed($1,$2::jsonb,30,$3::uuid[]) AS result',[actors.proposer,JSON.stringify(extra),[]]);
 return r.rows[0].result;
};
it('expands a sparse region, prefers nearby products and respects filters before limiting', async () => {
 await resetTradeDatabase(db);
 await db.exec(`RESET ROLE; TRUNCATE profiles,item_images,user_categories,wishlist_items,swipes;
 INSERT INTO profiles VALUES ('${actors.proposer}','São Paulo',-23.55,-46.63);
 UPDATE items SET latitude=-23.56,longitude=-46.64 WHERE id='${items.target}';
 UPDATE items SET latitude=-3.1,longitude=-60.0 WHERE id='${items.competing}';
 INSERT INTO item_images(item_id,image_url,position) SELECT id,'photo',0 FROM items;`);
 await signIn(db,actors.proposer);
 const result=await feed();
 expect(result.items.map(i=>i.id)).toEqual([items.target,items.competing]);
 expect(result.expanded).toBe(true);
 expect((await feed({min:11000})).items).toEqual([]);
});
it('increasing local supply makes local products dominate, with different owners', async () => {
 await db.exec(`RESET ROLE;
 INSERT INTO items(id,user_id,status,market_value,latitude,longitude)
 SELECT md5('local-item-'||n)::uuid,md5('local-owner-'||n)::uuid,'active',10000,-23.56,-46.64 FROM generate_series(1,40)n;
 INSERT INTO item_images(item_id,image_url,position) SELECT id,'photo',0 FROM items WHERE NOT EXISTS(SELECT 1 FROM item_images im WHERE im.item_id=items.id);`);
 await signIn(db,actors.proposer);
 const result=await feed();
 expect(result.expanded).toBe(false);
 expect(result.items).toHaveLength(30);
 expect(result.items.every(i=>i.distance_km!==null && i.distance_km<25)).toBe(true);
 expect(new Set(result.items.map(i=>i.user_id)).size).toBe(30);
 expect(result.has_more).toBe(true);
});
it('excludes both directions of blocks, suspensions and recently dismissed products', async () => {
 await db.exec(`RESET ROLE; INSERT INTO blocked_users VALUES('${actors.owner}','${actors.proposer}');
 INSERT INTO user_suspensions VALUES('${actors.outsider}',NULL);
 INSERT INTO swipes(swiper_id,item_id,direction) VALUES('${actors.proposer}',md5('local-item-1')::uuid,'dislike');`);
 await signIn(db,actors.proposer);
 const result=await feed();
 expect(result.items.some(i=>i.id===items.target || i.id===items.competing || i.id=== 'e3f')).toBe(false);
 const swiped=(await db.query<{item_id:string}>('SELECT item_id FROM swipes')).rows[0].item_id;
 expect(result.items.some(i=>i.id===swiped)).toBe(false);
 await expect(db.query('SELECT adaptive_feed($1,$2::jsonb,30,$3::uuid[])',[actors.owner,'{}',[]])).rejects.toThrow(/Unauthorized/);
});
it('compatibility obeys the target minimum, and cash remains possible', async () => {
 await resetTradeDatabase(db);
 await db.exec(`RESET ROLE; UPDATE items SET market_value=11000 WHERE id='${items.target}';`);
 await signIn(db,actors.proposer);
 expect((await feed()).items.find(i=>i.id===items.target)?.matched_item_id).toBeNull();
 await expect(db.query('SELECT create_proposal($1::uuid[],$2,0)',[[items.offered],items.target])).rejects.toThrow(/mínimo/);
 const r=await db.query<{id:string}>('SELECT create_proposal($1::uuid[],$2,1000) AS id',[[items.offered],items.target]);
 expect((await db.query('SELECT cash_amount_cents FROM matches WHERE id=$1',[r.rows[0].id])).rows).toEqual([{cash_amount_cents:1000}]);
});
it('acceptance reserves every involved item and rejects stale or conflicting offers', async () => {
 await resetTradeDatabase(db);
 const a=await db.query<{id:string}>('SELECT create_proposal($1::uuid[],$2,0) AS id',[[items.offered],items.target]);
 await signIn(db,actors.outsider);
 const b=await db.query<{id:string}>('SELECT create_proposal($1::uuid[],$2,0) AS id',[[items.competing],items.target]);
 await signIn(db,actors.owner);
 await db.query('SELECT accept_match($1)',[a.rows[0].id]);
 await expect(db.query('SELECT accept_match($1)',[b.rows[0].id])).rejects.toThrow(/comprometido/);
 expect((await db.query("SELECT count(*)::int AS count FROM matches WHERE status='accepted'")).rows).toEqual([{count:1}]);
 await resetTradeDatabase(db);
 const c=await db.query<{id:string}>('SELECT create_proposal($1::uuid[],$2,0) AS id',[[items.offered],items.target]);
 await db.exec(`RESET ROLE; UPDATE items SET status='pending_moderation' WHERE id='${items.offered}';`);
 await signIn(db,actors.owner);
 await expect(db.query('SELECT accept_match($1)',[c.rows[0].id])).rejects.toThrow(/indisponível/);
 expect((await db.query('SELECT status FROM matches WHERE id=$1',[c.rows[0].id])).rows).toEqual([{status:'proposal'}]);
});
