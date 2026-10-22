BEGIN;
CREATE OR REPLACE FUNCTION public.push_is_current(p_user_id uuid,p_data jsonb) RETURNS boolean
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path=public AS $$
DECLARE c public.conversations; m public.matches; sender uuid;
BEGIN
 IF NOT EXISTS(SELECT 1 FROM public.profiles WHERE user_id=p_user_id) OR public.is_user_suspended(p_user_id) THEN RETURN false; END IF;
 IF p_data->>'type' IN ('message','call') THEN
  SELECT * INTO c FROM public.conversations WHERE id::text=p_data->>'conversation_id';
  SELECT * INTO m FROM public.matches WHERE id=c.match_id;
  IF m.id IS NULL OR p_user_id NOT IN (m.user_a_id,m.user_b_id) OR m.status NOT IN ('accepted','completed') THEN RETURN false; END IF;
  sender:=CASE WHEN p_user_id=m.user_a_id THEN m.user_b_id ELSE m.user_a_id END;
  IF public.is_user_suspended(sender) OR EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=sender AND blocked_id=p_user_id) OR (blocker_id=p_user_id AND blocked_id=sender)) THEN RETURN false; END IF;
  IF p_data->>'type'='message' AND p_data->>'message_id' IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.messages WHERE id::text=p_data->>'message_id' AND deleted_at IS NULL) THEN RETURN false; END IF;
 ELSIF p_data->>'type' IN ('proposal','match') THEN
  SELECT * INTO m FROM public.matches WHERE id::text=p_data->>'match_id';
  IF m.id IS NULL OR p_user_id NOT IN (m.user_a_id,m.user_b_id) OR (p_data->>'type'='proposal' AND m.status<>'proposal') OR (p_data->>'type'='match' AND m.status<>'accepted') THEN RETURN false; END IF;
 END IF;
 RETURN true;
END; $$;
REVOKE ALL ON FUNCTION public.push_is_current(uuid,jsonb) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.push_is_current(uuid,jsonb) TO service_role;
CREATE OR REPLACE FUNCTION public.invalidate_stale_push() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 DELETE FROM public.background_jobs j WHERE j.kind='push' AND j.status IN ('queued','retry','processing')
 AND NOT public.push_is_current((j.payload->>'user_id')::uuid,coalesce(j.payload->'data','{}'));
 IF TG_TABLE_NAME='matches' THEN
 IF NEW.status<>'proposal' THEN
  DELETE FROM public.notifications WHERE type='proposal' AND data->>'match_id'=NEW.id::text;
 END IF;
 END IF;
 RETURN NEW;
END; $$;
REVOKE ALL ON FUNCTION public.invalidate_stale_push() FROM PUBLIC;
CREATE TRIGGER invalidate_stale_push AFTER INSERT ON public.blocked_users FOR EACH ROW EXECUTE FUNCTION public.invalidate_stale_push();
CREATE TRIGGER invalidate_stale_push AFTER UPDATE OF status ON public.matches FOR EACH ROW EXECUTE FUNCTION public.invalidate_stale_push();
CREATE TRIGGER invalidate_stale_push AFTER INSERT OR UPDATE ON public.user_suspensions FOR EACH ROW EXECUTE FUNCTION public.invalidate_stale_push();
CREATE TRIGGER invalidate_stale_push AFTER UPDATE OF deleted_at ON public.messages FOR EACH ROW EXECUTE FUNCTION public.invalidate_stale_push();

ALTER TABLE public.background_jobs DROP CONSTRAINT background_jobs_kind_check;
ALTER TABLE public.background_jobs ADD CONSTRAINT background_jobs_kind_check CHECK(kind IN ('moderation','wishlist','push','account_deletion','chat_media_cleanup','media_cleanup'));
CREATE OR REPLACE FUNCTION public.queue_replaced_media() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE urls text[]; u text; bucket text; path text; origin text;
BEGIN
 IF TG_TABLE_NAME='profiles' THEN
  IF OLD.avatar_url IS NOT DISTINCT FROM NEW.avatar_url THEN RETURN NEW; END IF;
  urls:=ARRAY[OLD.avatar_url];
 ELSIF TG_TABLE_NAME='item_images' THEN
  IF TG_OP='UPDATE' AND OLD.image_url IS NOT DISTINCT FROM NEW.image_url THEN RETURN NEW; END IF;
  urls:=ARRAY[OLD.image_url];
 ELSE
  IF TG_OP='UPDATE' AND row(OLD.video_url,OLD.thumbnail_url) IS NOT DISTINCT FROM row(NEW.video_url,NEW.thumbnail_url) THEN RETURN NEW; END IF;
  urls:=ARRAY[OLD.video_url,OLD.thumbnail_url];
 END IF;
 SELECT rtrim(value,'/') INTO origin FROM public.runtime_settings WHERE name='storage_public_origin';
 FOREACH u IN ARRAY urls LOOP
  FOREACH bucket IN ARRAY ARRAY['avatars','item-images','item-videos'] LOOP
   path:=NULL;
   IF left(u,length(origin||'/storage/v1/object/public/'||bucket||'/'))=origin||'/storage/v1/object/public/'||bucket||'/' THEN
    path:=substring(u FROM length(origin||'/storage/v1/object/public/'||bucket||'/')+1);
   ELSIF left(u,length(origin||'/functions/v1/item-media/'||bucket||'/'))=origin||'/functions/v1/item-media/'||bucket||'/' THEN
    path:=substring(u FROM length(origin||'/functions/v1/item-media/'||bucket||'/')+1);
   END IF;
   IF path IS NOT NULL THEN
    INSERT INTO public.background_jobs(kind,dedupe_key,payload) VALUES('media_cleanup','media-cleanup:'||gen_random_uuid(),jsonb_build_object('bucket',bucket,'media_path',split_part(path,'?',1),'user_id',split_part(path,'/',1)));
   END IF;
  END LOOP;
 END LOOP;
 RETURN NULL;
END; $$;
REVOKE ALL ON FUNCTION public.queue_replaced_media() FROM PUBLIC;
CREATE TRIGGER queue_replaced_media AFTER UPDATE OF avatar_url ON public.profiles FOR EACH ROW EXECUTE FUNCTION public.queue_replaced_media();
CREATE TRIGGER queue_replaced_media AFTER DELETE OR UPDATE ON public.item_images FOR EACH ROW EXECUTE FUNCTION public.queue_replaced_media();
CREATE TRIGGER queue_replaced_media AFTER DELETE OR UPDATE ON public.item_videos FOR EACH ROW EXECUTE FUNCTION public.queue_replaced_media();
CREATE OR REPLACE FUNCTION public.media_is_referenced(p_bucket text,p_path text) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=public AS $$
 SELECT CASE WHEN p_bucket='avatars' THEN EXISTS(SELECT 1 FROM public.profiles WHERE split_part(avatar_url,'/avatars/',2)=p_path)
 ELSE EXISTS(SELECT 1 FROM public.item_images WHERE right(image_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path)
 OR EXISTS(SELECT 1 FROM public.item_videos WHERE right(video_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path OR right(thumbnail_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path) END;
$$;
REVOKE ALL ON FUNCTION public.media_is_referenced(text,text) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.media_is_referenced(text,text) TO service_role;
COMMIT;
