// @vitest-environment node
import { beforeAll,afterAll,it,expect } from 'vitest';
import { readFileSync } from 'node:fs';
import { createTradeDatabase, resetTradeDatabase,signIn,actors,items } from './helpers/tradeDatabase';
import type { PGlite } from '@electric-sql/pglite';
let db:PGlite;
beforeAll(async()=>{
 db=await createTradeDatabase();
 await db.exec(`CREATE ROLE anon; ALTER TABLE items ADD COLUMN name text DEFAULT 'Notebook',ADD COLUMN description text,
 ADD COLUMN category text DEFAULT 'Eletrônicos',ADD COLUMN condition text,ADD COLUMN margin_up integer DEFAULT 15,
 ADD COLUMN location text,ADD COLUMN created_at timestamptz DEFAULT now(),ADD COLUMN updated_at timestamptz DEFAULT now();
 CREATE TABLE profiles(user_id uuid,location text,latitude double precision,longitude double precision);
 CREATE TABLE wishlist_items(user_id uuid,name text,category text,brand_model text,is_active boolean);
 CREATE TABLE user_categories(user_id uuid,category text);
 CREATE TABLE item_images(id uuid DEFAULT gen_random_uuid(),item_id uuid,image_url text,position integer);
 CREATE TABLE swipes(swiper_id uuid,item_id uuid,direction text,created_at timestamptz DEFAULT now());
 CREATE FUNCTION normalize_wishlist_text(text) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT lower($1) $$;`);
 await db.exec(readFileSync('supabase/migrations/20261003210000_adaptive_swap.sql','utf8'));
 await resetTradeDatabase(db);
 await db.exec(`RESET ROLE; INSERT INTO item_images(item_id,image_url,position) SELECT id,'photo',0 FROM items;
 UPDATE items SET name='Bicicleta',category='Esportes',created_at=now()-interval '1 day' WHERE id='${items.target}';
 INSERT INTO wishlist_items VALUES('${actors.proposer}','Bicicleta','Esportes',NULL,true);`);
 await signIn(db,actors.proposer);
},30000);
afterAll(()=>db?.close());
const feed=async(excluded:string[]=[])=> (await db.query<{r:any}>('SELECT adaptive_feed($1,$2::jsonb,1,$3::uuid[]) AS r',[actors.proposer,'{}',excluded])).rows[0].r;
it('unknown locations stay visible and wishes outrank the category of owned items',async()=>{
 const first=await feed();expect(first.location_known).toBe(false);expect(first.items[0].id).toBe(items.target);
 expect(first.items[0].distance_km).toBeNull();expect(first.has_more).toBe(true);
 const next=await feed([items.target]);expect(next.items[0].id).toBe(items.competing);expect(next.has_more).toBe(false);
});
it('signed-out callers cannot use the private feed, and coordinates are constrained',async()=>{
 await db.exec('RESET ROLE; SET ROLE anon');
 await expect(db.query('SELECT adaptive_feed($1)',[actors.proposer])).rejects.toThrow(/permission denied/);
 await db.exec('RESET ROLE');
 await expect(db.query('UPDATE items SET latitude=100,longitude=0 WHERE id=$1',[items.target])).rejects.toThrow(/items_valid_coordinates/);
});
