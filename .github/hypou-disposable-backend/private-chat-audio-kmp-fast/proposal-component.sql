CREATE TABLE public.items (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  name TEXT NOT NULL,
  description TEXT,
  category TEXT NOT NULL,
  market_value INTEGER NOT NULL DEFAULT 0,
  condition TEXT DEFAULT 'used',
  location TEXT,
  margin_up INTEGER NOT NULL DEFAULT 15,
  margin_down INTEGER NOT NULL DEFAULT 10,
  status TEXT NOT NULL DEFAULT 'active',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.items ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Anyone can view active items" ON public.items FOR SELECT USING (status = 'active' OR auth.uid() = user_id);
CREATE POLICY "Users can insert own items" ON public.items FOR INSERT WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users can update own items" ON public.items FOR UPDATE USING (auth.uid() = user_id);
CREATE POLICY "Users can delete own items" ON public.items FOR DELETE USING (auth.uid() = user_id);

CREATE TRIGGER update_items_updated_at BEFORE UPDATE ON public.items FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

CREATE TABLE public.matches (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  item_a_id UUID NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  item_b_id UUID NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  user_a_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  user_b_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  status TEXT NOT NULL DEFAULT 'pending',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.matches ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Participants can view matches" ON public.matches FOR SELECT USING (auth.uid() = user_a_id OR auth.uid() = user_b_id);
CREATE POLICY "Participants can update matches" ON public.matches FOR UPDATE USING (auth.uid() = user_a_id OR auth.uid() = user_b_id);

CREATE TRIGGER update_matches_updated_at BEFORE UPDATE ON public.matches FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

CREATE OR REPLACE FUNCTION public.is_match_participant(_match_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (SELECT 1 FROM public.matches WHERE id = _match_id AND (user_a_id = auth.uid() OR user_b_id = auth.uid()));
$$;

CREATE TABLE public.blocked_users (
  id UUID NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
  blocker_id UUID NOT NULL,
  blocked_id UUID NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
  UNIQUE(blocker_id, blocked_id)
);

ALTER TABLE public.blocked_users ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users can view own blocks" ON public.blocked_users
  FOR SELECT TO authenticated USING (auth.uid() = blocker_id);

CREATE POLICY "Users can insert own blocks" ON public.blocked_users
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = blocker_id);

CREATE POLICY "Users can delete own blocks" ON public.blocked_users
  FOR DELETE TO authenticated USING (auth.uid() = blocker_id);

DROP POLICY IF EXISTS "Users can delete own items" ON public.items;
CREATE POLICY "Users can delete own items" ON public.items
  FOR DELETE TO authenticated USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can insert own items" ON public.items;
CREATE POLICY "Users can insert own items" ON public.items
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can update own items" ON public.items;
CREATE POLICY "Users can update own items" ON public.items
  FOR UPDATE TO authenticated USING (auth.uid() = user_id);

-- matches: restrict write to authenticated
DROP POLICY IF EXISTS "Participants can update matches" ON public.matches;
CREATE POLICY "Participants can update matches" ON public.matches
  FOR UPDATE TO authenticated USING (auth.uid() = user_a_id OR auth.uid() = user_b_id);

DROP POLICY IF EXISTS "Participants can view matches" ON public.matches;
CREATE POLICY "Participants can view matches" ON public.matches
  FOR SELECT TO authenticated USING (auth.uid() = user_a_id OR auth.uid() = user_b_id);

CREATE TABLE public.match_items (
  id uuid NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
  match_id uuid NOT NULL REFERENCES public.matches(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  item_id uuid NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  side text NOT NULL CHECK (side IN ('a','b')),
  created_at timestamp with time zone NOT NULL DEFAULT now(),
  UNIQUE (match_id, item_id)
);

CREATE INDEX idx_match_items_match ON public.match_items(match_id);
CREATE INDEX idx_match_items_item ON public.match_items(item_id);

ALTER TABLE public.match_items ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Match participants can view match_items"
  ON public.match_items FOR SELECT TO authenticated
  USING (public.is_match_participant(match_id));

CREATE POLICY "Match participants can insert match_items"
  ON public.match_items FOR INSERT TO authenticated
  WITH CHECK (public.is_match_participant(match_id) AND auth.uid() = user_id);

-- Enforce limit: max 3 on side 'a', max 1 on side 'b'
CREATE OR REPLACE FUNCTION public.enforce_match_items_limit()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _count int;
  _max int;
BEGIN
  SELECT COUNT(*) INTO _count FROM public.match_items
    WHERE match_id = NEW.match_id AND side = NEW.side;
  _max := CASE WHEN NEW.side = 'a' THEN 3 ELSE 1 END;
  IF _count >= _max THEN
    RAISE EXCEPTION 'Limite de itens excedido para o lado % (máx %)', NEW.side, _max;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_enforce_match_items_limit
BEFORE INSERT ON public.match_items
FOR EACH ROW EXECUTE FUNCTION public.enforce_match_items_limit();

ALTER TABLE public.matches DROP CONSTRAINT IF EXISTS matches_status_check;
ALTER TABLE public.matches ADD CONSTRAINT matches_status_check
  CHECK (status IN ('pending','proposal','accepted','rejected','cancelled','completed'));

ALTER TABLE public.matches
  ADD COLUMN IF NOT EXISTS cash_amount_cents integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS cash_payer_user_id uuid NULL;
ALTER TABLE public.matches
  DROP CONSTRAINT IF EXISTS matches_cash_amount_non_negative;
ALTER TABLE public.matches
  ADD CONSTRAINT matches_cash_amount_non_negative CHECK (cash_amount_cents >= 0);

alter table public.items
  add column if not exists deleted_at timestamptz;

CREATE TABLE public.user_suspensions (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  reason text NOT NULL CHECK (char_length(trim(reason)) BETWEEN 3 AND 500),
  suspended_at timestamptz NOT NULL DEFAULT now(),
  suspended_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  lifted_at timestamptz,
  lifted_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  CHECK ((lifted_at IS NULL) = (lifted_by IS NULL))
);

CREATE INDEX user_suspensions_active_idx
  ON public.user_suspensions (suspended_at DESC)
  WHERE lifted_at IS NULL;

ALTER TABLE public.user_suspensions ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.reject_suspended_user_action()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF auth.uid() IS NOT NULL AND public.is_user_suspended(auth.uid()) THEN
    RAISE EXCEPTION 'Sua conta está temporariamente suspensa.' USING ERRCODE = '42501';
  END IF;
  RETURN NEW;
END;
$$;

REVOKE INSERT, DELETE ON TABLE public.matches FROM anon, authenticated;

DROP TRIGGER IF EXISTS reject_suspended_match_write ON public.matches;
CREATE TRIGGER reject_suspended_match_write
  BEFORE INSERT OR UPDATE ON public.matches
  FOR EACH ROW EXECUTE FUNCTION public.reject_suspended_user_action();

ALTER TABLE public.matches ALTER COLUMN item_a_id DROP NOT NULL;
ALTER TABLE public.matches
  ADD CONSTRAINT matches_cash_only_requires_amount
  CHECK (item_a_id IS NOT NULL OR (cash_amount_cents > 0 AND cash_payer_user_id IS NOT DISTINCT FROM user_a_id));

CREATE UNIQUE INDEX matches_one_open_cash_offer_per_buyer_item
  ON public.matches (user_a_id, item_b_id)
  WHERE item_a_id IS NULL AND status IN ('proposal', 'accepted');

ALTER TABLE public.matches DROP CONSTRAINT IF EXISTS matches_items_unique;
CREATE UNIQUE INDEX IF NOT EXISTS matches_one_open_item_pair
  ON public.matches (item_a_id, item_b_id)
  WHERE item_a_id IS NOT NULL AND status IN ('proposal', 'accepted');

DROP POLICY IF EXISTS "Users can insert proposals" ON public.matches;
DROP POLICY IF EXISTS "Match participants can insert match_items" ON public.match_items;
REVOKE INSERT ON public.matches, public.match_items FROM PUBLIC, anon, authenticated;

ALTER TABLE public.items ADD COLUMN stock_quantity integer NOT NULL DEFAULT 1,
 ADD COLUMN reserved_quantity integer NOT NULL DEFAULT 0,
 ADD COLUMN available_quantity integer GENERATED ALWAYS AS (stock_quantity-reserved_quantity) STORED;
ALTER TABLE public.match_items ADD COLUMN quantity integer NOT NULL DEFAULT 1 CHECK(quantity BETWEEN 1 AND 9999);

ALTER TABLE public.items ADD CONSTRAINT items_stock_bounds CHECK(stock_quantity BETWEEN 0 AND 9999 AND reserved_quantity BETWEEN 0 AND stock_quantity);

CREATE OR REPLACE FUNCTION public.guard_item_inventory() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 IF TG_OP='INSERT' THEN
  IF NEW.stock_quantity<1 THEN RAISE EXCEPTION 'Informe ao menos uma unidade'; END IF;
  IF NEW.reserved_quantity<>0 THEN RAISE EXCEPTION 'Reserva de estoque é gerenciada pelo aplicativo'; END IF;
 ELSIF NEW.reserved_quantity IS DISTINCT FROM OLD.reserved_quantity AND pg_trigger_depth()=1 AND auth.uid() IS NOT NULL THEN
  RAISE EXCEPTION 'Reserva de estoque é gerenciada pelo aplicativo';
 END IF;
 IF NEW.stock_quantity=0 AND NEW.status='active' THEN NEW.status:='inactive'; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER guard_item_inventory BEFORE INSERT OR UPDATE ON public.items FOR EACH ROW EXECUTE FUNCTION public.guard_item_inventory();

REVOKE UPDATE ON public.matches FROM authenticated, anon;

CREATE SCHEMA IF NOT EXISTS private; GRANT USAGE ON SCHEMA private TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION private.is_user_suspended(_user_id uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  SELECT EXISTS (
    SELECT 1
    FROM public.user_suspensions
    WHERE user_id = _user_id
      AND lifted_at IS NULL
  );
$function$;

REVOKE ALL ON FUNCTION private.is_user_suspended(_user_id uuid) FROM PUBLIC; GRANT EXECUTE ON FUNCTION private.is_user_suspended(_user_id uuid) TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION public.is_user_suspended(_user_id uuid) RETURNS boolean LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=public AS $$
 BEGIN
 IF current_user IN ('authenticated','anon') AND (auth.uid() IS NULL OR _user_id IS DISTINCT FROM auth.uid()) THEN RAISE EXCEPTION 'Forbidden'; END IF;
 RETURN private.is_user_suspended(_user_id); END; $$;

CREATE OR REPLACE FUNCTION private.users_blocked(a uuid,b uuid) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=public AS $$
 SELECT EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=a AND blocked_id=b) OR (blocker_id=b AND blocked_id=a)); $$;
REVOKE ALL ON FUNCTION private.users_blocked(uuid,uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION private.users_blocked(uuid,uuid) TO authenticated,anon,service_role;
DROP POLICY "Anyone can view active items" ON public.items;
CREATE POLICY "Anyone can view active items" ON public.items FOR SELECT USING(user_id=auth.uid() OR (status='active' AND NOT private.users_blocked(auth.uid(),user_id)));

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

REVOKE ALL ON FUNCTION public.create_quantity_proposal(uuid[],uuid,integer,integer[]) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.create_quantity_proposal(uuid[],uuid,integer,integer[]) TO authenticated;


CREATE TABLE private.proposal_submission_receipts (
  sender_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  request_id uuid NOT NULL,
  match_id uuid NOT NULL REFERENCES public.matches(id) ON DELETE CASCADE,
  offer jsonb NOT NULL,
  PRIMARY KEY (sender_id, request_id)
);
ALTER TABLE private.proposal_submission_receipts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.proposal_submission_receipts FROM PUBLIC, anon, authenticated, service_role;

CREATE FUNCTION public.create_proposal_with_receipt(
  p_request_id uuid,
  p_my_item_ids uuid[],
  p_their_item_id uuid,
  p_cash_amount_cents integer,
  p_quantities integer[]
)
RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
  sender uuid := auth.uid();
  saved private.proposal_submission_receipts;
  offer jsonb := jsonb_build_array(p_my_item_ids, p_their_item_id, p_cash_amount_cents, p_quantities);
  proposal_id uuid;
BEGIN
  IF sender IS NULL OR p_request_id IS NULL THEN RAISE EXCEPTION 'invalid_proposal_request'; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('hypou:proposal:' || sender::text || ':' || p_request_id::text, 0));
  SELECT * INTO saved FROM private.proposal_submission_receipts
  WHERE sender_id = sender AND request_id = p_request_id;
  IF FOUND THEN
    IF saved.offer IS DISTINCT FROM offer THEN RAISE EXCEPTION 'proposal_request_conflict'; END IF;
    RETURN saved.match_id;
  END IF;

  proposal_id := public.create_quantity_proposal(p_my_item_ids, p_their_item_id, p_cash_amount_cents, p_quantities);
  INSERT INTO private.proposal_submission_receipts (sender_id, request_id, match_id, offer)
  VALUES (sender, p_request_id, proposal_id, offer);
  RETURN proposal_id;
END;
$$;

CREATE FUNCTION public.get_proposal_submission_receipt(p_request_id uuid)
RETURNS uuid LANGUAGE sql STABLE SECURITY DEFINER SET search_path = ''
AS $$
  SELECT match_id FROM private.proposal_submission_receipts
  WHERE sender_id = auth.uid() AND request_id = p_request_id;
$$;

REVOKE ALL ON FUNCTION public.create_proposal_with_receipt(uuid, uuid[], uuid, integer, integer[]) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_proposal_submission_receipt(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_proposal_with_receipt(uuid, uuid[], uuid, integer, integer[]) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_proposal_submission_receipt(uuid) TO authenticated;



CREATE FUNCTION private.canonical_proposal_offer(offer jsonb)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE STRICT SET search_path = ''
AS $$
BEGIN
  IF jsonb_typeof(offer->0) IS DISTINCT FROM 'array' OR jsonb_typeof(offer->3) IS DISTINCT FROM 'array' THEN
    RETURN offer;
  END IF;
  IF jsonb_array_length(offer->0) <> jsonb_array_length(offer->3) THEN
    RETURN offer;
  END IF;
  RETURN jsonb_build_object(
    'target', offer->1,
    'cash', offer->2,
    'items', (
      SELECT coalesce(jsonb_agg(pair ORDER BY pair), '[]'::jsonb)
      FROM (
        SELECT jsonb_build_array(item, offer->3->((position - 1)::integer)) AS pair
        FROM jsonb_array_elements(offer->0) WITH ORDINALITY AS items(item, position)
      ) pairs
    )
  );
END;
$$;

REVOKE ALL ON FUNCTION private.canonical_proposal_offer(jsonb) FROM PUBLIC, anon, authenticated, service_role;

CREATE OR REPLACE FUNCTION public.create_proposal_with_receipt(
  p_request_id uuid,
  p_my_item_ids uuid[],
  p_their_item_id uuid,
  p_cash_amount_cents integer,
  p_quantities integer[]
)
RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
  sender uuid := auth.uid();
  saved private.proposal_submission_receipts;
  offer jsonb := jsonb_build_array(p_my_item_ids, p_their_item_id, p_cash_amount_cents, p_quantities);
  proposal_id uuid;
BEGIN
  IF sender IS NULL OR p_request_id IS NULL THEN RAISE EXCEPTION 'invalid_proposal_request'; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('hypou:proposal:' || sender::text || ':' || p_request_id::text, 0));
  SELECT * INTO saved FROM private.proposal_submission_receipts
  WHERE sender_id = sender AND request_id = p_request_id;
  IF FOUND THEN
    IF private.canonical_proposal_offer(saved.offer) IS DISTINCT FROM private.canonical_proposal_offer(offer) THEN
      RAISE EXCEPTION 'proposal_request_conflict';
    END IF;
    RETURN saved.match_id;
  END IF;

  proposal_id := public.create_quantity_proposal(p_my_item_ids, p_their_item_id, p_cash_amount_cents, p_quantities);
  INSERT INTO private.proposal_submission_receipts (sender_id, request_id, match_id, offer)
  VALUES (sender, p_request_id, proposal_id, offer);
  RETURN proposal_id;
END;
$$;

