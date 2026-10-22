-- A cash-only offer has no buyer item. Keep the existing item and mixed offers intact.
ALTER TABLE public.matches ALTER COLUMN item_a_id DROP NOT NULL;
ALTER TABLE public.matches
  ADD CONSTRAINT matches_cash_only_requires_amount
  CHECK (item_a_id IS NOT NULL OR (cash_amount_cents > 0 AND cash_payer_user_id IS NOT DISTINCT FROM user_a_id));

CREATE UNIQUE INDEX matches_one_open_cash_offer_per_buyer_item
  ON public.matches (user_a_id, item_b_id)
  WHERE item_a_id IS NULL AND status IN ('proposal', 'accepted');

CREATE OR REPLACE FUNCTION public.create_proposal(
  p_my_item_ids uuid[],
  p_their_item_id uuid,
  p_cash_amount_cents integer DEFAULT 0
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _uid uuid := auth.uid();
  _their_user uuid;
  _their_status text;
  _their_value integer;
  _their_margin_down integer;
  _their_min integer;
  _my_sum bigint := 0;
  _cash integer := COALESCE(p_cash_amount_cents, 0);
  _ids uuid[] := COALESCE(p_my_item_ids, ARRAY[]::uuid[]);
  _match_id uuid;
  _id uuid;
  _count integer;
  _existing_id uuid;
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  IF _cash < 0 THEN RAISE EXCEPTION 'Valor em dinheiro inválido'; END IF;
  IF cardinality(_ids) = 0 AND _cash = 0 THEN
    RAISE EXCEPTION 'Selecione um item ou informe um valor em dinheiro';
  END IF;
  IF cardinality(_ids) > 3 THEN RAISE EXCEPTION 'Máximo de 3 itens por proposta'; END IF;

  SELECT user_id, status, market_value, margin_down
    INTO _their_user, _their_status, _their_value, _their_margin_down
    FROM public.items WHERE id = p_their_item_id FOR UPDATE;
  IF _their_user IS NULL THEN RAISE EXCEPTION 'Item alvo não encontrado'; END IF;
  IF _their_status <> 'active' THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
  IF _their_user = _uid THEN RAISE EXCEPTION 'Não pode propor pelo próprio item'; END IF;
  IF EXISTS (
    SELECT 1 FROM public.blocked_users
    WHERE (blocker_id = _uid AND blocked_id = _their_user)
       OR (blocker_id = _their_user AND blocked_id = _uid)
  ) THEN RAISE EXCEPTION 'Usuário bloqueado'; END IF;

  IF cardinality(_ids) > 0 THEN
    SELECT COUNT(DISTINCT id), COALESCE(SUM(market_value), 0)
      INTO _count, _my_sum FROM public.items
      WHERE id = ANY(_ids) AND user_id = _uid AND status = 'active';
    IF _count <> cardinality(_ids) THEN RAISE EXCEPTION 'Itens inválidos ou inativos'; END IF;
  END IF;

  IF _their_value > 0 THEN
    _their_min := FLOOR(_their_value * (1.0 - COALESCE(_their_margin_down, 0) / 100.0))::integer;
    IF _my_sum + _cash < _their_min THEN
      RAISE EXCEPTION 'Oferta abaixo do mínimo aceito. Aumente o valor ou adicione itens.';
    END IF;
  END IF;

  -- The old item-pair constraint still applies to item and mixed offers.
  IF cardinality(_ids) > 0 THEN
    FOR _existing_id IN
      SELECT id FROM public.matches
      WHERE item_a_id = _ids[1] AND item_b_id = p_their_item_id
        AND user_a_id = _uid AND status IN ('rejected', 'cancelled')
    LOOP
      DELETE FROM public.match_items WHERE match_id = _existing_id;
      DELETE FROM public.matches WHERE id = _existing_id;
    END LOOP;
  END IF;

  INSERT INTO public.matches (
    user_a_id, user_b_id, item_a_id, item_b_id, status, cash_amount_cents, cash_payer_user_id
  ) VALUES (
    _uid, _their_user, _ids[1], p_their_item_id, 'proposal', _cash,
    CASE WHEN _cash > 0 THEN _uid ELSE NULL END
  ) RETURNING id INTO _match_id;

  FOREACH _id IN ARRAY _ids LOOP
    INSERT INTO public.match_items (match_id, user_id, item_id, side)
    VALUES (_match_id, _uid, _id, 'a');
  END LOOP;
  INSERT INTO public.match_items (match_id, user_id, item_id, side)
  VALUES (_match_id, _their_user, p_their_item_id, 'b');

  RETURN _match_id;
END;
$$;

CREATE OR REPLACE FUNCTION public.handle_trade_completion()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _conv_id uuid;
  _other record;
  _all_items uuid[];
BEGIN
  IF OLD.status IS DISTINCT FROM 'completed' AND NEW.status = 'completed' THEN
    SELECT id INTO _conv_id FROM public.conversations WHERE match_id = NEW.id LIMIT 1;
    IF _conv_id IS NOT NULL THEN
      INSERT INTO public.messages (conversation_id, sender_id, content, message_type)
      VALUES (_conv_id, NEW.user_a_id,
        CASE WHEN NEW.item_a_id IS NULL
          THEN 'Negociação concluída com sucesso! Avalie sua experiência.'
          ELSE 'Troca concluída com sucesso! Avalie seu trocador para fortalecer a comunidade.' END,
        'system');
    END IF;

    SELECT array_agg(item_id) INTO _all_items
    FROM public.match_items WHERE match_id = NEW.id;
    IF COALESCE(cardinality(_all_items), 0) = 0 THEN
      _all_items := array_remove(ARRAY[NEW.item_a_id, NEW.item_b_id], NULL);
    END IF;

    FOR _other IN
      UPDATE public.matches mm
      SET status = 'cancelled', updated_at = now()
      WHERE mm.id <> NEW.id
        AND mm.status IN ('proposal', 'accepted')
        AND (
          mm.item_a_id = ANY(_all_items)
          OR mm.item_b_id = ANY(_all_items)
          OR EXISTS (
            SELECT 1 FROM public.match_items mi
            WHERE mi.match_id = mm.id AND mi.item_id = ANY(_all_items)
          )
        )
      RETURNING id, user_a_id
    LOOP
      SELECT id INTO _conv_id FROM public.conversations WHERE match_id = _other.id LIMIT 1;
      IF _conv_id IS NOT NULL THEN
        INSERT INTO public.messages (conversation_id, sender_id, content, message_type)
        VALUES (_conv_id, _other.user_a_id,
          'Item indisponível: este item já foi negociado. Esta conversa foi encerrada.', 'system');
      END IF;
    END LOOP;
  END IF;
  RETURN NEW;
END;
$$;

-- Keep the legacy match reader from dropping cash-only rows at its item_a join.
CREATE OR REPLACE FUNCTION public.get_my_matches()
RETURNS TABLE (
  id uuid, status text, created_at timestamptz, updated_at timestamptz,
  user_a_id uuid, user_b_id uuid, confirmed_by_a boolean, confirmed_by_b boolean,
  cash_amount_cents integer, cash_payer_user_id uuid,
  item_a jsonb, item_b jsonb, items_a jsonb, items_b jsonb,
  other_user jsonb, my_item_side text
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  WITH my_matches AS (
    SELECT m.* FROM public.matches m
    WHERE (m.user_a_id = auth.uid() OR m.user_b_id = auth.uid())
      AND NOT EXISTS (
        SELECT 1 FROM public.blocked_users b
        WHERE b.blocker_id = auth.uid()
          AND b.blocked_id = CASE WHEN m.user_a_id = auth.uid() THEN m.user_b_id ELSE m.user_a_id END
      )
  ), item_json AS (
    SELECT i.id, jsonb_build_object(
      'id', i.id, 'name', i.name, 'market_value', i.market_value,
      'category', i.category, 'location', i.location,
      'item_images', COALESCE(img.images, '[]'::jsonb)
    ) AS item
    FROM public.items i
    LEFT JOIN LATERAL (
      SELECT jsonb_agg(jsonb_build_object('image_url', ii.image_url, 'position', ii.position) ORDER BY ii.position) AS images
      FROM public.item_images ii WHERE ii.item_id = i.id
    ) img ON true
    WHERE i.id IN (
      SELECT item_b_id FROM my_matches
      UNION SELECT item_a_id FROM my_matches
      UNION SELECT mi.item_id FROM public.match_items mi JOIN my_matches m ON m.id = mi.match_id
    )
  ), match_item_json AS (
    SELECT mi.match_id, mi.side, jsonb_agg(ij.item ORDER BY mi.created_at) AS items
    FROM public.match_items mi
    JOIN my_matches m ON m.id = mi.match_id
    JOIN item_json ij ON ij.id = mi.item_id
    GROUP BY mi.match_id, mi.side
  )
  SELECT
    m.id, m.status, m.created_at, m.updated_at, m.user_a_id, m.user_b_id,
    m.confirmed_by_a, m.confirmed_by_b, m.cash_amount_cents, m.cash_payer_user_id,
    ia.item, ib.item,
    COALESCE(mia.items, CASE WHEN ia.item IS NULL THEN '[]'::jsonb ELSE jsonb_build_array(ia.item) END),
    COALESCE(mib.items, jsonb_build_array(ib.item)),
    jsonb_build_object('user_id', pp.user_id, 'display_name', pp.display_name,
                       'avatar_url', pp.avatar_url, 'location', pp.location),
    CASE WHEN m.user_a_id = auth.uid() THEN 'a' ELSE 'b' END
  FROM my_matches m
  LEFT JOIN item_json ia ON ia.id = m.item_a_id
  JOIN item_json ib ON ib.id = m.item_b_id
  LEFT JOIN match_item_json mia ON mia.match_id = m.id AND mia.side = 'a'
  LEFT JOIN match_item_json mib ON mib.match_id = m.id AND mib.side = 'b'
  LEFT JOIN public.public_profiles pp
    ON pp.user_id = CASE WHEN m.user_a_id = auth.uid() THEN m.user_b_id ELSE m.user_a_id END
  ORDER BY m.created_at DESC;
$$;
REVOKE ALL ON FUNCTION public.get_my_matches() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_my_matches() TO authenticated;
REVOKE ALL ON FUNCTION public.create_proposal(uuid[], uuid, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_proposal(uuid[], uuid, integer) TO authenticated;

CREATE OR REPLACE FUNCTION public.notify_on_match()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE _item_name text;
BEGIN
  SELECT name INTO _item_name FROM public.items WHERE id = NEW.item_b_id;
  INSERT INTO public.notifications (user_id, type, title, body, data)
  VALUES (
    NEW.user_b_id, 'proposal', 'Nova proposta! 🔔',
    CASE WHEN NEW.item_a_id IS NULL
      THEN 'Você recebeu uma oferta em dinheiro pelo seu ' || COALESCE(_item_name, 'item') || '!'
      ELSE 'Alguém quer trocar pelo seu ' || COALESCE(_item_name, 'item') || '!'
    END,
    jsonb_build_object('match_id', NEW.id)
  );
  RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION public.cancel_match(p_match_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _match public.matches;
  _uid uuid := auth.uid();
  _other_user_id uuid;
  _conversation_id uuid;
  _reason text;
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;
  SELECT * INTO _match FROM public.matches WHERE id = p_match_id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Proposta não encontrada'; END IF;
  IF _uid NOT IN (_match.user_a_id, _match.user_b_id) THEN RAISE EXCEPTION 'Você não faz parte desta negociação'; END IF;
  IF _match.status NOT IN ('proposal', 'accepted') THEN RAISE EXCEPTION 'Esta negociação não pode mais ser cancelada'; END IF;
  IF _match.status = 'proposal' AND _uid <> _match.user_a_id THEN RAISE EXCEPTION 'Apenas quem enviou pode cancelar a proposta'; END IF;
  IF _match.status = 'accepted' AND COALESCE(_match.confirmed_by_a, false) AND COALESCE(_match.confirmed_by_b, false) THEN
    RAISE EXCEPTION 'A negociação já foi concluída';
  END IF;

  _reason := CASE WHEN _match.status = 'accepted' THEN 'withdrawn_before_delivery' ELSE 'withdrawn_proposal' END;
  _other_user_id := CASE WHEN _uid = _match.user_a_id THEN _match.user_b_id ELSE _match.user_a_id END;

  UPDATE public.matches
  SET status = 'cancelled', cancelled_at = now(), cancelled_by = _uid, cancellation_reason = _reason
  WHERE id = p_match_id;

  SELECT id INTO _conversation_id FROM public.conversations WHERE match_id = p_match_id LIMIT 1;
  IF _conversation_id IS NOT NULL THEN
    INSERT INTO public.messages (conversation_id, sender_id, content, message_type)
    VALUES (_conversation_id, _uid, 'Negociação cancelada por um participante antes da entrega.', 'system');
  END IF;

  PERFORM public.notify_push(
    _other_user_id, 'Negociação cancelada',
    CASE WHEN _reason = 'withdrawn_before_delivery'
      THEN 'A outra pessoa desistiu da negociação antes da entrega.'
      ELSE 'A proposta foi cancelada por quem a enviou.' END,
    jsonb_build_object('type', 'trade_cancelled', 'match_id', p_match_id, 'conversation_id', _conversation_id)
  );
  RETURN true;
END;
$$;
REVOKE ALL ON FUNCTION public.cancel_match(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.cancel_match(uuid) TO authenticated;
