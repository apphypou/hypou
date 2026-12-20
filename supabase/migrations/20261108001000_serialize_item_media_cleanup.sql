BEGIN;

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

COMMIT;
