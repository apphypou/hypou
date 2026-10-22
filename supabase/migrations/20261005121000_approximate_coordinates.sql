BEGIN;
CREATE OR REPLACE FUNCTION public.minimize_location_coordinates()
RETURNS trigger LANGUAGE plpgsql SET search_path = public AS $$
BEGIN
  IF (NEW.latitude IS NULL) <> (NEW.longitude IS NULL) THEN
    RAISE EXCEPTION 'Informe ambas as coordenadas ou nenhuma';
  END IF;
  IF NEW.latitude IS NOT NULL THEN
    IF NOT (NEW.latitude BETWEEN -90 AND 90 AND NEW.longitude BETWEEN -180 AND 180) THEN
      RAISE EXCEPTION 'Coordenadas inválidas';
    END IF;
    NEW.latitude := round(NEW.latitude::numeric,1);
    NEW.longitude := round(NEW.longitude::numeric,1);
  END IF;
  RETURN NEW;
END;
$$;
CREATE TRIGGER minimize_profile_coordinates BEFORE INSERT OR UPDATE OF latitude,longitude ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.minimize_location_coordinates();
CREATE TRIGGER minimize_item_coordinates BEFORE INSERT OR UPDATE OF latitude,longitude ON public.items
FOR EACH ROW EXECUTE FUNCTION public.minimize_location_coordinates();
UPDATE public.profiles SET latitude=NULL,longitude=NULL WHERE (latitude IS NULL) <> (longitude IS NULL);
UPDATE public.items SET latitude=NULL,longitude=NULL WHERE (latitude IS NULL) <> (longitude IS NULL);
UPDATE public.profiles SET latitude=latitude,longitude=longitude WHERE latitude IS NOT NULL;
UPDATE public.items SET latitude=latitude,longitude=longitude WHERE latitude IS NOT NULL;
COMMIT;
