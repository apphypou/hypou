// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { expect, it } from "vitest";

it("counts complete periods, unique sessions and full uptime history with staff authorization", async () => {
  const db = new PGlite();
  try {
    await db.exec(`
      create role anon; create role authenticated; create schema private; create schema auth;
      create function auth.uid() returns uuid language sql as $$
        select nullif(current_setting('qa.uid',true),'')::uuid $$;
      create function public.is_staff(uuid) returns boolean language sql as $$
        select $1='10000000-0000-4000-8000-000000000001' $$;
      create table profiles(user_id integer, created_at timestamptz);
      create function auth.role() returns text language sql as $$ select 'authenticated'::text $$;
      create function public.is_user_suspended(integer) returns boolean language sql as $$ select $1=8 $$;
      create table items(user_id integer, status text, deleted_at timestamptz, available_quantity int, category text, location text, created_at timestamptz,
        id uuid default gen_random_uuid(), stock_quantity int default 1, reserved_quantity int default 0,
        name text, description text, condition text,market_value int,margin_up int,margin_down int,
        moderation_reason text, moderation_reason_code text, moderation_model text, moderated_at timestamptz);
      create table matches(id integer,status text,user_a_id integer,user_b_id integer,created_at timestamptz);
      create table messages(deleted_at timestamptz);
      create table swipes(created_at timestamptz); create table reports(status text); create table waitlist(created_at timestamptz);
      create table ratings(score int, created_at timestamptz); create table nps_responses(score int,created_at timestamptz);
      create table acquisition_attribution(user_id integer, source text);
      create table marketing_spend(amount_cents int, currency text, period_start date, period_end date);
      create table product_events(event_name text,user_id integer,session_id text,occurred_at timestamptz,platform text,properties jsonb default '{}'::jsonb);
      create table uptime_checks(id serial,component text,status text,latency_ms int,checked_at timestamptz);
      insert into profiles values (1,now()-interval '1 day'),(2,now()-interval '40 days');
      insert into items(user_id,status,deleted_at,available_quantity,category,location,created_at) values (1,'active',null,1,'Som','BH',now()),(2,'active',null,0,'Som','BH',now());
      insert into matches values (1,'completed',1,2,now());
      insert into product_events(event_name,user_id,session_id,occurred_at,platform) values
        ('session_started',1,'s1',now(),'ios'),('app_opened',1,'s1',now(),'ios');
      insert into product_events(event_name,user_id,session_id,occurred_at,platform) select 'item_viewed',1,'s1',now(),'ios' from generate_series(1,1100);
      insert into product_events(event_name,user_id,session_id,occurred_at,platform,properties)
        values ('trade_completed',1,'s1',now(),'ios','{"match_id":"1"}');
      insert into uptime_checks(component,status,latency_ms,checked_at)
        select 'api','operational',1,now()-interval '1 day' from generate_series(1,501);
      insert into uptime_checks(component,status,latency_ms,checked_at)
        values ('api','major_outage',1,now()-interval '2 days');
    `);
    await db.exec(readFileSync("supabase/migrations/20261222193000_admin_metrics_source_totals.sql", "utf8"));
    await db.exec("create trigger enforce_item_moderation_status before update on items for each row execute function enforce_item_moderation_status()");
    const item = await db.query<{id:string}>("select id from items where user_id=1");
    await db.exec("set role authenticated; set qa.uid='10000000-0000-4000-8000-000000000099'");
    await expect(db.query("select admin_metrics_snapshot(7)")).rejects.toThrow("Forbidden");
    await expect(db.query("select admin_set_listing_visibility($1,false)",[item.rows[0].id])).rejects.toThrow("Forbidden");
    await db.exec("set qa.uid='10000000-0000-4000-8000-000000000001'");
    const { rows } = await db.query<{ snapshot: any }>("select admin_metrics_snapshot(7) as snapshot");
    const stats = rows[0].snapshot;
    expect(stats.validation.acquisition.signups).toBe(1);
    expect(stats.kpis.activeItems).toBe(1);
    expect(stats.validation.engagement).toMatchObject({mau:1,dau:1,interactions:1103,accessFrequency:1});
    expect(stats.funnel).toEqual({signups:1,items:1,started:1,completed:1});
    expect(stats.validation.monetization.paidUsers).toBeNull();
    const uptime = await db.query<{ result: any[] }>("select admin_uptime_summary() as result");
    expect(uptime.rows[0].result[0]).toMatchObject({component:"api",checks30d:502,operational30d:501});
    expect((await db.query("select admin_set_listing_visibility($1,false) status",[item.rows[0].id])).rows).toEqual([{status:"inactive"}]);
    expect((await db.query("select admin_set_listing_visibility($1,true) status",[item.rows[0].id])).rows).toEqual([{status:"active"}]);
    await expect(db.query("select admin_metrics_snapshot(7,'2026-01-02','2026-01-01')")).rejects.toThrow("Invalid period");
  } finally { await db.close(); }
}, 30000);
