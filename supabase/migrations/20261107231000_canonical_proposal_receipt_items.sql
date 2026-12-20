BEGIN;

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

COMMIT;
