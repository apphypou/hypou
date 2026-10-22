BEGIN;
REVOKE UPDATE ON public.matches FROM authenticated, anon;
REVOKE UPDATE, DELETE ON public.ratings FROM authenticated, anon;
CREATE POLICY "Users can update own swipes" ON public.swipes FOR UPDATE TO authenticated USING(auth.uid()=swiper_id) WITH CHECK(auth.uid()=swiper_id);
GRANT UPDATE ON public.swipes TO authenticated;

CREATE OR REPLACE FUNCTION public.create_quantity_proposal(p_my_item_ids uuid[], p_their_item_id uuid, p_cash_amount_cents integer DEFAULT 0, p_quantities integer[] DEFAULT NULL::integer[])
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE uid uuid:=auth.uid(); ids uuid[]:=coalesce(p_my_item_ids,ARRAY[]::uuid[]);
 quantities integer[]; listing public.items; target public.items; offered bigint:=0; mid uuid; n integer;
BEGIN
 IF uid IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
 IF public.is_user_suspended(uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
 IF p_cash_amount_cents IS NULL OR p_cash_amount_cents<0 THEN RAISE EXCEPTION 'Valor em dinheiro inválido'; END IF;
 IF cardinality(ids)=0 AND p_cash_amount_cents=0 THEN RAISE EXCEPTION 'Selecione um item ou informe um valor em dinheiro'; END IF;
 IF cardinality(ids)>3 THEN RAISE EXCEPTION 'Máximo de 3 itens por proposta'; END IF;
 IF cardinality(ids)<>(SELECT count(DISTINCT x) FROM unnest(ids) x) THEN RAISE EXCEPTION 'Itens duplicados ou inválidos'; END IF;
 quantities:=coalesce(p_quantities,array_fill(1,ARRAY[cardinality(ids)]));
 IF cardinality(quantities)<>cardinality(ids) OR array_ndims(ids)>1 OR array_ndims(quantities)>1 OR (cardinality(ids)>0 AND (array_lower(ids,1)<>1 OR array_lower(quantities,1)<>1))
 OR EXISTS(SELECT 1 FROM unnest(quantities) q WHERE q IS NULL OR q<1 OR q>9999) THEN RAISE EXCEPTION 'Quantidade inválida'; END IF;
 -- A stable lock order serializes concurrent offers and stock edits.
 PERFORM id FROM public.items WHERE id=ANY(ids||p_their_item_id) ORDER BY id FOR UPDATE;
 SELECT * INTO target FROM public.items WHERE id=p_their_item_id;
 IF NOT FOUND OR target.status<>'active' OR target.available_quantity<1 OR public.is_user_suspended(target.user_id) THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
 IF target.user_id=uid THEN RAISE EXCEPTION 'Não pode propor pelo próprio item'; END IF;
 IF EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=uid AND blocked_id=target.user_id) OR (blocker_id=target.user_id AND blocked_id=uid)) THEN RAISE EXCEPTION 'Usuário bloqueado'; END IF;
 FOR n IN 1..cardinality(ids) LOOP
  SELECT * INTO listing FROM public.items WHERE id=ids[n];
  IF NOT FOUND OR listing.user_id<>uid OR listing.status<>'active' THEN RAISE EXCEPTION 'Itens inválidos ou inativos'; END IF;
  IF listing.available_quantity<quantities[n] THEN RAISE EXCEPTION 'Estoque insuficiente. Atualize a quantidade da proposta.'; END IF;
  offered:=offered+listing.market_value::bigint*quantities[n];
 END LOOP;
 IF offered+p_cash_amount_cents<floor(target.market_value*(1-coalesce(target.margin_down,0)/100.0)) THEN RAISE EXCEPTION 'Oferta abaixo do mínimo aceito. Aumente o valor ou adicione itens.'; END IF;
 IF offered+p_cash_amount_cents>floor(target.market_value::numeric*(1+coalesce(target.margin_up,0)/100.0)) THEN RAISE EXCEPTION 'Oferta acima do máximo aceito'; END IF;
 INSERT INTO public.matches(user_a_id,user_b_id,item_a_id,item_b_id,status,cash_amount_cents,cash_payer_user_id)
 VALUES(uid,target.user_id,ids[1],target.id,'proposal',p_cash_amount_cents,CASE WHEN p_cash_amount_cents>0 THEN uid END) RETURNING id INTO mid;
 FOR n IN 1..cardinality(ids) LOOP
  INSERT INTO public.match_items(match_id,user_id,item_id,side,quantity) VALUES(mid,uid,ids[n],'a',quantities[n]);
 END LOOP;
 INSERT INTO public.match_items(match_id,user_id,item_id,side,quantity) VALUES(mid,target.user_id,target.id,'b',1);
 RETURN mid;
