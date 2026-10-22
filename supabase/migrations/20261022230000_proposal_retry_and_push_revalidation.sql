BEGIN;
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
 SELECT m.id INTO mid FROM public.matches m WHERE m.user_a_id=uid AND m.item_b_id=target.id AND m.status='proposal'
  AND m.cash_amount_cents=p_cash_amount_cents
  AND NOT EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.side='a' AND NOT EXISTS(SELECT 1 FROM unnest(ids,quantities) x(id,q) WHERE x.id=mi.item_id AND x.q=mi.quantity))
  AND (SELECT count(*) FROM public.match_items mi WHERE mi.match_id=m.id AND mi.side='a')=cardinality(ids) LIMIT 1;
 IF mid IS NOT NULL THEN RETURN mid; END IF;
 INSERT INTO public.matches(user_a_id,user_b_id,item_a_id,item_b_id,status,cash_amount_cents,cash_payer_user_id)
 VALUES(uid,target.user_id,ids[1],target.id,'proposal',p_cash_amount_cents,CASE WHEN p_cash_amount_cents>0 THEN uid END) RETURNING id INTO mid;
 FOR n IN 1..cardinality(ids) LOOP
  INSERT INTO public.match_items(match_id,user_id,item_id,side,quantity) VALUES(mid,uid,ids[n],'a',quantities[n]);
 END LOOP;
 INSERT INTO public.match_items(match_id,user_id,item_id,side,quantity) VALUES(mid,target.user_id,target.id,'b',1);
 RETURN mid;
END; $function$;
CREATE OR REPLACE FUNCTION public.invalidate_stale_push()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
BEGIN
 DELETE FROM public.background_jobs j WHERE j.kind='push' AND j.status IN ('queued','running')
 AND NOT public.push_is_current((j.payload->>'user_id')::uuid,coalesce(j.payload->'data','{}'));
 IF TG_TABLE_NAME='matches' THEN
 IF NEW.status<>'proposal' THEN
  DELETE FROM public.notifications WHERE type='proposal' AND data->>'match_id'=NEW.id::text;
 END IF;
 END IF;
 RETURN NEW;
END; $function$;
CREATE OR REPLACE FUNCTION public.tr_push_new_message()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare
  _recipient uuid;
  _sender_name text;
begin
  if new.message_type = 'system' then
    return new;
  end if;

  select case when m.user_a_id = new.sender_id then m.user_b_id else m.user_a_id end
    into _recipient
    from public.conversations c
    join public.matches m on m.id = c.match_id
    where c.id = new.conversation_id;

  if _recipient is null then return new; end if;

  select coalesce(display_name, 'Alguém') into _sender_name
    from public.public_profiles where user_id = new.sender_id;

  perform public.notify_push(
    _recipient,
    coalesce(_sender_name, 'Nova mensagem'),
    left(coalesce(new.content, ''), 140),
    jsonb_build_object(
      'type','message','message_id',new.id,
      'conversation_id', new.conversation_id
    )
  );
  return new;
end; $function$;
COMMIT;
