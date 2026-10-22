-- Match deletion cascades reservation rows, but must also release their counters.
CREATE OR REPLACE FUNCTION public.release_deleted_trade_inventory()
RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public
AS $$
DECLARE listing record;
BEGIN
  FOR listing IN
    SELECT i.id, r.quantity
    FROM public.trade_item_reservations r
    JOIN public.items i ON i.id = r.item_id
    WHERE r.match_id = OLD.id
    ORDER BY i.id FOR UPDATE OF i
  LOOP
    UPDATE public.items
    SET reserved_quantity = reserved_quantity - listing.quantity
    WHERE id = listing.id;
  END LOOP;
  RETURN OLD;
END;
$$;
REVOKE ALL ON FUNCTION public.release_deleted_trade_inventory() FROM PUBLIC, anon, authenticated;
DROP TRIGGER IF EXISTS release_deleted_trade_inventory ON public.matches;
CREATE TRIGGER release_deleted_trade_inventory
BEFORE DELETE ON public.matches
FOR EACH ROW EXECUTE FUNCTION public.release_deleted_trade_inventory();

-- Block inventory writers before taking the repair snapshot; quantities stay unchanged.
LOCK TABLE public.items IN SHARE ROW EXCLUSIVE MODE;
WITH expected AS (
  SELECT i.id, coalesce(sum(r.quantity), 0)::integer AS reserved
  FROM public.items i
  LEFT JOIN public.trade_item_reservations r ON r.item_id = i.id
  GROUP BY i.id
)
UPDATE public.items i SET reserved_quantity = e.reserved
FROM expected e
WHERE i.id = e.id AND i.reserved_quantity IS DISTINCT FROM e.reserved;
