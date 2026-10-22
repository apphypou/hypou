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