END; $function$;


CREATE OR REPLACE FUNCTION public.reserve_trade_items()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE listing record; offered bigint:=0; target public.items;
BEGIN
 IF NEW.status='accepted' AND OLD.status IS DISTINCT FROM 'accepted' THEN
  -- Legacy proposals may lack match_items; fill their one-unit contract.
  INSERT INTO public.match_items(match_id,user_id,item_id,side)
   SELECT NEW.id,NEW.user_a_id,NEW.item_a_id,'a' WHERE NEW.item_a_id IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.match_items WHERE match_id=NEW.id AND item_id=NEW.item_a_id);
  INSERT INTO public.match_items(match_id,user_id,item_id,side) SELECT NEW.id,NEW.user_b_id,NEW.item_b_id,'b' WHERE NOT EXISTS(SELECT 1 FROM public.match_items WHERE match_id=NEW.id AND item_id=NEW.item_b_id);
  FOR listing IN SELECT i.*,mi.quantity,mi.side,mi.user_id AS offered_by FROM public.match_items mi JOIN public.items i ON i.id=mi.item_id WHERE mi.match_id=NEW.id ORDER BY i.id FOR UPDATE OF i LOOP
   IF listing.status<>'active' THEN RAISE EXCEPTION 'Item indisponível. Atualize a proposta.'; END IF;
   IF listing.available_quantity<listing.quantity THEN RAISE EXCEPTION 'Estoque insuficiente: unidades já comprometidas em outra negociação'; END IF;
   IF listing.id=NEW.item_b_id AND listing.side='b' AND listing.quantity=1 THEN SELECT * INTO target FROM public.items WHERE id=listing.id;
   ELSIF listing.side='a' AND listing.user_id=NEW.user_a_id AND listing.offered_by=NEW.user_a_id THEN offered:=offered+listing.market_value::bigint*listing.quantity;
   ELSE RAISE EXCEPTION 'Itens inválidos na proposta'; END IF;
   INSERT INTO public.trade_item_reservations(item_id,match_id,quantity) VALUES(listing.id,NEW.id,listing.quantity);
   UPDATE public.items SET reserved_quantity=reserved_quantity+listing.quantity WHERE id=listing.id;
  END LOOP;
  IF target.id IS NULL OR target.user_id<>NEW.user_b_id THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
  IF public.is_user_suspended(NEW.user_a_id) OR public.is_user_suspended(NEW.user_b_id) OR EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=NEW.user_a_id AND blocked_id=NEW.user_b_id) OR (blocker_id=NEW.user_b_id AND blocked_id=NEW.user_a_id)) THEN RAISE EXCEPTION 'Negociação indisponível para estes usuários'; END IF;
  IF offered+coalesce(NEW.cash_amount_cents,0)<floor(target.market_value*(1-coalesce(target.margin_down,0)/100.0)) THEN RAISE EXCEPTION 'Oferta abaixo do mínimo atual. Atualize a proposta.'; END IF;
 IF offered+coalesce(NEW.cash_amount_cents,0)>floor(target.market_value::numeric*(1+coalesce(target.margin_up,0)/100.0)) THEN RAISE EXCEPTION 'Oferta acima do máximo aceito'; END IF;
 ELSIF OLD.status='accepted' AND NEW.status IN ('cancelled','completed','rejected') THEN
  FOR listing IN SELECT i.id,r.quantity FROM public.trade_item_reservations r JOIN public.items i ON i.id=r.item_id WHERE r.match_id=NEW.id ORDER BY i.id FOR UPDATE OF i LOOP
   UPDATE public.items SET reserved_quantity=reserved_quantity-listing.quantity,
    stock_quantity=stock_quantity-CASE WHEN NEW.status='completed' THEN listing.quantity ELSE 0 END,
    status=CASE WHEN NEW.status='completed' AND stock_quantity=listing.quantity AND status<>'deleted' THEN 'inactive' ELSE status END
   WHERE id=listing.id;
  END LOOP;
  DELETE FROM public.trade_item_reservations WHERE match_id=NEW.id;
 END IF;
 RETURN NEW;
END; $function$;


