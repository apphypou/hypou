BEGIN;

CREATE OR REPLACE FUNCTION public.send_message(p_conversation_id uuid, p_content text, p_message_type text DEFAULT 'text'::text, p_media_url text DEFAULT NULL::text)
 RETURNS messages
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  _uid uuid := auth.uid();
  _message public.messages;
  _content text := btrim(COALESCE(p_content, ''), U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B');
  _media_prefix text;
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'not_authenticated'; END IF;
  IF public.is_user_suspended(_uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
  IF NOT public.is_conversation_participant(p_conversation_id) THEN RAISE EXCEPTION 'forbidden'; END IF;
  IF public.is_conversation_blocked(p_conversation_id) THEN RAISE EXCEPTION 'conversation_blocked'; END IF;
  IF NOT EXISTS(SELECT 1 FROM public.profiles WHERE user_id=_uid AND chat_terms_accepted_at IS NOT NULL) THEN RAISE EXCEPTION 'chat_terms_required'; END IF;
  IF NOT EXISTS(SELECT 1 FROM public.conversations c JOIN public.matches m ON m.id=c.match_id WHERE c.id=p_conversation_id AND m.status IN ('accepted','completed')) THEN RAISE EXCEPTION 'conversation_closed'; END IF;
  IF p_message_type NOT IN ('text', 'image', 'video', 'audio') THEN RAISE EXCEPTION 'invalid_message_type'; END IF;
  IF length(_content) > 4000 OR (p_message_type = 'text' AND length(_content) = 0) THEN
    RAISE EXCEPTION 'invalid_message_content';
  END IF;

  _media_prefix := 'chat-media-private:' || p_conversation_id::text || '/' || _uid::text || '/';
  IF p_message_type = 'text' AND p_media_url IS NOT NULL THEN RAISE EXCEPTION 'unexpected_media'; END IF;
  IF p_message_type <> 'text' AND (
    p_media_url IS NULL
    OR p_media_url NOT LIKE _media_prefix || '%'
    OR length(p_media_url) > 600
  ) THEN
    RAISE EXCEPTION 'invalid_media_path';
  END IF;

  IF p_message_type <> 'text' AND NOT EXISTS(SELECT 1 FROM storage.objects o
    WHERE o.bucket_id='chat-media-private' AND o.name=substr(p_media_url,length('chat-media-private:')+1)
      AND o.metadata->>'mimetype' LIKE p_message_type || '/%') THEN RAISE EXCEPTION 'media_not_found'; END IF;
  INSERT INTO public.messages (conversation_id, sender_id, content, message_type, media_url)
  VALUES (p_conversation_id, _uid, _content, p_message_type, p_media_url)
  RETURNING * INTO _message;
  RETURN _message;
END;
$function$;

CREATE OR REPLACE FUNCTION public.validate_profile_fields()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE avatar_path text; origin text;
BEGIN
 IF NEW.display_name IS NOT NULL AND (length(btrim(NEW.display_name,U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B')) NOT BETWEEN 1 AND 80)
  OR length(coalesce(NEW.bio,''))>500 THEN RAISE EXCEPTION 'invalid_profile_fields'; END IF;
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

CREATE OR REPLACE FUNCTION public.validate_catalogue_fields()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO 'public'
AS $function$
DECLARE cats text[]:=ARRAY['Celulares','Carros & Motos','Moda','Itens de Casa','Imóveis','Videogames','Eletrônicos','Esportes','Livros','Instrumentos','Ferramentas','Outros'];
BEGIN
 IF TG_TABLE_NAME='items' THEN
  IF length(btrim(NEW.name,U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B')) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.description,''))>5000
    OR NEW.market_value<0 OR NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_item_fields'; END IF;
 ELSIF TG_TABLE_NAME='wishlist_items' THEN
  IF length(btrim(NEW.name,U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B')) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.details,''))>500 OR length(coalesce(NEW.brand_model,''))>120
    OR (NEW.category IS NOT NULL AND NOT(NEW.category=ANY(cats))) THEN RAISE EXCEPTION 'invalid_wishlist_fields'; END IF;
 ELSIF TG_TABLE_NAME='user_categories' THEN
  IF NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_category'; END IF;
 ELSIF TG_TABLE_NAME='ratings' THEN
  IF length(coalesce(NEW.comment,''))>300 OR public.is_user_suspended(NEW.rater_id) THEN RAISE EXCEPTION 'invalid_rating'; END IF;
 END IF;
 RETURN NEW;
END; $function$;

CREATE OR REPLACE FUNCTION public.handle_new_user()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
BEGIN
 INSERT INTO public.profiles(user_id,display_name)
 VALUES(NEW.id,left(coalesce(nullif(btrim(NEW.raw_user_meta_data->>'display_name',U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B'),''),nullif(btrim(NEW.raw_user_meta_data->>'full_name',U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B'),''),'Usuário'),80));
 RETURN NEW;
END; $function$;

COMMIT;