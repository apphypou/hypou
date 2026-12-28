ALTER TABLE matches ADD COLUMN IF NOT EXISTS confirmed_by_a boolean DEFAULT false;
ALTER TABLE matches ADD COLUMN IF NOT EXISTS confirmed_by_b boolean DEFAULT false;

CREATE OR REPLACE FUNCTION public.check_trade_completion()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
BEGIN
  IF NEW.confirmed_by_a = true AND NEW.confirmed_by_b = true AND NEW.status = 'accepted' THEN
    NEW.status := 'completed';
  END IF;
  RETURN NEW;
END;
$$;

ALTER TABLE public.matches
  ADD COLUMN IF NOT EXISTS cancelled_at timestamptz,
  ADD COLUMN IF NOT EXISTS cancelled_by uuid,
  ADD COLUMN IF NOT EXISTS cancellation_reason text;

CREATE TYPE public.app_role AS ENUM ('admin', 'moderator', 'user');

-- Create user_roles table
CREATE TABLE public.user_roles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid REFERENCES auth.users(id) ON DELETE CASCADE NOT NULL,
  role app_role NOT NULL,
  UNIQUE (user_id, role)
);

-- Enable RLS
ALTER TABLE public.user_roles ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION private.has_role(_user_id uuid, _role public.app_role)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1
    FROM public.user_roles
    WHERE user_id = _user_id AND role = _role
  );
$$;

REVOKE ALL ON FUNCTION private.has_role(_user_id uuid, _role public.app_role) FROM PUBLIC; GRANT EXECUTE ON FUNCTION private.has_role(_user_id uuid, _role public.app_role) TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION public.has_role(_user_id uuid, _role public.app_role) RETURNS boolean LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=public AS $$
 BEGIN
 IF current_user IN ('authenticated','anon') AND (auth.uid() IS NULL OR _user_id IS DISTINCT FROM auth.uid()) THEN RAISE EXCEPTION 'Forbidden'; END IF;
 RETURN private.has_role(_user_id,_role); END; $$;

CREATE POLICY "Admins can view all roles"
ON public.user_roles
FOR SELECT
TO authenticated
USING (public.has_role(auth.uid(), 'admin') OR auth.uid() = user_id);

-- Only admins can insert roles
CREATE POLICY "Admins can insert roles"
ON public.user_roles
FOR INSERT
TO authenticated
WITH CHECK (public.has_role(auth.uid(), 'admin'));

-- Only admins can delete roles
CREATE POLICY "Admins can delete roles"
ON public.user_roles
FOR DELETE
TO authenticated
USING (public.has_role(auth.uid(), 'admin'));

REVOKE INSERT, UPDATE, DELETE ON TABLE public.user_roles FROM anon, authenticated;

CREATE OR REPLACE FUNCTION public.enforce_matches_update_guard()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _uid uuid := auth.uid();
  _system_close boolean := false;
BEGIN
  IF _uid IS NULL OR public.has_role(_uid, 'admin'::public.app_role) THEN
    RETURN NEW;
  END IF;

  IF NEW.user_a_id IS DISTINCT FROM OLD.user_a_id
     OR NEW.user_b_id IS DISTINCT FROM OLD.user_b_id
     OR NEW.item_a_id IS DISTINCT FROM OLD.item_a_id
     OR NEW.item_b_id IS DISTINCT FROM OLD.item_b_id
     OR NEW.created_at IS DISTINCT FROM OLD.created_at
     OR NEW.cash_amount_cents IS DISTINCT FROM OLD.cash_amount_cents
     OR NEW.cash_payer_user_id IS DISTINCT FROM OLD.cash_payer_user_id THEN
    RAISE EXCEPTION 'Cannot modify immutable match fields';
  END IF;

  IF NEW.confirmed_by_a IS DISTINCT FROM OLD.confirmed_by_a
     AND _uid IS DISTINCT FROM OLD.user_a_id THEN
    RAISE EXCEPTION 'Only user_a can change confirmed_by_a';
  END IF;
  IF NEW.confirmed_by_b IS DISTINCT FROM OLD.confirmed_by_b
     AND _uid IS DISTINCT FROM OLD.user_b_id THEN
    RAISE EXCEPTION 'Only user_b can change confirmed_by_b';
  END IF;

  IF NEW.status IS DISTINCT FROM OLD.status THEN
    IF OLD.status IN ('completed', 'cancelled', 'rejected') THEN
      RAISE EXCEPTION 'Cannot change status from %', OLD.status;
    END IF;
    IF OLD.status = 'proposal' AND NEW.status IN ('accepted', 'rejected')
       AND _uid IS DISTINCT FROM OLD.user_b_id THEN
      RAISE EXCEPTION 'Only target owner can accept/reject proposal';
    END IF;

    IF NEW.status = 'cancelled' AND pg_trigger_depth() > 1 THEN
      SELECT EXISTS (
        SELECT 1 FROM public.matches completed
        WHERE completed.id <> OLD.id AND completed.status = 'completed'
          AND (
            OLD.item_a_id IN (completed.item_a_id, completed.item_b_id)
            OR OLD.item_b_id IN (completed.item_a_id, completed.item_b_id)
            OR EXISTS (
              SELECT 1 FROM public.match_items other_item
              JOIN public.match_items completed_item ON completed_item.item_id = other_item.item_id
              WHERE other_item.match_id = OLD.id AND completed_item.match_id = completed.id
            )
          )
      ) INTO _system_close;
    END IF;

    IF NEW.status = 'cancelled' THEN
      IF OLD.status = 'proposal' AND NOT _system_close AND _uid IS DISTINCT FROM OLD.user_a_id THEN
        RAISE EXCEPTION 'Only proposer can cancel proposal';
      END IF;
      IF OLD.status = 'accepted' AND NOT _system_close AND _uid NOT IN (OLD.user_a_id, OLD.user_b_id) THEN
        RAISE EXCEPTION 'Only participants can cancel an accepted negotiation';
      END IF;
      IF OLD.status NOT IN ('proposal', 'accepted') THEN
        RAISE EXCEPTION 'Cannot cancel a match from status %', OLD.status;
      END IF;
    END IF;
    IF NEW.status = 'completed' THEN
      IF OLD.status <> 'accepted'
         OR NOT (COALESCE(NEW.confirmed_by_a, false) AND COALESCE(NEW.confirmed_by_b, false)) THEN
        RAISE EXCEPTION 'Cannot complete match before both confirmations';
      END IF;
    END IF;
  END IF;

  IF NEW.cancelled_at IS DISTINCT FROM OLD.cancelled_at
     OR NEW.cancelled_by IS DISTINCT FROM OLD.cancelled_by
     OR NEW.cancellation_reason IS DISTINCT FROM OLD.cancellation_reason THEN
    IF NEW.status <> 'cancelled' OR OLD.status NOT IN ('proposal', 'accepted') THEN
      RAISE EXCEPTION 'Invalid cancellation metadata change';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_matches_update_guard ON public.matches;
