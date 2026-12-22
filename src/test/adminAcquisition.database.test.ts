// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { expect, it } from "vitest";

it("counts distinct accounts by platform, preserves missing download data and restricts admin access", async () => {
  const db = new PGlite();
  try {
    await db.exec(`
      create role authenticated; create role anon;
      create schema auth; create schema private;
      create type public.app_role as enum ('admin','moderator');
      create function auth.uid() returns uuid language sql as $$
        select nullif(current_setting('qa.user_id',true),'')::uuid $$;
      create function private.has_role(uuid,public.app_role) returns boolean language sql as $$
        select $1='10000000-0000-4000-8000-000000000001'::uuid and $2='admin' $$;
      create table product_events(user_id uuid,event_name text,platform text,occurred_at timestamptz);
      insert into product_events values
        ('10000000-0000-4000-8000-000000000002','signup_completed',null,now()-interval '3 hours'),
        ('10000000-0000-4000-8000-000000000002','app_opened','ios',now()-interval '2 hours'),
        ('10000000-0000-4000-8000-000000000002','app_opened','ios',now()-interval '1 hour'),
        ('10000000-0000-4000-8000-000000000002','app_opened','android',now()-interval '30 minutes'),
        ('10000000-0000-4000-8000-000000000003','signup_completed',null,now()-interval '1 hour');
    `);
    await db.exec(readFileSync("supabase/migrations/20261222180000_admin_mobile_acquisition.sql", "utf8"));
    await db.exec("set role authenticated; set qa.user_id='10000000-0000-4000-8000-000000000002'");
    await expect(db.query("select * from admin_mobile_acquisition(7)")).rejects.toThrow("Forbidden");
    await expect(db.exec("insert into app_store_downloads values ('ios',current_date,3)")).rejects.toThrow(/row-level security/);
    await db.exec("set qa.user_id='10000000-0000-4000-8000-000000000001'");
    await db.exec("insert into app_store_downloads values ('ios', (now() at time zone 'America/Sao_Paulo')::date-1, 0)");
    const { rows } = await db.query("select platform,active_accounts,new_accounts,signups,downloads,download_days from admin_mobile_acquisition(7) order by platform");
    expect(rows).toEqual([
      {platform:"android",active_accounts:1,new_accounts:0,signups:0,downloads:null,download_days:0},
      {platform:"ios",active_accounts:1,new_accounts:1,signups:1,downloads:0,download_days:1},
      {platform:"unknown",active_accounts:0,new_accounts:0,signups:1,downloads:null,download_days:0},
      {platform:"web",active_accounts:0,new_accounts:0,signups:0,downloads:null,download_days:0},
    ]);
  } finally { await db.close(); }
}, 30000);
