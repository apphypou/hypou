BEGIN;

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

COMMIT;