CREATE TRIGGER trg_matches_update_guard
BEFORE UPDATE ON public.matches
FOR EACH ROW EXECUTE FUNCTION public.enforce_matches_update_guard();

-- Auto-complete when both confirmations are true (uses existing function)
DROP TRIGGER IF EXISTS trg_matches_auto_complete ON public.matches;
CREATE TRIGGER trg_matches_auto_complete
BEFORE UPDATE ON public.matches
FOR EACH ROW EXECUTE FUNCTION public.check_trade_completion();

CREATE TABLE IF NOT EXISTS public.trade_item_reservations (
 item_id uuid PRIMARY KEY REFERENCES public.items(id),
 match_id uuid NOT NULL REFERENCES public.matches(id) ON DELETE CASCADE
);
ALTER TABLE public.trade_item_reservations ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.trade_item_reservations FROM anon,authenticated;
CREATE POLICY "Participants read reserved items" ON public.trade_item_reservations
 FOR SELECT TO authenticated USING(public.is_match_participant(match_id));
GRANT SELECT ON public.trade_item_reservations TO authenticated;
CREATE INDEX trade_item_reservations_match_idx ON public.trade_item_reservations(match_id);

ALTER TABLE public.trade_item_reservations DROP CONSTRAINT trade_item_reservations_pkey;
ALTER TABLE public.trade_item_reservations ADD PRIMARY KEY(item_id,match_id),
 ADD COLUMN quantity integer NOT NULL DEFAULT 1 CHECK(quantity BETWEEN 1 AND 9999);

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

DROP TRIGGER IF EXISTS reserve_trade_items ON public.matches;
CREATE TRIGGER zz_reserve_trade_items BEFORE UPDATE ON public.matches FOR EACH ROW EXECUTE FUNCTION public.reserve_trade_items();
REVOKE ALL ON FUNCTION public.reserve_trade_items() FROM PUBLIC;
REVOKE UPDATE,DELETE ON public.match_items FROM anon,authenticated;

DROP TRIGGER IF EXISTS trg_enforce_item_value_lock ON public.items;
CREATE TRIGGER trg_enforce_item_value_lock BEFORE UPDATE ON public.items
  FOR EACH ROW EXECUTE FUNCTION public.enforce_item_value_lock();

CREATE OR REPLACE FUNCTION public.accept_match(p_match_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _match public.matches;
  _uid uuid := auth.uid();
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;
  SELECT * INTO _match FROM public.matches WHERE id = p_match_id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Proposta não encontrada'; END IF;
  IF _uid <> _match.user_b_id THEN RAISE EXCEPTION 'Apenas o dono do item pode aceitar a proposta'; END IF;
  IF _match.status <> 'proposal' THEN RAISE EXCEPTION 'Esta proposta já foi respondida'; END IF;

  UPDATE public.matches SET status = 'accepted' WHERE id = p_match_id;
  RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION public.confirm_trade_delivery(p_match_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _match public.matches;
  _uid uuid := auth.uid();
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;
  SELECT * INTO _match FROM public.matches WHERE id = p_match_id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Troca não encontrada'; END IF;
  IF _uid NOT IN (_match.user_a_id, _match.user_b_id) THEN RAISE EXCEPTION 'Você não faz parte desta troca'; END IF;
  IF _match.status <> 'accepted' THEN RAISE EXCEPTION 'Esta troca não pode ser confirmada'; END IF;

  IF _uid = _match.user_a_id AND NOT COALESCE(_match.confirmed_by_a, false) THEN
    UPDATE public.matches SET confirmed_by_a = true WHERE id = p_match_id;
  ELSIF _uid = _match.user_b_id AND NOT COALESCE(_match.confirmed_by_b, false) THEN
    UPDATE public.matches SET confirmed_by_b = true WHERE id = p_match_id;
  END IF;
  RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.accept_match(uuid) FROM PUBLIC;

REVOKE ALL ON FUNCTION public.confirm_trade_delivery(uuid) FROM PUBLIC;

GRANT EXECUTE ON FUNCTION public.accept_match(uuid) TO authenticated;

GRANT EXECUTE ON FUNCTION public.confirm_trade_delivery(uuid) TO authenticated;
