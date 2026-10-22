-- Existing profiles can accept chat terms or update an avatar before correcting legacy text.
CREATE OR REPLACE FUNCTION public.validate_profile_fields()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE avatar_path text; origin text;
BEGIN
 IF TG_OP='INSERT' OR NEW.display_name IS DISTINCT FROM OLD.display_name THEN
  IF NEW.display_name IS NULL OR length(btrim(NEW.display_name,U&'\0009\000A\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF')) NOT BETWEEN 1 AND 80 THEN RAISE EXCEPTION 'invalid_profile_fields'; END IF;
 END IF;
 IF (TG_OP='INSERT' OR NEW.bio IS DISTINCT FROM OLD.bio) AND length(coalesce(NEW.bio,''))>500 THEN RAISE EXCEPTION 'invalid_profile_fields'; END IF;
 IF NEW.avatar_url IS NOT NULL AND (TG_OP='INSERT' OR NEW.avatar_url IS DISTINCT FROM OLD.avatar_url) THEN
  SELECT rtrim(value,'/') INTO origin FROM public.runtime_settings WHERE name='storage_public_origin';
  avatar_path := origin || '/storage/v1/object/public/avatars/'||NEW.user_id||'/';
  IF NEW.avatar_url !~ '^https?://[^/]+/storage/v1/object/public/avatars/'
    OR origin IS NULL OR left(NEW.avatar_url,length(avatar_path))<>avatar_path
    OR NEW.avatar_url !~ '/[A-Za-z0-9_-]+[.](jpg|jpeg|png|webp|heic|heif)([?].*)?$' THEN RAISE EXCEPTION 'invalid_avatar_url'; END IF;
  IF NOT EXISTS(SELECT 1 FROM storage.objects o WHERE bucket_id='avatars' AND name=split_part(split_part(NEW.avatar_url,'/avatars/',2),'?',1)) THEN RAISE EXCEPTION 'avatar_not_found'; END IF;
 END IF;
 RETURN NEW;
END; $function$;
