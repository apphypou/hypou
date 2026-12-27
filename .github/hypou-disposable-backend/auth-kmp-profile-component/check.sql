DO $check$ BEGIN
 IF NOT EXISTS (SELECT FROM pg_class c JOIN pg_constraint f ON f.conrelid=c.oid
  WHERE c.oid='public.profiles'::regclass AND c.relkind='r' AND c.relrowsecurity
  AND c.relowner=current_user::regrole AND NOT EXISTS(SELECT FROM pg_policy WHERE polrelid=c.oid)
  AND NOT EXISTS(SELECT FROM aclexplode(coalesce(c.relacl,acldefault('r',c.relowner))) a WHERE a.grantee<>c.relowner)
  AND f.contype='f' AND f.confrelid='auth.users'::regclass AND f.confdeltype='c'
  AND f.conkey=ARRAY[(SELECT attnum FROM pg_attribute WHERE attrelid=c.oid AND attname='user_id')]
  AND f.confkey=ARRAY[(SELECT attnum FROM pg_attribute WHERE attrelid=f.confrelid AND attname='id')]
  AND EXISTS(SELECT FROM pg_constraint u WHERE u.conrelid=c.oid AND u.contype='u' AND u.conkey=f.conkey)
  AND EXISTS(SELECT FROM pg_attribute WHERE attrelid=c.oid AND attname='terms_accepted_at' AND atttypid='timestamptz'::regtype AND NOT attnotnull)
 ) OR NOT EXISTS (SELECT FROM pg_proc x JOIN pg_trigger t ON t.tgfoid=x.oid
  WHERE x.oid='public.handle_new_user()'::regprocedure AND x.proowner=current_user::regrole
  AND x.prosecdef AND x.prolang=(SELECT oid FROM pg_language WHERE lanname='plpgsql')
  AND x.prorettype='trigger'::regtype AND x.proconfig=ARRAY['search_path=public']
  AND encode(sha256(convert_to(x.prosrc,'UTF8')),'hex')='bb3c79c4539c07ac5023ad83f2ac1567ccac8898264baeee6875ed29fb0c7cea'
  AND NOT EXISTS(SELECT FROM aclexplode(coalesce(x.proacl,acldefault('f',x.proowner))) a WHERE a.grantee<>x.proowner)
  AND t.tgname='on_auth_user_created' AND t.tgrelid='auth.users'::regclass AND t.tgtype=5 AND t.tgenabled='O' AND NOT t.tgisinternal
 ) OR EXISTS (SELECT FROM public.profiles)
 THEN RAISE EXCEPTION 'fixture projection mismatch'; END IF;
END $check$;
COMMIT;
