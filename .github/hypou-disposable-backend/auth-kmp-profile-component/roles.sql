(
 SELECT
   (SELECT count(*)=2 AND bool_and(rolinherit AND NOT (rolcanlogin OR rolsuper OR rolbypassrls OR rolcreaterole OR rolcreatedb OR rolreplication))
    FROM pg_catalog.pg_roles WHERE rolname IN ('anon','authenticated'))
   AND (SELECT count(*)=1 AND bool_and(rolcanlogin AND rolcreaterole AND NOT (rolinherit OR rolsuper OR rolbypassrls OR rolcreatedb OR rolreplication))
        FROM pg_catalog.pg_roles WHERE rolname='supabase_auth_admin')
   AND (SELECT count(*)=1 AND bool_and(rolbypassrls AND NOT (rolcanlogin OR rolsuper))
        FROM pg_catalog.pg_roles WHERE rolname='service_role')
   AND NOT EXISTS (SELECT FROM pg_catalog.pg_auth_members
       WHERE member IN ('anon'::regrole::oid,'authenticated'::regrole::oid,'supabase_auth_admin'::regrole::oid))
   AND NOT EXISTS (SELECT FROM pg_catalog.pg_roles r WHERE r.rolname IN ('anon','authenticated','supabase_auth_admin')
       AND (pg_catalog.pg_has_role(r.oid,'service_role'::regrole::oid,'MEMBER') OR
            pg_catalog.has_schema_privilege(r.oid,'public'::regnamespace::oid,'CREATE')))
   AND NOT EXISTS (SELECT FROM (VALUES ('SELECT'),('INSERT'),('UPDATE'),('DELETE'),('TRUNCATE'),('REFERENCES'),('TRIGGER'),('MAINTAIN')) AS v(priv)
       WHERE pg_catalog.has_table_privilege('supabase_auth_admin','public.profiles'::regclass,v.priv))
   AND NOT pg_catalog.has_function_privilege('supabase_auth_admin','public.handle_new_user()'::regprocedure,'EXECUTE')
)
