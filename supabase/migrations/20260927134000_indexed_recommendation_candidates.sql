CREATE INDEX IF NOT EXISTS items_active_recent_cursor_idx ON public.items(created_at DESC,id DESC) WHERE status='active';
CREATE INDEX IF NOT EXISTS items_active_category_cursor_idx ON public.items(category,created_at DESC,id DESC) WHERE status='active';

CREATE OR REPLACE FUNCTION public.recommended_items(p_user_id uuid,p_limit integer DEFAULT 50)
RETURNS TABLE(id uuid,user_id uuid,name text,description text,category text,condition text,market_value integer,
 margin_up integer,margin_down integer,location text,status text,created_at timestamptz,updated_at timestamptz,
 relevance_score double precision,matched_item_id uuid,matched_item_name text,matched_item_image text,matched_items_count integer)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path=public AS $$
BEGIN
 IF auth.uid() IS NULL OR auth.uid()<>p_user_id THEN RAISE EXCEPTION 'Unauthorized'; END IF;
 RETURN QUERY
 WITH own AS MATERIALIZED (
  SELECT i.id,i.name,i.category,i.market_value,
    round(i.market_value*(1-i.margin_down/100.0))::integer AS low,
    round(i.market_value*(1+i.margin_up/100.0))::integer AS high
  FROM public.items i WHERE i.user_id=p_user_id AND i.status='active'
 ), eligible AS NOT MATERIALIZED (
  SELECT i.* FROM public.items i WHERE i.status='active' AND i.user_id<>p_user_id
    AND NOT EXISTS(SELECT 1 FROM public.swipes sw WHERE sw.swiper_id=p_user_id AND sw.item_id=i.id)
    AND NOT EXISTS(SELECT 1 FROM public.blocked_users b WHERE
      (b.blocker_id=p_user_id AND b.blocked_id=i.user_id) OR (b.blocker_id=i.user_id AND b.blocked_id=p_user_id))
 ), candidate_ids AS MATERIALIZED (
  -- A top-N candidate in each relevance tier must occur in a contributing
  -- item's top-N by date/id. Union those small lists before scoring/hydration.
  SELECT DISTINCT pool.id FROM (
    SELECT recent.id FROM own o CROSS JOIN LATERAL (
      SELECT e.id FROM eligible e WHERE e.category=o.category AND e.market_value BETWEEN o.low AND o.high
      ORDER BY e.created_at DESC,e.id DESC LIMIT LEAST(GREATEST(p_limit,1),100)
    ) recent
    UNION ALL
    SELECT priced.id FROM own o CROSS JOIN LATERAL (
      SELECT e.id FROM eligible e WHERE e.market_value BETWEEN o.low AND o.high
      ORDER BY e.created_at DESC,e.id DESC LIMIT LEAST(GREATEST(p_limit,1),100)
    ) priced
    UNION ALL
    (SELECT e.id FROM eligible e ORDER BY e.created_at DESC,e.id DESC LIMIT LEAST(GREATEST(p_limit,1),100))
  ) pool
 ), candidates AS MATERIALIZED (
  SELECT i.*,(CASE WHEN EXISTS(SELECT 1 FROM own o WHERE i.market_value BETWEEN o.low AND o.high AND o.category=i.category) THEN 1.0
    WHEN EXISTS(SELECT 1 FROM own o WHERE i.market_value BETWEEN o.low AND o.high) THEN 0.7 ELSE 0.3 END)::double precision AS score
  FROM public.items i JOIN candidate_ids ids ON ids.id=i.id
  ORDER BY score DESC,i.created_at DESC,i.id DESC LIMIT LEAST(GREATEST(p_limit,1),100)
 )
 SELECT c.id,c.user_id,c.name,c.description,c.category,c.condition,c.market_value,c.margin_up,c.margin_down,c.location,
   c.status,c.created_at,c.updated_at,c.score,best.id,best.name,img.image_url,COALESCE(best.total,0)::integer
 FROM candidates c
 LEFT JOIN LATERAL (
  SELECT o.id,o.name,count(*) OVER() AS total FROM own o WHERE c.market_value BETWEEN o.low AND o.high
  ORDER BY (o.category=c.category) DESC,abs(c.market_value-o.market_value),o.id LIMIT 1
 ) best ON true
 LEFT JOIN LATERAL (SELECT ii.image_url FROM public.item_images ii WHERE ii.item_id=best.id ORDER BY ii.position,ii.id LIMIT 1) img ON true
 ORDER BY c.score DESC,c.created_at DESC,c.id DESC;
END;
$$;
REVOKE ALL ON FUNCTION public.recommended_items(uuid,integer) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.recommended_items(uuid,integer) TO authenticated;
