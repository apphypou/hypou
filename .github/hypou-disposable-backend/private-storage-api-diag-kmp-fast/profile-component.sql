CREATE TABLE public.profiles (
  id UUID NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
  user_id UUID NOT NULL UNIQUE REFERENCES auth.users(id) ON DELETE CASCADE,
  display_name TEXT,
  avatar_url TEXT,
  bio TEXT,
  location TEXT,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
  updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;

ALTER TABLE profiles ADD COLUMN IF NOT EXISTS terms_accepted_at timestamptz;

-- Persist explicit signup consent with the profile, before email verification.
CREATE OR REPLACE FUNCTION public.handle_new_user()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
BEGIN
  INSERT INTO public.profiles (user_id, display_name, terms_accepted_at)
  VALUES (
    NEW.id,
    left(coalesce(nullif(btrim(NEW.raw_user_meta_data->>'display_name',U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B'),''),nullif(btrim(NEW.raw_user_meta_data->>'full_name',U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B'),''),'Usuário'),80),
    CASE WHEN NEW.raw_user_meta_data -> 'terms_accepted' = 'true'::jsonb THEN NEW.created_at END
  );
  RETURN NEW;
END; $function$;

REVOKE ALL ON FUNCTION public.handle_new_user() FROM PUBLIC;

CREATE TRIGGER on_auth_user_created
  AFTER INSERT ON auth.users
  FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS subscription_tier TEXT NOT NULL DEFAULT 'free',
  ADD COLUMN IF NOT EXISTS subscription_expires_at TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS onboarding_completed BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS phone TEXT;

CREATE TABLE public.user_categories (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  category TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(user_id, category)
);
ALTER TABLE public.user_categories ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$ LANGUAGE plpgsql SET search_path = public;

CREATE TRIGGER update_profiles_updated_at
  BEFORE UPDATE ON public.profiles
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

CREATE POLICY "Users can view own profile"
ON public.profiles FOR SELECT TO authenticated
USING (auth.uid() = user_id);

CREATE POLICY "Users can insert their own profile" ON public.profiles
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can update their own profile" ON public.profiles
  FOR UPDATE TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users can delete own categories" ON public.user_categories
  FOR DELETE TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users can insert own categories" ON public.user_categories
  FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can view own categories" ON public.user_categories
  FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.replace_user_categories(p_user_id uuid, p_categories text[])
RETURNS void LANGUAGE plpgsql SECURITY INVOKER SET search_path = public AS $$
BEGIN
  IF auth.uid() IS NULL OR auth.uid() <> p_user_id THEN
    RAISE EXCEPTION 'Not authorized';
  END IF;
  IF p_categories IS NULL THEN RAISE EXCEPTION 'Categories are required'; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(p_user_id::text, 0));
  DELETE FROM public.user_categories WHERE user_id = p_user_id;
  INSERT INTO public.user_categories(user_id, category)
    SELECT p_user_id, category FROM (SELECT DISTINCT unnest(p_categories) AS category) categories;
END;
$$;
REVOKE ALL ON FUNCTION public.replace_user_categories(uuid, text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.replace_user_categories(uuid, text[]) TO authenticated;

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

CREATE TRIGGER validate_catalogue_fields BEFORE INSERT OR UPDATE ON public.user_categories FOR EACH ROW EXECUTE FUNCTION public.validate_catalogue_fields();

REVOKE ALL ON FUNCTION public.validate_catalogue_fields() FROM PUBLIC;

CREATE OR REPLACE FUNCTION public.validate_profile_fields()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE avatar_path text; origin text;
BEGIN
 IF TG_OP='INSERT' OR NEW.display_name IS DISTINCT FROM OLD.display_name THEN
  IF NEW.display_name IS NULL OR length(btrim(NEW.display_name,U&'\0009\000A\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF')) NOT BETWEEN 1 AND 80 THEN RAISE EXCEPTION 'invalid_profile_fields'; END IF;
 END IF;
 IF (TG_OP='INSERT' OR NEW.bio IS DISTINCT FROM OLD.bio) AND length(coalesce(NEW.bio,''))>500 THEN RAISE EXCEPTION 'invalid_profile_fields'; END IF;
 IF NEW.avatar_url IS NOT NULL AND (TG_OP='INSERT' OR NEW.avatar_url IS DISTINCT FROM OLD.avatar_url) THEN
  SELECT rtrim(value,'/') INTO origin FROM public.runtime_settings WHERE name='storage_public_origin';
  avatar_path := origin || '/storage/v1/object/public/avatars/'||NEW.user_id||'/';
  IF NEW.avatar_url !~ '^https?://[^/]+/storage/v1/object/public/avatars/'
    OR origin IS NULL OR left(NEW.avatar_url,length(avatar_path))<>avatar_path
    OR NEW.avatar_url !~ '/[A-Za-z0-9_-]+[.](jpg|jpeg|png|webp|heic|heif)([?].*)?$' THEN RAISE EXCEPTION 'invalid_avatar_url'; END IF;
  IF NOT EXISTS(SELECT 1 FROM storage.objects o WHERE bucket_id='avatars' AND name=split_part(split_part(NEW.avatar_url,'/avatars/',2),'?',1)) THEN RAISE EXCEPTION 'avatar_not_found'; END IF;
 END IF;
 RETURN NEW;
END; $function$;

CREATE TRIGGER validate_profile_fields BEFORE INSERT OR UPDATE ON public.profiles FOR EACH ROW EXECUTE FUNCTION public.validate_profile_fields();
REVOKE ALL ON FUNCTION public.validate_profile_fields() FROM PUBLIC;

