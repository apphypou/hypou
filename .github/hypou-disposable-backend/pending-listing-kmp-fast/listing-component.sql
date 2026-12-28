CREATE TABLE public.item_images (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  item_id UUID NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  image_url TEXT NOT NULL,
  position INTEGER NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.item_images ENABLE ROW LEVEL SECURITY;

-- Helper function to check item ownership (avoids RLS recursion)
CREATE OR REPLACE FUNCTION public.is_item_owner(_item_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (SELECT 1 FROM public.items WHERE id = _item_id AND user_id = auth.uid());
$$;

CREATE POLICY "Anyone can view item images" ON public.item_images FOR SELECT USING (true);
CREATE POLICY "Item owner can insert images" ON public.item_images FOR INSERT WITH CHECK (public.is_item_owner(item_id));
CREATE POLICY "Item owner can update images" ON public.item_images FOR UPDATE USING (public.is_item_owner(item_id));
CREATE POLICY "Item owner can delete images" ON public.item_images FOR DELETE USING (public.is_item_owner(item_id));

CREATE TABLE public.item_videos (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  item_id uuid NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  video_url text NOT NULL,
  thumbnail_url text,
  duration_seconds integer,
  created_at timestamptz NOT NULL DEFAULT now()
);

-- RLS
ALTER TABLE public.item_videos ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Anyone can view item videos"
  ON public.item_videos FOR SELECT
  USING (true);

CREATE POLICY "Users can insert own videos"
  ON public.item_videos FOR INSERT
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can delete own videos"
  ON public.item_videos FOR DELETE
  USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Item owner can delete images" ON public.item_images;
CREATE POLICY "Item owner can delete images" ON public.item_images
  FOR DELETE TO authenticated USING (is_item_owner(item_id));

DROP POLICY IF EXISTS "Item owner can insert images" ON public.item_images;
CREATE POLICY "Item owner can insert images" ON public.item_images
  FOR INSERT TO authenticated WITH CHECK (is_item_owner(item_id));

DROP POLICY IF EXISTS "Item owner can update images" ON public.item_images;
CREATE POLICY "Item owner can update images" ON public.item_images
  FOR UPDATE TO authenticated USING (is_item_owner(item_id));

-- item_videos: restrict write to authenticated
DROP POLICY IF EXISTS "Users can delete own videos" ON public.item_videos;
CREATE POLICY "Users can delete own videos" ON public.item_videos
  FOR DELETE TO authenticated USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can insert own videos" ON public.item_videos;
CREATE POLICY "Users can insert own videos" ON public.item_videos
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);


alter table public.item_images
  add column if not exists focal_x numeric not null default 50,
  add column if not exists focal_y numeric not null default 50;
alter table public.item_images
  drop constraint if exists item_images_focal_x_range;
alter table public.item_images
  add constraint item_images_focal_x_range
  check (focal_x >= 0 and focal_x <= 100);
alter table public.item_images
  drop constraint if exists item_images_focal_y_range;
alter table public.item_images
  add constraint item_images_focal_y_range
  check (focal_y >= 0 and focal_y <= 100);
notify pgrst, 'reload schema';

alter table public.item_images
  add column if not exists focal_scale numeric not null default 1;

alter table public.item_images
  drop constraint if exists item_images_focal_scale_range;

alter table public.item_images
  add constraint item_images_focal_scale_range
  check (focal_scale >= 1 and focal_scale <= 4);

alter table public.items
  alter column status SET DEFAULT 'pending_moderation',
  add column if not exists moderation_reason text,
  add column if not exists moderation_reason_code text,
  add column if not exists moderation_model text,
  add column if not exists moderated_at timestamptz;

create or replace function public.enforce_item_moderation_status()
returns trigger
language plpgsql
set search_path = public
as $$
declare
  content_changed boolean := false;
begin
  if auth.role() = 'service_role' then
    return new;
  end if;

  if tg_op = 'INSERT' then
    NEW.status := 'pending_moderation';
    new.moderation_reason := null;
    new.moderation_reason_code := null;
    new.moderation_model := null;
    new.moderated_at := null;
    return new;
  end if;

  new.moderation_reason := old.moderation_reason;
  new.moderation_reason_code := old.moderation_reason_code;
  new.moderation_model := old.moderation_model;
  new.moderated_at := old.moderated_at;

  content_changed := row(
    new.name, new.description, new.category, new.condition, new.market_value,
    new.location, new.margin_up, new.margin_down
  ) is distinct from row(
    old.name, old.description, old.category, old.condition, old.market_value,
    old.location, old.margin_up, old.margin_down
  );

  if old.status = 'inactive' and old.stock_quantity = 0 and new.stock_quantity > 0 and new.status = 'pending_moderation' then
    new.status := 'pending_moderation';
  elsif old.status in ('inactive', 'completed', 'deleted') and
     new.status in ('active', 'rejected', 'pending_moderation') then
    new.status := old.status;
  elsif new.status in ('active', 'rejected') and
     (new.status is distinct from old.status or content_changed) then
    new.status := 'pending_moderation';
  elsif content_changed and old.status in ('active', 'rejected', 'pending_moderation') then
    new.status := 'pending_moderation';
  end if;

  if new.status = 'pending_moderation' then
    new.moderation_reason := null;
    new.moderation_reason_code := null;
    new.moderation_model := null;
    new.moderated_at := null;
  end if;
  return new;
end;
$$;

drop trigger if exists enforce_item_moderation_status on public.items;
create trigger enforce_item_moderation_status
before insert or update on public.items
for each row execute function public.enforce_item_moderation_status();

DROP TRIGGER IF EXISTS reject_suspended_item_write ON public.items;
CREATE TRIGGER reject_suspended_item_write
  BEFORE INSERT OR UPDATE ON public.items
  FOR EACH ROW EXECUTE FUNCTION public.reject_suspended_user_action();

CREATE OR REPLACE FUNCTION public.item_media_requires_moderation()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  target_item_id uuid := CASE WHEN TG_OP = 'DELETE' THEN OLD.item_id ELSE NEW.item_id END;
BEGIN
  IF auth.role() = 'service_role' THEN
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
  END IF;
  UPDATE public.items
  SET status = 'pending_moderation',
      moderation_reason = NULL, moderation_reason_code = NULL,
      moderation_model = NULL, moderated_at = NULL, updated_at = now()
  WHERE id = target_item_id AND status IN ('active', 'rejected', 'pending_moderation');
  RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;
DROP TRIGGER IF EXISTS item_images_require_moderation ON public.item_images;
CREATE TRIGGER item_images_require_moderation
AFTER INSERT OR UPDATE OR DELETE ON public.item_images
FOR EACH ROW EXECUTE FUNCTION public.item_media_requires_moderation();
DROP TRIGGER IF EXISTS item_videos_require_moderation ON public.item_videos;
CREATE TRIGGER item_videos_require_moderation
AFTER INSERT OR UPDATE OR DELETE ON public.item_videos
FOR EACH ROW EXECUTE FUNCTION public.item_media_requires_moderation();

DROP TRIGGER IF EXISTS item_videos_require_moderation ON public.item_videos;
CREATE TRIGGER item_videos_require_moderation
AFTER INSERT OR UPDATE OF item_id, video_url, thumbnail_url OR DELETE ON public.item_videos
FOR EACH ROW EXECUTE FUNCTION public.item_media_requires_moderation();

revoke all on function public.enforce_item_moderation_status() from public;
revoke all on function public.item_media_requires_moderation() from public;

-- Match the native form minimum and its condition catalogue at the API boundary.
CREATE OR REPLACE FUNCTION public.validate_catalogue_fields()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO 'public'
AS $function$
DECLARE cats text[]:=ARRAY['Celulares','Carros & Motos','Moda','Itens de Casa','Imóveis','Videogames','Eletrônicos','Esportes','Livros','Instrumentos','Ferramentas','Outros'];
BEGIN
 IF TG_TABLE_NAME='items' THEN
  IF (TG_OP='INSERT' OR NEW.condition IS DISTINCT FROM OLD.condition) AND (NEW.condition IS NULL OR NEW.condition NOT IN ('new','like_new','used','worn')) THEN RAISE EXCEPTION 'invalid_item_condition'; END IF;
  IF length(btrim(NEW.name,U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B')) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.description,''))>5000
    OR NEW.market_value<100 OR NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_item_fields'; END IF;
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

CREATE TRIGGER validate_catalogue_fields BEFORE INSERT OR UPDATE ON public.items FOR EACH ROW EXECUTE FUNCTION public.validate_catalogue_fields();

REVOKE ALL ON FUNCTION public.validate_catalogue_fields() FROM PUBLIC;

CREATE OR REPLACE FUNCTION public.guard_reserved_item_media() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 IF auth.uid() IS NULL OR auth.role()='service_role' THEN RETURN coalesce(NEW,OLD); END IF;
 IF TG_OP='UPDATE' AND TG_TABLE_NAME='item_videos' THEN
  IF row(NEW.video_url,NEW.thumbnail_url) IS NOT DISTINCT FROM row(OLD.video_url,OLD.thumbnail_url) THEN RETURN NEW; END IF;
 END IF;
 IF EXISTS(SELECT 1 FROM public.trade_item_reservations WHERE item_id=coalesce(NEW.item_id,OLD.item_id)) THEN
  RAISE EXCEPTION 'Não é possível alterar as fotos ou vídeos durante uma negociação aceita';
 END IF;
 RETURN coalesce(NEW,OLD);
END; $$;
REVOKE ALL ON FUNCTION public.guard_reserved_item_media() FROM PUBLIC;
CREATE TRIGGER guard_reserved_item_media BEFORE INSERT OR UPDATE OR DELETE ON public.item_images FOR EACH ROW EXECUTE FUNCTION public.guard_reserved_item_media();
CREATE TRIGGER guard_reserved_item_media BEFORE INSERT OR UPDATE OR DELETE ON public.item_videos FOR EACH ROW EXECUTE FUNCTION public.guard_reserved_item_media();

CREATE TABLE public.runtime_settings(name text PRIMARY KEY,value text NOT NULL);
ALTER TABLE public.runtime_settings ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.runtime_settings FROM PUBLIC,anon,authenticated;
GRANT ALL ON public.runtime_settings TO service_role;
CREATE POLICY "Service manages runtime settings" ON public.runtime_settings TO service_role USING(true) WITH CHECK(true);

INSERT INTO public.runtime_settings(name,value) VALUES('storage_public_origin','https://hypou-stage.test');

CREATE OR REPLACE FUNCTION private.is_staff(_user_id uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  SELECT private.has_role(_user_id, 'admin'::public.app_role)
      OR private.has_role(_user_id, 'moderator'::public.app_role);
$function$;

REVOKE ALL ON FUNCTION private.is_staff(_user_id uuid) FROM PUBLIC; GRANT EXECUTE ON FUNCTION private.is_staff(_user_id uuid) TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION public.is_staff(_user_id uuid) RETURNS boolean LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=public AS $$
 BEGIN
 IF current_user IN ('authenticated','anon') AND (auth.uid() IS NULL OR _user_id IS DISTINCT FROM auth.uid()) THEN RAISE EXCEPTION 'Forbidden'; END IF;
 RETURN private.is_staff(_user_id); END; $$;

INSERT INTO storage.buckets (id, name, public) VALUES ('item-images', 'item-images', true);

CREATE POLICY "Item images are publicly accessible" ON storage.objects FOR SELECT USING (bucket_id = 'item-images');
CREATE POLICY "Users can upload item images" ON storage.objects FOR INSERT WITH CHECK (bucket_id = 'item-images' AND auth.uid()::text = (storage.foldername(name))[1]);
CREATE POLICY "Users can update item images" ON storage.objects FOR UPDATE USING (bucket_id = 'item-images' AND auth.uid()::text = (storage.foldername(name))[1]);
CREATE POLICY "Users can delete item images" ON storage.objects FOR DELETE USING (bucket_id = 'item-images' AND auth.uid()::text = (storage.foldername(name))[1]);

INSERT INTO storage.buckets (id, name, public)
VALUES ('item-videos', 'item-videos', true);

-- Storage policies
CREATE POLICY "Anyone can view item videos storage"
  ON storage.objects FOR SELECT
  USING (bucket_id = 'item-videos');

CREATE POLICY "Authenticated users can upload item videos"
  ON storage.objects FOR INSERT
  WITH CHECK (bucket_id = 'item-videos' AND auth.role() = 'authenticated');

CREATE POLICY "Users can delete own item videos"
  ON storage.objects FOR DELETE
  USING (bucket_id = 'item-videos' AND auth.uid()::text = (storage.foldername(name))[1]);

DROP POLICY IF EXISTS "Authenticated users can upload item videos" ON storage.objects;
CREATE POLICY "Users can upload own item videos"
ON storage.objects FOR INSERT TO authenticated
WITH CHECK (
  bucket_id = 'item-videos'
  AND auth.uid()::text = (storage.foldername(name))[1]
);

DROP POLICY IF EXISTS "Users can update item images" ON storage.objects;
DROP POLICY IF EXISTS "Users can delete item images" ON storage.objects;
DROP POLICY IF EXISTS "Users can update own item videos" ON storage.objects;
DROP POLICY IF EXISTS "Users can delete own item videos" ON storage.objects;

-- Replace the row atomically: deleting it before inserting the new video can
-- lose the original if the new write fails.
CREATE POLICY "Users can update own videos" ON public.item_videos
FOR UPDATE TO authenticated
USING (user_id = auth.uid() AND EXISTS (
  SELECT 1 FROM public.items WHERE id = item_id AND user_id = auth.uid()
))
WITH CHECK (user_id = auth.uid() AND EXISTS (
  SELECT 1 FROM public.items WHERE id = item_id AND user_id = auth.uid()
));

UPDATE storage.buckets SET
  file_size_limit = 15728640,
  allowed_mime_types = ARRAY['image/jpeg','image/png','image/webp','image/heic','image/heif']
WHERE id IN ('avatars', 'item-images');

UPDATE storage.buckets SET
  file_size_limit = 52428800,
  allowed_mime_types = ARRAY['video/mp4','video/webm','video/quicktime','video/x-m4v']
WHERE id = 'item-videos';

CREATE OR REPLACE FUNCTION public.validate_item_media_url()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE _owner uuid; _thumb_bucket text;
BEGIN
  SELECT user_id INTO _owner FROM public.items WHERE id = NEW.item_id;
  IF TG_TABLE_NAME = 'item_images' THEN
    NEW.image_url := public.normalize_item_media_url(NEW.image_url, 'item-images', _owner, NEW.item_id);
  ELSE
    NEW.video_url := public.normalize_item_media_url(NEW.video_url, 'item-videos', _owner, NEW.item_id);
    IF NEW.thumbnail_url IS NOT NULL THEN
      _thumb_bucket := CASE WHEN NEW.thumbnail_url LIKE '%/item-images/%' THEN 'item-images' ELSE 'item-videos' END;
      NEW.thumbnail_url := public.normalize_item_media_url(NEW.thumbnail_url, _thumb_bucket, _owner, NEW.item_id);
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

UPDATE storage.buckets SET public = false WHERE id IN ('item-images','item-videos');
DROP POLICY IF EXISTS "Item images are publicly accessible" ON storage.objects;
DROP POLICY IF EXISTS "Anyone can view item videos storage" ON storage.objects;

-- RLS on items still limits history access to its participants and staff with MFA.
CREATE POLICY "Authorized item media readers" ON storage.objects FOR SELECT TO authenticated USING (
  bucket_id IN ('item-images','item-videos') AND (
    (storage.foldername(storage.objects.name))[1] = (SELECT auth.uid())::text
    OR (SELECT public.is_staff(auth.uid()))
    OR EXISTS (
      SELECT 1 FROM public.items i WHERE i.id = CASE WHEN split_part(storage.objects.name,'/',2) ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN split_part(storage.objects.name,'/',2)::uuid END
        AND i.status NOT IN ('pending_moderation','rejected')
        AND (EXISTS (SELECT 1 FROM public.item_images m WHERE m.item_id=i.id AND bucket_id='item-images'
          AND right(m.image_url,length('/item-images/' || storage.objects.name)) = '/item-images/' || storage.objects.name)
          OR EXISTS (SELECT 1 FROM public.item_videos v WHERE v.item_id=i.id
            AND ((bucket_id='item-videos' AND right(v.video_url,length('/item-videos/' || storage.objects.name)) = '/item-videos/' || storage.objects.name)
              OR right(v.thumbnail_url,length('/' || bucket_id || '/' || storage.objects.name)) = '/' || bucket_id || '/' || storage.objects.name)))
    )
  )
);
CREATE POLICY "Item uploads must belong to an existing owned item" ON storage.objects AS RESTRICTIVE FOR INSERT TO authenticated
WITH CHECK (bucket_id NOT IN ('item-images','item-videos') OR EXISTS (
  SELECT 1 FROM public.items i WHERE i.id = CASE WHEN split_part(storage.objects.name,'/',2) ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN split_part(storage.objects.name,'/',2)::uuid END
    AND i.user_id=(SELECT auth.uid()) AND split_part(storage.objects.name,'/',1)=i.user_id::text
    AND storage.objects.name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
    AND i.status <> 'deleted'
));

DROP POLICY IF EXISTS "Anyone can view item images" ON public.item_images;
CREATE POLICY "Visible item media references" ON public.item_images
  FOR SELECT USING (EXISTS (
    SELECT 1 FROM public.items i WHERE i.id = item_images.item_id
  ));

DROP POLICY IF EXISTS "Anyone can view item videos" ON public.item_videos;
CREATE POLICY "Visible item media references" ON public.item_videos
  FOR SELECT USING (EXISTS (
    SELECT 1 FROM public.items i WHERE i.id = item_videos.item_id
  ));

CREATE OR REPLACE FUNCTION public.media_is_referenced(p_bucket text,p_path text) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=public AS $$
 SELECT CASE WHEN p_bucket='avatars' THEN EXISTS(SELECT 1 FROM public.profiles WHERE split_part(avatar_url,'/avatars/',2)=p_path)
 ELSE EXISTS(SELECT 1 FROM public.item_images WHERE right(image_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path)
 OR EXISTS(SELECT 1 FROM public.item_videos WHERE right(video_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path OR right(thumbnail_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path) END;
$$;
REVOKE ALL ON FUNCTION public.media_is_referenced(text,text) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.media_is_referenced(text,text) TO service_role;


CREATE TABLE private.retired_item_media_paths (path_hash bytea PRIMARY KEY);
ALTER TABLE private.retired_item_media_paths ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.retired_item_media_paths FROM PUBLIC, anon, authenticated, service_role;

CREATE FUNCTION private.lock_item_media_path(p_bucket text, p_path text)
RETURNS void LANGUAGE sql SECURITY DEFINER SET search_path = ''
AS $$
  SELECT pg_advisory_xact_lock(hashtextextended('hypou:item-media:' || p_bucket || '/' || p_path, 0));
$$;

CREATE FUNCTION private.require_available_item_media_path(p_bucket text, p_path text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  PERFORM private.lock_item_media_path(p_bucket, p_path);
  IF EXISTS (
    SELECT 1 FROM private.retired_item_media_paths
    WHERE path_hash = sha256(convert_to(p_bucket || '/' || p_path, 'UTF8'))
  ) THEN RAISE EXCEPTION 'item_media_retired'; END IF;
END;
$$;

CREATE FUNCTION public.reserve_item_media_cleanup(p_bucket text, p_path text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF p_bucket IS NULL OR p_bucket NOT IN ('item-images','item-videos') OR p_path IS NULL THEN
    RETURN false;
  END IF;
  PERFORM private.lock_item_media_path(p_bucket, p_path);
  IF public.media_is_referenced(p_bucket, p_path) THEN RETURN false; END IF;
  IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = p_bucket AND name = p_path)
    THEN RETURN false; END IF;

  INSERT INTO private.retired_item_media_paths(path_hash)
  VALUES (sha256(convert_to(p_bucket || '/' || p_path, 'UTF8')))
  ON CONFLICT DO NOTHING;
  RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION private.lock_item_media_path(text,text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION private.require_available_item_media_path(text,text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.reserve_item_media_cleanup(text,text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.reserve_item_media_cleanup(text,text) TO service_role;

CREATE FUNCTION private.guard_retired_item_media_upload()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF NEW.bucket_id IN ('item-images','item-videos') THEN
    PERFORM private.require_available_item_media_path(NEW.bucket_id, NEW.name);
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.guard_retired_item_media_upload() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER guard_retired_item_media_upload
BEFORE INSERT OR UPDATE OF bucket_id, name ON storage.objects
FOR EACH ROW EXECUTE FUNCTION private.guard_retired_item_media_upload();

CREATE OR REPLACE FUNCTION public.normalize_item_media_url(p_url text, p_bucket text, p_owner uuid, p_item uuid)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE _origin text; _path text; _prefix text;
BEGIN
  SELECT rtrim(value,'/') INTO _origin FROM public.runtime_settings WHERE name='storage_public_origin';
  _prefix := _origin || '/functions/v1/item-media/' || p_bucket || '/';
  IF starts_with(p_url, _prefix) THEN _path := substring(p_url FROM length(_prefix)+1);
  ELSE
    _prefix := _origin || '/storage/v1/object/public/' || p_bucket || '/';
    IF starts_with(p_url, _prefix) THEN _path := substring(p_url FROM length(_prefix)+1); END IF;
  END IF;
  IF _path IS NULL OR p_owner IS NULL OR p_bucket NOT IN ('item-images','item-videos')
    OR split_part(_path,'/',1) <> p_owner::text OR split_part(_path,'/',2) <> p_item::text
    OR _path !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$' THEN
    RAISE EXCEPTION 'Item media must use its own Hypou storage bucket';
  END IF;
  PERFORM private.require_available_item_media_path(p_bucket, _path);
  IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = p_bucket AND name = _path) THEN
    RAISE EXCEPTION 'Item media object is missing';
  END IF;
  RETURN _origin || '/functions/v1/item-media/' || p_bucket || '/' || _path;
END;
$$;
REVOKE ALL ON FUNCTION public.normalize_item_media_url(text,text,uuid,uuid) FROM PUBLIC,anon,authenticated;


CREATE TRIGGER validate_item_image_url
BEFORE INSERT OR UPDATE OF item_id, image_url ON public.item_images
FOR EACH ROW EXECUTE FUNCTION public.validate_item_media_url();
CREATE TRIGGER validate_item_video_url
BEFORE INSERT OR UPDATE OF item_id, video_url, thumbnail_url ON public.item_videos
FOR EACH ROW EXECUTE FUNCTION public.validate_item_media_url();
REVOKE ALL ON FUNCTION public.validate_item_media_url() FROM PUBLIC, anon, authenticated;


CREATE FUNCTION private.can_delete_item_media(p_bucket text, p_path text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF auth.uid() IS NULL OR p_path IS NULL
    OR split_part(p_path, '/', 1) <> auth.uid()::text
    OR p_path !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
  THEN RETURN false; END IF;

  PERFORM private.lock_item_media_path(p_bucket, p_path);
  IF public.media_is_referenced(p_bucket, p_path) THEN RETURN false; END IF;

  RETURN p_bucket <> 'item-videos' OR NOT EXISTS (
    SELECT 1 FROM public.item_videos v
    WHERE ends_with(split_part(split_part(v.video_url, '?', 1), '#', 1), '/item-videos/' || p_path)
  );
END;
$$;

REVOKE ALL ON FUNCTION private.can_delete_item_media(text,text) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.can_cleanup_item_image_upload(p_path text)
RETURNS boolean LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = ''
AS $$ SELECT private.can_delete_item_media('item-images', p_path); $$;

CREATE OR REPLACE FUNCTION public.can_cleanup_item_video_upload(p_path text)
RETURNS boolean LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = ''
AS $$ SELECT private.can_delete_item_media('item-videos', p_path); $$;



CREATE OR REPLACE FUNCTION private.can_delete_item_media(p_bucket text, p_path text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF auth.uid() IS NULL OR p_path IS NULL
    OR split_part(p_path, '/', 1) <> auth.uid()::text
    OR p_path !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
  THEN RETURN false; END IF;

  PERFORM private.lock_item_media_path(p_bucket, p_path);
  IF public.media_is_referenced(p_bucket, p_path) THEN RETURN false; END IF;

  RETURN p_bucket <> 'item-videos' OR NOT EXISTS (
    SELECT 1 FROM public.item_videos v
    WHERE right(split_part(split_part(v.video_url, '?', 1), '#', 1), length('/item-videos/' || p_path)) = '/item-videos/' || p_path
  );
END;
$$;



REVOKE ALL ON FUNCTION public.can_cleanup_item_image_upload(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.can_cleanup_item_video_upload(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_cleanup_item_image_upload(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.can_cleanup_item_video_upload(text) TO authenticated;

DROP POLICY IF EXISTS "Owners can remove unreferenced item image uploads" ON storage.objects;
CREATE POLICY "Owners can remove unreferenced item image uploads"
ON storage.objects FOR DELETE TO authenticated USING (
  bucket_id = 'item-images' AND public.can_cleanup_item_image_upload(name)
);


CREATE POLICY "Owners can remove unreferenced item video uploads"
ON storage.objects FOR DELETE TO authenticated USING (
  bucket_id = 'item-videos' AND public.can_cleanup_item_video_upload(name)
);

CREATE FUNCTION private.is_staged_item_media_path(p_bucket text, p_path text)
RETURNS boolean LANGUAGE sql IMMUTABLE SET search_path = ''
AS $$
  SELECT p_bucket IN ('item-images', 'item-videos')
    AND p_path ~* '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/(thumb_)?[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.][a-z0-9]+$'
    AND (p_bucket = 'item-images' OR NOT starts_with(lower(split_part(p_path, '/', 3)), 'thumb_'));
$$;

CREATE FUNCTION private.queue_staged_item_media_cleanup()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF private.is_staged_item_media_path(NEW.bucket_id, NEW.name) IS NOT TRUE THEN RETURN NEW; END IF;

  INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
  VALUES (
    'media_cleanup',
    'staged-item-media:' || NEW.id,
    jsonb_build_object('bucket', NEW.bucket_id, 'media_path', NEW.name, 'user_id', split_part(NEW.name, '/', 1)),
    now() + interval '24 hours'
  )
  ON CONFLICT (dedupe_key) DO NOTHING;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.is_staged_item_media_path(text,text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION private.queue_staged_item_media_cleanup() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER queue_staged_item_media_cleanup
AFTER INSERT ON storage.objects
FOR EACH ROW
WHEN (NEW.bucket_id IN ('item-images', 'item-videos'))
EXECUTE FUNCTION private.queue_staged_item_media_cleanup();

CREATE FUNCTION public.my_item_moderation_receipt(p_item_id uuid)
RETURNS TABLE (
  status text,
  moderation_reason text,
  moderation_reason_code text,
  queued boolean
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
SET timezone = 'UTC'
AS $$
  SELECT
    i.status::text,
    i.moderation_reason,
    i.moderation_reason_code,
    i.status = 'pending_moderation' AND EXISTS (
      SELECT 1
      FROM public.background_jobs AS j
      WHERE j.dedupe_key = 'moderation:' || i.id || ':' || (to_jsonb(i.updated_at) #>> '{}')
        AND j.kind = 'moderation'
        AND j.status IN ('queued', 'running')
    )
  FROM public.items AS i
  WHERE i.id = p_item_id
    AND i.user_id = (SELECT auth.uid())
    AND i.deleted_at IS NULL;
$$;

REVOKE ALL ON FUNCTION public.my_item_moderation_receipt(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.my_item_moderation_receipt(uuid) TO authenticated;
