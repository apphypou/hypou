REVOKE ALL ON FUNCTION public.nearby_items(double precision, double precision, double precision, uuid, integer)
  FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.nearby_items(double precision, double precision, double precision, uuid, integer)
  TO service_role;
