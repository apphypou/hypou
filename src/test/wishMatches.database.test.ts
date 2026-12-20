// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { expect, it } from "vitest";

const migration = (name: string) => readFileSync("supabase/migrations/" + name + ".sql", "utf8");

it("matches in either order, respects visibility, and never repeats a delivery on retry", async () => {
  const db = new PGlite();
  try {
    await db.exec(`
      create schema private; create schema auth; create role authenticated; create role anon; create role service_role;
      create function auth.uid() returns uuid language sql as $$ select current_setting('test.viewer')::uuid $$;
      create table items(id uuid primary key default gen_random_uuid(), user_id uuid, name text, category text,
        description text, status text default 'active', deleted_at timestamptz, stock_quantity int default 1, reserved_quantity int default 0, available_quantity int generated always as (stock_quantity-reserved_quantity) stored,
        updated_at timestamptz default now(), market_value bigint default 50000, location text);
      create table wishlist_items(id uuid primary key default gen_random_uuid(), user_id uuid, name text,
        category text, brand_model text, is_active boolean default true);
      create table wishlist_item_matches(id uuid primary key default gen_random_uuid(), wish_id uuid references wishlist_items on delete cascade,
        item_id uuid references items on delete cascade, created_at timestamptz default now(), unique(wish_id,item_id));
      create table item_images(item_id uuid,image_url text,position int);
      create table notifications(user_id uuid,type text,title text,body text,data jsonb);
      create table pushes(data jsonb);
      create function public.notify_push(uuid,text,text,jsonb) returns void language sql as $$ insert into public.pushes values ($4) $$;
      create table background_jobs(kind text, dedupe_key text unique,payload jsonb,constraint background_jobs_kind_check check(true));
      create function private.users_blocked(uuid,uuid) returns boolean language sql as $$ select $2='00000000-0000-0000-0000-000000000003' $$;
      create function private.is_user_suspended(uuid) returns boolean language sql as $$ select $1='00000000-0000-0000-0000-000000000004' $$;
      set test.viewer='00000000-0000-0000-0000-000000000001';
      insert into items(user_id,name) select ('00000000-0000-0000-0000-00000000000'||n)::uuid,'Câmera '||n from generate_series(1,5) n;
      insert into item_images select id,'img',0 from items;
    `);
    await db.exec(migration("20261022160000_escape_wishlist_like_wildcards"));
    await db.exec(migration("20260927125100_queue_wishlist"));
    await db.exec(migration("20261215203000_automatic_wish_matches"));
    const results = async () => (await db.query("select name from get_wish_matches() order by name")).rows;
    const counts = async () => (await db.query("select (select count(*) from notifications) n, (select count(*) from pushes) p")).rows[0];
    await db.exec("insert into wishlist_items(user_id,name) values(auth.uid(),'camera')");
    expect(await results()).toEqual([{name:"Câmera 2"},{name:"Câmera 5"}]);
    expect(await counts()).toEqual({n:1,p:1});
    await db.exec("update wishlist_items set is_active=false");
    expect(await results()).toEqual([]);
    await db.exec("update wishlist_items set is_active=true");
    expect(await counts()).toEqual({n:1,p:1});
    await db.exec(`
      insert into items(name,user_id,status) values('Câmera nova',gen_random_uuid(),'pending_moderation');
      insert into item_images select id,'img',0 from items where name='Câmera nova';
      update items set status='active' where name='Câmera nova';
    `);
    const run = "select process_wishlist_batch((payload->>'item_id')::uuid,(payload->>'item_version')::timestamptz) from background_jobs where kind='wishlist'";
    await db.exec(run);
    await db.exec(run);
    expect(await counts()).toEqual({n:2,p:2});
    expect(await results()).toHaveLength(3);
    await db.exec("update items set reserved_quantity=1 where name='Câmera nova'; update items set deleted_at=now() where name='Câmera 2'");
    expect(await results()).toEqual([{name:"Câmera 5"}]);
    await db.exec("update wishlist_items set name='bicicleta'");
    expect(await results()).toEqual([]);
    await db.exec("update wishlist_items set name='camera'; set role authenticated; set test.viewer='00000000-0000-0000-0000-000000000002'");
    expect(await results()).toEqual([]);
  } finally { await db.close(); }
},30000);