CREATE OR REPLACE FUNCTION public.enforce_item_value_lock()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
BEGIN
  IF NEW.market_value IS DISTINCT FROM OLD.market_value THEN
    IF EXISTS (
      SELECT 1 FROM public.matches m
      WHERE m.status IN ('proposal','accepted')
        AND (m.item_a_id = OLD.id OR m.item_b_id = OLD.id
             OR EXISTS (SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=OLD.id))
    ) THEN
      RAISE EXCEPTION 'Não é possível alterar o valor de um item com proposta ativa';
    END IF;
  END IF;
  IF row(NEW.name,NEW.description,NEW.category,NEW.condition,NEW.margin_up,NEW.margin_down)
    IS DISTINCT FROM row(OLD.name,OLD.description,OLD.category,OLD.condition,OLD.margin_up,OLD.margin_down)
    AND EXISTS(SELECT 1 FROM public.trade_item_reservations WHERE item_id=OLD.id) THEN
    RAISE EXCEPTION 'Não é possível alterar os detalhes de um item com negociação aceita';
  END IF;
  RETURN NEW;
END; $function$;


CREATE OR REPLACE FUNCTION public.soft_delete_item(p_item_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare
  _uid uuid := auth.uid();
begin
  if _uid is null then
    raise exception 'not_authenticated';
  end if;

  IF public.is_user_suspended(_uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
  IF NOT EXISTS(SELECT 1 FROM public.items WHERE id=p_item_id AND user_id=_uid) THEN RAISE EXCEPTION 'item_not_found'; END IF;
  PERFORM id FROM public.matches m WHERE m.status IN ('proposal','accepted')
    AND (m.item_a_id=p_item_id OR m.item_b_id=p_item_id OR EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=p_item_id)) ORDER BY id FOR UPDATE;
  UPDATE public.matches m SET status=CASE WHEN m.status='proposal' AND m.user_b_id=_uid THEN 'rejected' ELSE 'cancelled' END,
    cancelled_by=CASE WHEN m.status='proposal' AND m.user_b_id=_uid THEN NULL ELSE _uid END,
    cancelled_at=CASE WHEN m.status='proposal' AND m.user_b_id=_uid THEN NULL ELSE now() END,
    cancellation_reason=CASE WHEN m.status='proposal' AND m.user_b_id=_uid THEN NULL ELSE 'item_removed' END
  WHERE m.status IN ('proposal','accepted') AND (m.item_a_id=p_item_id OR m.item_b_id=p_item_id OR EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=p_item_id));
  update public.items
  set status = 'deleted',
      deleted_at = coalesce(deleted_at, now())
  where id = p_item_id
    and user_id = _uid;

  if not found then
    raise exception 'item_not_found';
  end if;
end;
$function$;


