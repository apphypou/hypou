-- Scalar boolean expression; use only inside the existing isolated transaction.
-- Empty/missing/drifted default rows or physical object ACLs must never match.
(
WITH
  owner_role(id) AS (VALUES ('supabase_admin'::regrole::oid)),
  named(id) AS (VALUES ('postgres'::regrole::oid),('anon'::regrole::oid),
                       ('authenticated'::regrole::oid),('service_role'::regrole::oid)),
  rights(kind,priv) AS (VALUES ('r','SELECT'),('r','INSERT'),('r','UPDATE'),('r','DELETE'),
    ('r','TRUNCATE'),('r','REFERENCES'),('r','TRIGGER'),('r','MAINTAIN'),('f','EXECUTE')),
  creator_defaults AS (
    SELECT d.defaclnamespace AS ns, d.defaclobjtype::text AS kind, d.defaclacl AS acl
    FROM pg_catalog.pg_default_acl d, owner_role o
    WHERE d.defaclrole=o.id AND d.defaclnamespace IN (0,'public'::regnamespace::oid)
      AND d.defaclobjtype IN ('r','f')
  ),
  objects AS (
    SELECT 'r'::text AS kind, c.relacl AS acl FROM pg_catalog.pg_class c,owner_role o
    WHERE c.oid='public.profiles'::regclass AND c.relkind='r' AND c.relowner=o.id
      AND c.relrowsecurity AND NOT c.relforcerowsecurity
      AND NOT EXISTS (SELECT FROM pg_catalog.pg_policy WHERE polrelid=c.oid)
      AND NOT EXISTS (SELECT FROM pg_catalog.pg_attribute WHERE attrelid=c.oid AND attacl IS NOT NULL)
    UNION ALL
    SELECT 'f',p.proacl FROM pg_catalog.pg_proc p,owner_role o
    WHERE p.oid='public.handle_new_user()'::regprocedure AND p.proowner=o.id
  ),
  expected(source,kind,grantor,grantee,privilege_type,is_grantable) AS (
    SELECT 'schema-default'::text,r.kind,o.id,n.id,r.priv,false FROM rights r,owner_role o,named n
    UNION ALL
    SELECT 'object',r.kind,o.id,g.id,r.priv,false FROM rights r,owner_role o,
      (SELECT id FROM named UNION ALL SELECT id FROM owner_role) g
  ),
  physical(source,kind,acl) AS (
    SELECT 'schema-default'::text,kind,acl FROM creator_defaults WHERE ns='public'::regnamespace::oid
    UNION ALL SELECT 'object',kind,acl FROM objects
  ),
  actual AS (
    SELECT p.source,p.kind,a.grantor,a.grantee,a.privilege_type,a.is_grantable
    FROM physical p CROSS JOIN LATERAL pg_catalog.aclexplode(p.acl) a
  )
SELECT current_user='supabase_admin' AND current_database()='postgres'
  AND current_setting('server_version_num')='170012'
  AND (SELECT count(*)=2 AND count(*) FILTER(WHERE ns=0)=0 FROM creator_defaults)
  AND (SELECT count(*)=4 AND count(acl)=4
       AND bool_and(cardinality(acl)=CASE source WHEN 'schema-default' THEN 4 ELSE 5 END)
       FROM physical)
  AND NOT EXISTS ((TABLE expected EXCEPT ALL TABLE actual)
        UNION ALL (TABLE actual EXCEPT ALL TABLE expected))
)
