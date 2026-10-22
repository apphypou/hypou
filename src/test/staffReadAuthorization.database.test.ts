// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { expect, it } from "vitest";

it("evaluates staff authorization once per read while preserving MFA and user isolation", async () => {
  const db = new PGlite();
  try {
    await db.exec(`
      CREATE ROLE authenticated;
      CREATE SCHEMA auth;
      CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$
        SELECT current_setting('request.jwt.claim.sub',true)::uuid
      $$;
      CREATE TYPE public.app_role AS ENUM ('user','admin','moderator');
      CREATE TABLE public.user_roles(user_id uuid, role public.app_role);
      INSERT INTO public.user_roles VALUES ('00000000-0000-0000-0000-000000000001','admin');
      CREATE SEQUENCE public.staff_checks;
      CREATE TABLE public.messages(id integer);
      CREATE TABLE public.items(id integer);
      INSERT INTO public.messages SELECT generate_series(1,1000);
      INSERT INTO public.items SELECT generate_series(1,1000);
      ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
      ALTER TABLE public.items ENABLE ROW LEVEL SECURITY;
      GRANT USAGE ON SCHEMA public,auth TO authenticated;
      GRANT SELECT ON public.messages,public.items TO authenticated;
    `);
    await db.exec(readFileSync("supabase/migrations/20260927125000_restore_staff_mfa.sql", "utf8"));
    // Instrument the existing authorization function without changing its decision.
    await db.exec(`
      ALTER FUNCTION public.is_staff(uuid) RENAME TO actual_is_staff;
      CREATE FUNCTION public.is_staff(user_id uuid) RETURNS boolean LANGUAGE plpgsql STABLE
        SECURITY DEFINER SET search_path=public AS $$ BEGIN
          PERFORM nextval('public.staff_checks');
          RETURN public.actual_is_staff(user_id);
        END $$;
      CREATE POLICY "Staff can view messages" ON public.messages FOR SELECT TO authenticated
        USING (public.is_staff((SELECT auth.uid())));
      CREATE POLICY "Staff can view items" ON public.items FOR SELECT TO authenticated
        USING (public.is_staff((SELECT auth.uid())));
    `);
    await db.exec(`SET ROLE authenticated;
      SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',false);
      SELECT set_config('request.jwt.claims','{"aal":"aal2"}',false);`);
    expect((await db.query("SELECT count(*)::int AS count FROM public.messages")).rows).toEqual([{count:1000}]);
    await db.exec("RESET ROLE");
    expect((await db.query("SELECT last_value::int AS calls FROM public.staff_checks")).rows).toEqual([{calls:1000}]);
    await db.exec(readFileSync("supabase/migrations/20260928120000_cache_staff_read_authorization.sql", "utf8"));
    for (const [user, aal, expected] of [[1,"aal1",0],[1,"aal2",1000],[2,"aal2",0]] as const) {
      for (const table of ["messages", "items"]) {
        await db.exec(`RESET ROLE; ALTER SEQUENCE public.staff_checks RESTART WITH 1;
          SET ROLE authenticated;
          SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-${String(user).padStart(12,"0")}',false);
          SELECT set_config('request.jwt.claims','{"aal":"${aal}"}',false);`);
        const result = await db.query<{ count: number }>(`SELECT count(*)::int AS count FROM public.${table}`);
        expect(result.rows[0].count).toBe(expected);
        await db.exec("RESET ROLE");
        expect((await db.query<{ last_value: number; is_called: boolean }>("SELECT last_value::int,is_called FROM public.staff_checks")).rows)
          .toEqual([{last_value:1,is_called:true}]);
      }
    }
  } finally {
    await db.close();
  }
}, 30_000);
