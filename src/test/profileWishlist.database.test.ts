// @vitest-environment node
import { PGlite } from '@electric-sql/pglite';
import { readFileSync } from 'node:fs';
import { afterAll, beforeAll, expect, it } from 'vitest';
let db: PGlite;
const owner='00000000-0000-4000-8000-000000000001', viewer='00000000-0000-4000-8000-000000000002';
beforeAll(async () => {
  db = new PGlite();
  await db.exec(`CREATE ROLE authenticated; CREATE ROLE anon; CREATE SCHEMA auth;
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$ SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
    CREATE TABLE wishlist_items(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),user_id uuid,name text,category text,brand_model text,details text,is_active boolean,created_at timestamptz DEFAULT now());
    CREATE TABLE blocked_users(blocker_id uuid,blocked_id uuid); ALTER TABLE blocked_users ENABLE ROW LEVEL SECURITY;
    CREATE POLICY own_blocks ON blocked_users TO authenticated USING(blocker_id=auth.uid());
    CREATE TABLE user_suspensions(user_id uuid,lifted_at timestamptz);
    ALTER TABLE wishlist_items ENABLE ROW LEVEL SECURITY;
    CREATE POLICY own_wishes ON wishlist_items TO authenticated USING(user_id=auth.uid()) WITH CHECK(user_id=auth.uid());
    GRANT USAGE ON SCHEMA public,auth TO authenticated,anon; GRANT SELECT,INSERT,UPDATE,DELETE ON wishlist_items TO authenticated;
    INSERT INTO wishlist_items(user_id,name,category,brand_model,details,is_active) VALUES
      ('${owner}','Porsche','Carros & Motos','911','Azul',true), ('${owner}','Desejo pausado',null,null,null,false);
    SELECT set_config('request.jwt.claim.sub','${viewer}',false);`);
  await db.exec(readFileSync('supabase/migrations/20261003190000_profile_wishlist.sql','utf8'));
},30000);
afterAll(()=>db?.close());
it('reads only active public wish fields while preserving ownership of the underlying table', async () => {
  await db.exec('SET ROLE authenticated');
  const result=await db.query<{name:string;category:string;brand_model:string;details:string}>('SELECT * FROM get_profile_wishlist($1)',[owner]);
  expect(result.rows).toHaveLength(1);
  expect(result.rows[0]).toMatchObject({name:'Porsche',category:'Carros & Motos',brand_model:'911',details:'Azul'});
  expect(result.rows[0]).not.toHaveProperty('user_id');
  expect((await db.query('SELECT * FROM wishlist_items')).rows).toHaveLength(0);
  expect((await db.query('UPDATE wishlist_items SET name=\'Changed\' RETURNING id')).rows).toHaveLength(0);
  expect((await db.query('DELETE FROM wishlist_items RETURNING id')).rows).toHaveLength(0);
  await db.exec('RESET ROLE');
});
it('hides wishes when either user blocks the other and when the owner is suspended',async()=>{
  for(const [blocker,blocked] of [[owner,viewer],[viewer,owner]]) {
    await db.exec(`INSERT INTO blocked_users VALUES('${blocker}','${blocked}'); SET ROLE authenticated;`);
    expect((await db.query('SELECT * FROM get_profile_wishlist($1)',[owner])).rows).toHaveLength(0);
    await db.exec('RESET ROLE; DELETE FROM blocked_users;');
  }
  await db.exec(`INSERT INTO user_suspensions VALUES('${owner}',null); SET ROLE authenticated;`);
  expect((await db.query('SELECT * FROM get_profile_wishlist($1)',[owner])).rows).toHaveLength(0);
  await db.exec('RESET ROLE; DELETE FROM user_suspensions;');
});
it('rejects anonymous access and missing authentication',async()=>{
  await db.exec('SET ROLE anon');
  await expect(db.query('SELECT * FROM get_profile_wishlist($1)',[owner])).rejects.toThrow(/permission denied/);
  await db.exec(`RESET ROLE; SELECT set_config('request.jwt.claim.sub','',false); SET ROLE authenticated;`);
  await expect(db.query('SELECT * FROM get_profile_wishlist($1)',[owner])).rejects.toThrow(/Não autenticado/);
  await db.exec('RESET ROLE');
});
