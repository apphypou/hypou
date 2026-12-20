BEGIN;

ALTER POLICY "Users can record their own product events" ON public.product_events
  WITH CHECK (auth.uid() = user_id AND event_name <> 'trade_completed');

CREATE FUNCTION private.record_trade_completion_event()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  actor_id uuid := auth.uid();
BEGIN
  IF actor_id IN (NEW.user_a_id, NEW.user_b_id) THEN
    INSERT INTO public.product_events (user_id, event_name, properties)
    VALUES (actor_id, 'trade_completed', jsonb_build_object('match_id', NEW.id));
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.record_trade_completion_event() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER record_trade_completion_event
  AFTER UPDATE ON public.matches
  FOR EACH ROW
  WHEN (OLD.status IS DISTINCT FROM NEW.status AND NEW.status = 'completed')
  EXECUTE FUNCTION private.record_trade_completion_event();

COMMIT;
