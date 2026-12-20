-- Persist explicit signup consent with the profile, before email verification.
CREATE OR REPLACE FUNCTION public.handle_new_user()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
BEGIN
  INSERT INTO public.profiles (user_id, display_name, terms_accepted_at)
  VALUES (
    NEW.id,
    left(coalesce(nullif(btrim(NEW.raw_user_meta_data->>'display_name',U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B'),''),nullif(btrim(NEW.raw_user_meta_data->>'full_name',U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B'),''),'Usuário'),80),
    CASE WHEN NEW.raw_user_meta_data -> 'terms_accepted' = 'true'::jsonb THEN NEW.created_at END
  );
  RETURN NEW;
END; $function$;
