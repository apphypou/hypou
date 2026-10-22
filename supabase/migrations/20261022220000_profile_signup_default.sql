CREATE OR REPLACE FUNCTION public.handle_new_user() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 INSERT INTO public.profiles(user_id,display_name)
 VALUES(NEW.id,left(coalesce(nullif(btrim(NEW.raw_user_meta_data->>'display_name'),''),nullif(btrim(NEW.raw_user_meta_data->>'full_name'),''),'Usuário'),80));
 RETURN NEW;
END; $$;
REVOKE ALL ON FUNCTION public.handle_new_user() FROM PUBLIC;
