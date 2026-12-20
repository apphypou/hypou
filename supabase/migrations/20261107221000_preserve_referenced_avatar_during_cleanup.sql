BEGIN;

CREATE OR REPLACE FUNCTION public.media_is_referenced(p_bucket text,p_path text) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=public AS $$
 SELECT CASE WHEN p_bucket='avatars' THEN EXISTS(SELECT 1 FROM public.profiles WHERE split_part(split_part(avatar_url,'/avatars/',2),'?',1)=p_path)
 ELSE EXISTS(SELECT 1 FROM public.item_images WHERE right(image_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path)
 OR EXISTS(SELECT 1 FROM public.item_videos WHERE right(video_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path OR right(thumbnail_url,length('/'||p_bucket||'/'||p_path))='/'||p_bucket||'/'||p_path) END;
$$;
REVOKE ALL ON FUNCTION public.media_is_referenced(text,text) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.media_is_referenced(text,text) TO service_role;
COMMIT;
