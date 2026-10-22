-- Closing an item must also close proposals that still depend on it. Keep the
-- item and its media rows for the trade/conversation history.
CREATE OR REPLACE FUNCTION public.close_matches_for_deleted_item()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  linked_match public.matches;
  other_user_id uuid;
  conversation_id uuid;
BEGIN
  FOR linked_match IN
    SELECT m.*
    FROM public.matches m
    WHERE m.status IN ('proposal', 'accepted')
      AND (
        m.item_a_id = NEW.id OR m.item_b_id = NEW.id
        OR EXISTS (
          SELECT 1 FROM public.match_items mi
          WHERE mi.match_id = m.id AND mi.item_id = NEW.id
        )
      )
    FOR UPDATE OF m
  LOOP
    other_user_id := CASE WHEN linked_match.user_a_id = NEW.user_id
      THEN linked_match.user_b_id ELSE linked_match.user_a_id END;

    IF linked_match.status = 'proposal' AND linked_match.user_b_id = NEW.user_id THEN
      -- The target owner rejects; only the proposer may cancel a pending offer.
      UPDATE public.matches SET status = 'rejected' WHERE id = linked_match.id;
    ELSE
      UPDATE public.matches SET status = 'cancelled', cancelled_at = now(),
        cancelled_by = NEW.user_id, cancellation_reason = 'item_removed'
      WHERE id = linked_match.id;
    END IF;

    SELECT id INTO conversation_id FROM public.conversations
      WHERE match_id = linked_match.id LIMIT 1;
    IF conversation_id IS NOT NULL THEN
      INSERT INTO public.messages (conversation_id, sender_id, content, message_type)
      VALUES (conversation_id, NEW.user_id,
        'Negociação encerrada porque um dos itens foi removido.', 'system');
    END IF;

    INSERT INTO public.notifications (user_id, type, title, body, data)
    VALUES (other_user_id, 'trade_cancelled', 'Item removido',
      'A proposta foi encerrada porque um dos itens foi removido.',
      jsonb_build_object('match_id', linked_match.id, 'conversation_id', conversation_id));
    conversation_id := NULL;
  END LOOP;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS close_matches_for_deleted_item ON public.items;
CREATE TRIGGER close_matches_for_deleted_item
AFTER UPDATE OF status ON public.items
FOR EACH ROW
WHEN (NEW.status = 'deleted')
EXECUTE FUNCTION public.close_matches_for_deleted_item();

-- Repair offers left open by deletions made before this trigger existed.
UPDATE public.items i SET status = 'deleted'
WHERE i.status = 'deleted'
  AND EXISTS (
    SELECT 1 FROM public.matches m
    WHERE m.status IN ('proposal', 'accepted')
      AND (m.item_a_id = i.id OR m.item_b_id = i.id OR EXISTS (
        SELECT 1 FROM public.match_items mi
        WHERE mi.match_id = m.id AND mi.item_id = i.id
      ))
  );

-- Completion of an older negotiation must never resurrect a removed listing.
CREATE OR REPLACE FUNCTION public.deactivate_items_on_trade_completion()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF NEW.status = 'completed' AND OLD.status IS DISTINCT FROM 'completed' THEN
    UPDATE public.items SET status = 'inactive'
    WHERE id IN (
      SELECT item_id FROM public.match_items WHERE match_id = NEW.id
      UNION SELECT NEW.item_a_id UNION SELECT NEW.item_b_id
    ) AND status <> 'deleted';
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.close_matches_for_deleted_item() FROM PUBLIC;