CREATE OR REPLACE FUNCTION public.soft_delete_message(p_message_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  uid uuid := auth.uid();
  sender uuid;
  conversation_id uuid;
  media_url text;
  prefix text;
BEGIN
  IF uid IS NULL THEN RAISE EXCEPTION 'not_authenticated'; END IF;
  IF public.is_user_suspended(uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
  SELECT message.sender_id,message.conversation_id,message.media_url
    INTO sender,conversation_id,media_url
    FROM public.messages message WHERE message.id=p_message_id FOR UPDATE;
  IF sender IS NULL THEN RAISE EXCEPTION 'message_not_found'; END IF;
  IF sender <> uid THEN RAISE EXCEPTION 'only_sender_can_delete'; END IF;
  prefix := 'chat-media-private:' || conversation_id || '/' || uid || '/';
  -- Keep the path in the same transaction before redacting the message so retries can remove the bytes.
  IF media_url LIKE prefix || '%'
    AND substr(media_url,length(prefix)+1) ~ '^[A-Za-z0-9_-]+[.][A-Za-z0-9]+$' THEN
    INSERT INTO public.background_jobs(kind,dedupe_key,payload)
    VALUES ('chat_media_cleanup','chat-media-delete:' || p_message_id,
      jsonb_build_object('media_path',substr(media_url,length('chat-media-private:')+1),
        'conversation_id',conversation_id,'user_id',uid))
    ON CONFLICT(dedupe_key) DO NOTHING;
  END IF;
  PERFORM set_config('hypou.trusted_message_mutation','1',true);
  UPDATE public.messages
    SET content='',media_url=NULL,message_type='text',
      deleted_at=COALESCE(deleted_at,now()),deleted_by=COALESCE(deleted_by,uid)
    WHERE id=p_message_id;
END;
$function$;


CREATE OR REPLACE FUNCTION public.enforce_messages_update_guard()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  _uid uuid := auth.uid();
  _trusted boolean := COALESCE(current_setting('hypou.trusted_message_mutation', true), '') = '1';
BEGIN
  IF NEW.id IS DISTINCT FROM OLD.id
     OR NEW.conversation_id IS DISTINCT FROM OLD.conversation_id
     OR NEW.sender_id IS DISTINCT FROM OLD.sender_id
     OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
    RAISE EXCEPTION 'Cannot modify identity fields of a message';
  END IF;
  IF NOT _trusted AND (
    NEW.content IS DISTINCT FROM OLD.content
    OR NEW.media_url IS DISTINCT FROM OLD.media_url
    OR NEW.message_type IS DISTINCT FROM OLD.message_type
    OR NEW.deleted_at IS DISTINCT FROM OLD.deleted_at
    OR NEW.deleted_by IS DISTINCT FROM OLD.deleted_by
  ) THEN
    RAISE EXCEPTION 'Message content can only be changed by server actions';
  END IF;
  IF NEW.read_at IS DISTINCT FROM OLD.read_at AND _uid = OLD.sender_id THEN
    RAISE EXCEPTION 'Sender cannot change read_at';
  END IF;
  IF OLD.read_at IS NOT NULL AND NEW.read_at IS NULL THEN
    RAISE EXCEPTION 'read_at cannot be unset';
  END IF;
  IF NEW.read_at IS DISTINCT FROM OLD.read_at THEN NEW.read_at := coalesce(OLD.read_at,now()); END IF;
  RETURN NEW;
END;
$function$;




CREATE OR REPLACE FUNCTION public.send_message(
  p_conversation_id uuid,
  p_content text,
  p_message_type text DEFAULT 'text',
  p_media_url text DEFAULT NULL
)
RETURNS public.messages
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _uid uuid := auth.uid();
  _message public.messages;
  _content text := btrim(COALESCE(p_content, ''), E' \n\r\t\v\f' || chr(160) || chr(8203) || chr(65279));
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
$$;




-- Direct inserts must not bypass the RPC's safety and outbox contracts.
REVOKE INSERT ON public.messages FROM anon,authenticated;
CREATE OR REPLACE FUNCTION public.validate_catalogue_fields() RETURNS trigger
LANGUAGE plpgsql SET search_path=public AS $$
DECLARE cats text[]:=ARRAY['Celulares','Carros & Motos','Moda','Itens de Casa','Imóveis','Videogames','Eletrônicos','Esportes','Livros','Instrumentos','Ferramentas','Outros'];
BEGIN
 IF TG_TABLE_NAME='items' THEN
  IF length(btrim(NEW.name)) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.description,''))>5000
    OR NEW.market_value<0 OR NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_item_fields'; END IF;
 ELSIF TG_TABLE_NAME='wishlist_items' THEN
  IF length(btrim(NEW.name)) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.details,''))>500 OR length(coalesce(NEW.brand_model,''))>120
    OR (NEW.category IS NOT NULL AND NOT(NEW.category=ANY(cats))) THEN RAISE EXCEPTION 'invalid_wishlist_fields'; END IF;
 ELSIF TG_TABLE_NAME='user_categories' THEN
  IF NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_category'; END IF;
 ELSIF TG_TABLE_NAME='ratings' THEN
  IF length(coalesce(NEW.comment,''))>300 OR public.is_user_suspended(NEW.rater_id) THEN RAISE EXCEPTION 'invalid_rating'; END IF;
 END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER validate_catalogue_fields BEFORE INSERT OR UPDATE ON public.items FOR EACH ROW EXECUTE FUNCTION public.validate_catalogue_fields();
CREATE TRIGGER validate_catalogue_fields BEFORE INSERT OR UPDATE ON public.wishlist_items FOR EACH ROW EXECUTE FUNCTION public.validate_catalogue_fields();
CREATE TRIGGER validate_catalogue_fields BEFORE INSERT OR UPDATE ON public.user_categories FOR EACH ROW EXECUTE FUNCTION public.validate_catalogue_fields();
CREATE TRIGGER validate_catalogue_fields BEFORE INSERT OR UPDATE ON public.ratings FOR EACH ROW EXECUTE FUNCTION public.validate_catalogue_fields();
REVOKE ALL ON FUNCTION public.validate_catalogue_fields() FROM PUBLIC;

