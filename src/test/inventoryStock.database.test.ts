// @vitest-environment node
import { beforeAll, beforeEach, afterAll, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import { createTradeDatabase, resetTradeDatabase, signIn, actors, items } from './helpers/tradeDatabase';
import type { PGlite } from '@electric-sql/pglite';
let db:PGlite;
beforeAll(async()=>{
 db=await createTradeDatabase();
 await db.exec(`CREATE ROLE anon; ALTER TABLE items ADD COLUMN name text DEFAULT 'Produto',ADD COLUMN description text,
 ADD COLUMN category text DEFAULT 'Eletrônicos',ADD COLUMN condition text,ADD COLUMN margin_up integer DEFAULT 15,
 ADD COLUMN location text,ADD COLUMN latitude double precision,ADD COLUMN longitude double precision,
 ADD COLUMN created_at timestamptz DEFAULT now(),ADD COLUMN updated_at timestamptz DEFAULT now(),
 ADD COLUMN moderation_reason text,ADD COLUMN moderation_reason_code text,ADD COLUMN moderation_model text,ADD COLUMN moderated_at timestamptz;
 CREATE FUNCTION auth.role() RETURNS text LANGUAGE sql STABLE AS $$ SELECT 'authenticated'::text $$;
 CREATE TABLE profiles(user_id uuid,location text,latitude double precision,longitude double precision);
 CREATE TABLE wishlist_items(user_id uuid,name text,category text,brand_model text,is_active boolean);
 CREATE TABLE user_categories(user_id uuid,category text);
 CREATE TABLE item_images(id uuid DEFAULT gen_random_uuid(),item_id uuid,image_url text,position integer);
 CREATE TABLE swipes(swiper_id uuid,item_id uuid,direction text,created_at timestamptz DEFAULT now());
 CREATE FUNCTION normalize_wishlist_text(text) RETURNS text LANGUAGE sql IMMUTABLE AS $$ SELECT lower($1) $$;`);
 await db.exec(readFileSync('supabase/migrations/20261019120000_item_inventory.sql','utf8'));
 await db.exec(readFileSync('supabase/migrations/20261022050000_release_deleted_trade_inventory.sql','utf8'));
 await db.exec('GRANT SELECT,UPDATE,INSERT ON items TO authenticated');
},30000);
afterAll(()=>db?.close());
beforeEach(async()=>{
 await db.exec('RESET ROLE; TRUNCATE trade_item_reservations');
 await resetTradeDatabase(db);
 await db.exec(`RESET ROLE; UPDATE items SET stock_quantity=5 WHERE id='${items.offered}'; UPDATE items SET stock_quantity=3 WHERE id='${items.target}';`);
 await signIn(db,actors.proposer);
});
async function offer(q=2,who=actors.proposer,item=items.offered,cash=0){
 await signIn(db,who);
 return (await db.query<{id:string}>('SELECT create_quantity_proposal($1::uuid[],$2,$3,$4::integer[]) AS id',[[item],items.target,cash,[q]])).rows[0].id;
}
async function stock(id=items.offered){return (await db.query('SELECT stock_quantity,reserved_quantity,available_quantity,status FROM items WHERE id=$1',[id])).rows[0];}
async function accept(id:string){await signIn(db,actors.owner);await db.query('SELECT accept_match($1)',[id]);}
async function complete(id:string,proposer=actors.proposer){await signIn(db,proposer);await db.query('SELECT confirm_trade_delivery($1)',[id]);await signIn(db,actors.owner);await db.query('SELECT confirm_trade_delivery($1)',[id]);}
it('persists quantities and reserves only selected units; completion keeps remaining stock active',async()=>{
 const id=await offer(2);expect((await db.query('SELECT quantity FROM match_items WHERE match_id=$1 AND side=\'a\'',[id])).rows).toEqual([{quantity:2}]);
 await accept(id);expect(await stock()).toMatchObject({stock_quantity:5,reserved_quantity:2,available_quantity:3,status:'active'});
 await signIn(db,actors.proposer);await db.query('SELECT confirm_trade_delivery($1)',[id]);expect(await stock()).toMatchObject({stock_quantity:5});
 await signIn(db,actors.owner);await db.query('SELECT confirm_trade_delivery($1)',[id]);expect(await stock()).toMatchObject({stock_quantity:3,reserved_quantity:0,available_quantity:3,status:'active'});
 await db.exec('RESET ROLE');await db.query('UPDATE matches SET status=\'completed\' WHERE id=$1',[id]);expect(await stock()).toMatchObject({stock_quantity:3});
});
it('permits parallel accepted negotiations when units remain and releases cancellation without consuming stock',async()=>{
 const first=await offer(2);await accept(first);
 const second=await offer(1,actors.outsider,items.competing);await accept(second);
 await complete(first);expect((await db.query('SELECT status FROM matches WHERE id=$1',[second])).rows).toEqual([{status:'accepted'}]);
 await signIn(db,actors.owner);await db.query('UPDATE matches SET status=\'cancelled\' WHERE id=$1',[second]);
 expect(await stock(items.target)).toMatchObject({stock_quantity:2,reserved_quantity:0,status:'active'});
});
it('exhaustion deactivates the listing and closes incompatible pending proposals; legacy clients offer one unit',async()=>{
 await db.exec(`RESET ROLE; UPDATE items SET stock_quantity=1 WHERE id='${items.target}'`);await signIn(db,actors.proposer);
 const first=(await db.query<{id:string}>('SELECT create_proposal($1::uuid[],$2,0) AS id',[[items.offered],items.target])).rows[0].id;
 const pending=await offer(1,actors.outsider,items.competing);await accept(first);await complete(first);
 expect(await stock(items.target)).toMatchObject({stock_quantity:0,reserved_quantity:0,status:'inactive'});
 expect((await db.query('SELECT status FROM matches WHERE id=$1',[pending])).rows).toEqual([{status:'cancelled'}]);
});
it('rejects invalid, excessive, fractional, duplicate and foreign quantities',async()=>{
 for(const q of [0,-1,10000,null])await expect(db.query('SELECT create_quantity_proposal($1::uuid[],$2,0,$3::integer[])',[[items.offered],items.target,[q]])).rejects.toThrow(/Quantidade/);
 await expect(offer(6)).rejects.toThrow(/Estoque insuficiente/);
 await expect(offer(1,actors.proposer,items.competing)).rejects.toThrow(/Itens inválidos/);
 await expect(db.query('SELECT create_quantity_proposal($1::uuid[],$2,0,$3::integer[])',[[items.offered,items.offered],items.target,[1,1]])).rejects.toThrow(/duplicados/);
 await expect(db.query('UPDATE items SET stock_quantity=$2::integer WHERE id=$1',[items.offered,'1.5'])).rejects.toThrow();
});
it('rejects stale acceptance and tampered reserved stock atomically',async()=>{
 const first=await offer(4);await signIn(db,actors.outsider);await db.query('UPDATE items SET stock_quantity=4 WHERE id=$1',[items.competing]);const second=await offer(4,actors.outsider,items.competing);
 // Stock changed after sending, before accepting.
 await signIn(db,actors.proposer);await db.query('UPDATE items SET stock_quantity=3 WHERE id=$1',[items.offered]);
 await expect(accept(first)).rejects.toThrow(/Estoque insuficiente/);expect(await stock(items.target)).toMatchObject({reserved_quantity:0});
 await expect(db.query('UPDATE items SET reserved_quantity=1 WHERE id=$1',[items.target])).rejects.toThrow(/gerenciada/);
 await expect(db.query('UPDATE items SET stock_quantity=10000 WHERE id=$1',[items.target])).rejects.toThrow(/items_stock_bounds/);
 await accept(second);await expect(db.query('UPDATE items SET stock_quantity=0 WHERE id=$1',[items.target])).rejects.toThrow(/items_stock_bounds/);
});
it('rejects anonymous and blocked users, and counts unit values in the minimum offer',async()=>{
 await db.exec(`RESET ROLE; UPDATE items SET market_value=25000 WHERE id='${items.target}'`);await signIn(db,actors.proposer);
 await expect(offer(2)).rejects.toThrow(/mínimo/);await expect(offer(3)).resolves.toBeTypeOf('string');
 await db.exec(`RESET ROLE; INSERT INTO blocked_users VALUES('${actors.owner}','${actors.proposer}')`);await signIn(db,actors.proposer);
 await expect(offer(3)).rejects.toThrow(/bloqueado/);
 await signIn(db,null);await expect(db.query('SELECT create_quantity_proposal($1::uuid[],$2,0,$3::integer[])',[[items.offered],items.target,[3]])).rejects.toThrow(/Não autenticado/);
});

it('keeps partially reserved listings in the feed and hides fully committed stock',async()=>{
 await db.exec(`RESET ROLE; INSERT INTO profiles(user_id) VALUES('${actors.proposer}'); INSERT INTO item_images(item_id,image_url,position) VALUES('${items.target}','photo',0);`);
 const id=await offer(2);await accept(id);await signIn(db,actors.proposer);
 const feed=async()=> (await db.query<{data:{items:{id:string}[]}}>('SELECT adaptive_feed($1) AS data',[actors.proposer])).rows[0].data.items;
 expect((await feed()).map(x=>x.id)).toContain(items.target);
 await db.exec(`RESET ROLE; UPDATE items SET stock_quantity=1 WHERE id='${items.target}'`);await signIn(db,actors.proposer);
 expect((await feed()).map(x=>x.id)).not.toContain(items.target);
 await db.exec('RESET ROLE; TRUNCATE profiles,item_images');
});
it('restocks an exhausted listing through moderation and never restores a deleted listing',async()=>{
 await db.exec(`RESET ROLE; UPDATE items SET stock_quantity=0,status='inactive' WHERE id='${items.offered}';
 CREATE TRIGGER test_moderation BEFORE UPDATE ON items FOR EACH ROW EXECUTE FUNCTION enforce_item_moderation_status();`);
 try {
  await signIn(db,actors.proposer);
  await db.query("UPDATE items SET stock_quantity=4,status='pending_moderation' WHERE id=$1",[items.offered]);
  expect(await stock()).toMatchObject({stock_quantity:4,status:'pending_moderation'});
  await db.query("UPDATE items SET status='deleted' WHERE id=$1",[items.offered]);
  await db.query("UPDATE items SET stock_quantity=8,status='pending_moderation' WHERE id=$1",[items.offered]);
  expect(await stock()).toMatchObject({stock_quantity:8,status:'deleted'});
 } finally {await db.exec('RESET ROLE; DROP TRIGGER test_moderation ON items');}
});

async function removeNegotiation(id:string){
 await db.exec('RESET ROLE');
 // The focused legacy fixture lacks the production cascade grants and foreign keys.
 await db.query('DELETE FROM messages WHERE conversation_id IN (SELECT id FROM conversations WHERE match_id=$1)',[id]);
 await db.query('DELETE FROM conversations WHERE match_id=$1',[id]);
 await db.query('DELETE FROM match_items WHERE match_id=$1',[id]);
 await db.query('DELETE FROM matches WHERE id=$1',[id]);
}
it('deleting an accepted negotiation releases both owners units without consuming stock',async()=>{
 const id=await offer(2);await accept(id);await removeNegotiation(id);
 expect(await stock()).toMatchObject({stock_quantity:5,reserved_quantity:0,available_quantity:5});
 expect(await stock(items.target)).toMatchObject({stock_quantity:3,reserved_quantity:0,available_quantity:3});
 expect((await db.query('SELECT * FROM trade_item_reservations')).rows).toEqual([]);
});
it('deletion releases only its own units and preserves another accepted negotiation',async()=>{
 const first=await offer(2);await accept(first);const second=await offer(1,actors.outsider,items.competing);await accept(second);
 await removeNegotiation(first);expect(await stock(items.target)).toMatchObject({stock_quantity:3,reserved_quantity:1,available_quantity:2});
 expect((await db.query('SELECT match_id,quantity FROM trade_item_reservations WHERE item_id=$1',[items.target])).rows).toEqual([{match_id:second,quantity:1}]);
 await complete(second,actors.outsider);expect(await stock(items.target)).toMatchObject({stock_quantity:2,reserved_quantity:0,available_quantity:2});
});
it('deleting pending, cancelled or completed history does not release or restore stock twice',async()=>{
 const pending=await offer(2);await removeNegotiation(pending);expect(await stock()).toMatchObject({stock_quantity:5,reserved_quantity:0});
 const cancelled=await offer(2);await accept(cancelled);await db.exec('RESET ROLE');await db.query("UPDATE matches SET status='cancelled' WHERE id=$1",[cancelled]);await removeNegotiation(cancelled);
 expect(await stock()).toMatchObject({stock_quantity:5,reserved_quantity:0});
 const done=await offer(2);await accept(done);await complete(done);await removeNegotiation(done);
 expect(await stock()).toMatchObject({stock_quantity:3,reserved_quantity:0});expect(await stock(items.target)).toMatchObject({stock_quantity:2,reserved_quantity:0});
});
it('repairs an orphaned counter while preserving reservations of a live negotiation',async()=>{
 const id=await offer(2);await accept(id);await db.exec('RESET ROLE');await db.query('DELETE FROM trade_item_reservations WHERE item_id=$1',[items.offered]);
 expect(await stock()).toMatchObject({reserved_quantity:2});
 await signIn(db,null);await db.exec('RESET ROLE');
 await db.exec(readFileSync('supabase/migrations/20261022050000_release_deleted_trade_inventory.sql','utf8'));
 expect(await stock()).toMatchObject({stock_quantity:5,reserved_quantity:0,available_quantity:5});
 expect(await stock(items.target)).toMatchObject({stock_quantity:3,reserved_quantity:1,available_quantity:2});
});
