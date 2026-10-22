CREATE OR REPLACE FUNCTION public.set_staff_role(p_actor uuid,p_user uuid,p_role public.app_role)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 PERFORM pg_advisory_xact_lock(hashtextextended('hypou-staff-roles',0));
 IF NOT EXISTS(SELECT 1 FROM public.user_roles WHERE user_id=p_actor AND role='admin') THEN RAISE EXCEPTION 'Forbidden'; END IF;
 IF p_actor=p_user AND p_role<>'admin' THEN RAISE EXCEPTION 'Você não pode remover seu próprio acesso de administrador'; END IF;
 IF p_role<>'admin' AND EXISTS(SELECT 1 FROM public.user_roles WHERE user_id=p_user AND role='admin')
   AND (SELECT count(*) FROM public.user_roles WHERE role='admin')<=1 THEN RAISE EXCEPTION 'O painel precisa manter ao menos um administrador'; END IF;
 DELETE FROM public.user_roles WHERE user_id=p_user AND role IN ('admin','moderator');
 IF p_role<>'user' THEN INSERT INTO public.user_roles(user_id,role) VALUES(p_user,p_role); END IF;
 INSERT INTO public.admin_audit_logs(actor_id,action,target_id,metadata)
 VALUES(p_actor,'admin_role_changed',p_user,jsonb_build_object('role',p_role));
END;
$$;
REVOKE ALL ON FUNCTION public.set_staff_role(uuid,uuid,public.app_role) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.set_staff_role(uuid,uuid,public.app_role) TO service_role;

-- A valid but previously issued JWT must not upload files while account cleanup
-- is in progress, otherwise a retry could finish while new orphan files arrive.
CREATE POLICY "Suspended users cannot upload storage" ON storage.objects AS RESTRICTIVE
 FOR INSERT TO authenticated WITH CHECK (NOT public.is_user_suspended((SELECT auth.uid())));
CREATE POLICY "Suspended users cannot update storage" ON storage.objects AS RESTRICTIVE
 FOR UPDATE TO authenticated USING (NOT public.is_user_suspended((SELECT auth.uid())))
 WITH CHECK (NOT public.is_user_suspended((SELECT auth.uid())));