CREATE OR REPLACE FUNCTION public.validate_profile_fields() RETURNS trigger
LANGUAGE plpgsql SET search_path=public AS $$
DECLARE avatar_path text; origin text;
BEGIN
 IF NEW.display_name IS NOT NULL AND (length(btrim(NEW.display_name,E' \n\r\t'||chr(160))) NOT BETWEEN 1 AND 80)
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
END; $$;
CREATE TRIGGER validate_profile_fields BEFORE INSERT OR UPDATE ON public.profiles FOR EACH ROW EXECUTE FUNCTION public.validate_profile_fields();
REVOKE ALL ON FUNCTION public.validate_profile_fields() FROM PUBLIC;
UPDATE storage.buckets SET file_size_limit=15728640,allowed_mime_types=ARRAY['image/jpeg','image/png','image/webp','image/heic','image/heif'] WHERE id='avatars';
CREATE POLICY "Avatar writers must have an active identity" ON storage.objects AS RESTRICTIVE FOR INSERT TO authenticated
 WITH CHECK(bucket_id<>'avatars' OR EXISTS(SELECT 1 FROM public.profiles WHERE user_id=auth.uid()));
CREATE POLICY "Avatar updates require active identity" ON storage.objects AS RESTRICTIVE FOR UPDATE TO authenticated
 USING(bucket_id<>'avatars' OR EXISTS(SELECT 1 FROM public.profiles WHERE user_id=auth.uid()))
 WITH CHECK(bucket_id<>'avatars' OR EXISTS(SELECT 1 FROM public.profiles WHERE user_id=auth.uid()));

CREATE TABLE public.video_viewers(video_id uuid REFERENCES public.item_videos(id) ON DELETE CASCADE,user_id uuid REFERENCES auth.users(id) ON DELETE CASCADE,PRIMARY KEY(video_id,user_id));
ALTER TABLE public.video_viewers ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.video_viewers FROM anon,authenticated;
CREATE POLICY "Service manages view deduplication" ON public.video_viewers FOR ALL TO service_role USING(true) WITH CHECK(true);
CREATE OR REPLACE FUNCTION public.increment_video_view(p_video_id uuid) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;
 IF public.is_user_suspended(auth.uid()) THEN RAISE EXCEPTION 'account_suspended'; END IF;
 IF EXISTS(SELECT 1 FROM public.item_videos v JOIN public.items i ON i.id=v.item_id WHERE v.id=p_video_id AND i.status='active') THEN
  INSERT INTO public.video_viewers VALUES(p_video_id,auth.uid()) ON CONFLICT DO NOTHING;
  IF FOUND THEN UPDATE public.item_videos SET view_count=view_count+1 WHERE id=p_video_id; END IF;
 END IF;
END; $$;
CREATE OR REPLACE FUNCTION public.register_device_token(p_token text,p_platform text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE uid uuid:=auth.uid();
BEGIN
 IF uid IS NULL OR NOT EXISTS(SELECT 1 FROM public.profiles WHERE user_id=uid) THEN RAISE EXCEPTION 'not_authenticated'; END IF;
 IF public.is_user_suspended(uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
 IF p_token IS NULL OR length(p_token)<16 OR length(p_token)>4096 THEN RAISE EXCEPTION 'invalid_token'; END IF;
 IF p_platform IS NULL OR p_platform NOT IN ('ios','android','web') THEN RAISE EXCEPTION 'invalid_platform'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(uid::text,0));
 IF NOT EXISTS(SELECT 1 FROM public.device_tokens WHERE user_id=uid AND token=p_token)
   AND (SELECT count(*) FROM public.device_tokens WHERE user_id=uid)>=10 THEN RAISE EXCEPTION 'device_token_limit'; END IF;
 INSERT INTO public.device_tokens(user_id,token,platform) VALUES(uid,p_token,p_platform)
 ON CONFLICT(token) DO UPDATE SET user_id=EXCLUDED.user_id,platform=EXCLUDED.platform,updated_at=now();
END; $$;


CREATE OR REPLACE FUNCTION public.enqueue_account_deletion(p_user_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(p_user_id::text,0));
  -- Immediately stop writes through the existing suspension guard. Suspension
  -- and the cleanup request commit together; no client controls the target ID.
  INSERT INTO public.user_suspensions(user_id,reason)
  VALUES(p_user_id,'Exclusão de conta solicitada pelo titular')
  ON CONFLICT(user_id) DO UPDATE SET reason=EXCLUDED.reason,lifted_at=NULL,lifted_by=NULL;
  DELETE FROM public.device_tokens WHERE user_id=p_user_id;
  DELETE FROM public.background_jobs WHERE kind='push' AND payload->>'user_id'=p_user_id::text;
  INSERT INTO public.background_jobs(kind,dedupe_key,payload)
  VALUES('account_deletion','account-deletion:' || p_user_id,jsonb_build_object('user_id',p_user_id))
  ON CONFLICT(dedupe_key) DO NOTHING;
END;
$function$;


COMMIT;