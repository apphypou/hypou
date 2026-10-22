-- Match the native form minimum and its condition catalogue at the API boundary.
CREATE OR REPLACE FUNCTION public.validate_catalogue_fields()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO 'public'
AS $function$
DECLARE cats text[]:=ARRAY['Celulares','Carros & Motos','Moda','Itens de Casa','Imóveis','Videogames','Eletrônicos','Esportes','Livros','Instrumentos','Ferramentas','Outros'];
BEGIN
 IF TG_TABLE_NAME='items' THEN
  IF (TG_OP='INSERT' OR NEW.condition IS DISTINCT FROM OLD.condition) AND (NEW.condition IS NULL OR NEW.condition NOT IN ('new','like_new','used','worn')) THEN RAISE EXCEPTION 'invalid_item_condition'; END IF;
  IF length(btrim(NEW.name,U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B')) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.description,''))>5000
    OR NEW.market_value<100 OR NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_item_fields'; END IF;
 ELSIF TG_TABLE_NAME='wishlist_items' THEN
  IF length(btrim(NEW.name,U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B')) NOT BETWEEN 1 AND 120 OR length(coalesce(NEW.details,''))>500 OR length(coalesce(NEW.brand_model,''))>120
    OR (NEW.category IS NOT NULL AND NOT(NEW.category=ANY(cats))) THEN RAISE EXCEPTION 'invalid_wishlist_fields'; END IF;
 ELSIF TG_TABLE_NAME='user_categories' THEN
  IF NOT(NEW.category=ANY(cats)) THEN RAISE EXCEPTION 'invalid_category'; END IF;
 ELSIF TG_TABLE_NAME='ratings' THEN
  IF length(coalesce(NEW.comment,''))>300 OR public.is_user_suspended(NEW.rater_id) THEN RAISE EXCEPTION 'invalid_rating'; END IF;
 END IF;
 RETURN NEW;
END; $function$;
