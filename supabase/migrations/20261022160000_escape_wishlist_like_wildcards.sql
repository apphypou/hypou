CREATE OR REPLACE FUNCTION public.normalize_wishlist_text(value text)
RETURNS text
LANGUAGE sql
IMMUTABLE
STRICT
SET search_path = public
AS $$
  SELECT replace(
    replace(
      replace(
        btrim(regexp_replace(
          translate(lower(value), 'áàâãäéèêëíìîïóòôõöúùûüç', 'aaaaaeeeeiiiiooooouuuuc'),
          '\s+', ' ', 'g'
        )),
        chr(92), '＼'
      ),
      '%', '％'
    ),
    '_', '＿'
  );
$$;
