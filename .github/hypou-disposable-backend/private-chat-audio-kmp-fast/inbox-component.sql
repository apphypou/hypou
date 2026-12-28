CREATE TABLE public.item_images (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  item_id UUID NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  image_url TEXT NOT NULL,
  position INTEGER NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.item_images ENABLE ROW LEVEL SECURITY;

CREATE INDEX idx_item_images_item ON public.item_images(item_id);

alter table public.item_images
  add column if not exists focal_x numeric not null default 50,
  add column if not exists focal_y numeric not null default 50;
alter table public.item_images
  drop constraint if exists item_images_focal_x_range;
alter table public.item_images
  add constraint item_images_focal_x_range
  check (focal_x >= 0 and focal_x <= 100);
alter table public.item_images
  drop constraint if exists item_images_focal_y_range;
alter table public.item_images
  add constraint item_images_focal_y_range
  check (focal_y >= 0 and focal_y <= 100);

alter table public.item_images
  add column if not exists focal_scale numeric not null default 1;

alter table public.item_images
  drop constraint if exists item_images_focal_scale_range;

alter table public.item_images
  add constraint item_images_focal_scale_range
  check (focal_scale >= 1 and focal_scale <= 4);

DROP POLICY IF EXISTS "Anyone can view item images" ON public.item_images;
CREATE POLICY "Visible item media references" ON public.item_images
  FOR SELECT USING (EXISTS (
    SELECT 1 FROM public.items i WHERE i.id = item_images.item_id
  ));

-- Per-user archive state. The conversation itself remains intact so trade and
-- safety history is available even after a block, cancellation, or item deletion.
create table if not exists public.conversation_archives (
  user_id uuid not null references auth.users(id) on delete cascade,
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  archived_at timestamptz not null default now(),
  primary key (user_id, conversation_id)
);

create index if not exists conversation_archives_conversation_id_idx
  on public.conversation_archives (conversation_id);

alter table public.conversation_archives enable row level security;

-- An archive row is personal, but it must also belong to a conversation from a
-- match that the current user participates in. Checking only user_id would let
-- an authenticated user archive an arbitrary conversation UUID.
drop policy if exists "Users manage their own conversation archives" on public.conversation_archives;
drop policy if exists "Conversation archive rows are visible to participants" on public.conversation_archives;
drop policy if exists "Participants can archive their conversations" on public.conversation_archives;
drop policy if exists "Participants can unarchive their conversations" on public.conversation_archives;

create policy "Conversation archive rows are visible to participants"
  on public.conversation_archives
  for select
  to authenticated
  using (
    user_id = auth.uid()
    and exists (
      select 1
      from public.conversations c
      join public.matches m on m.id = c.match_id
      where c.id = conversation_archives.conversation_id
        and (m.user_a_id = auth.uid() or m.user_b_id = auth.uid())
    )
  );

create policy "Participants can archive their conversations"
  on public.conversation_archives
  for insert
  to authenticated
  with check (
    user_id = auth.uid()
    and exists (
      select 1
      from public.conversations c
      join public.matches m on m.id = c.match_id
      where c.id = conversation_archives.conversation_id
        and (m.user_a_id = auth.uid() or m.user_b_id = auth.uid())
    )
  );

create policy "Participants can unarchive their conversations"
  on public.conversation_archives
  for delete
  to authenticated
  using (
    user_id = auth.uid()
    and exists (
      select 1
      from public.conversations c
      join public.matches m on m.id = c.match_id
      where c.id = conversation_archives.conversation_id
        and (m.user_a_id = auth.uid() or m.user_b_id = auth.uid())
    )
  );

-- A "new hype" is personal: opening a conversation clears the highlight only
-- for that participant, without changing the other participant's inbox.
CREATE TABLE IF NOT EXISTS public.conversation_hype_states (
  conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  user_id uuid NOT NULL,
  opened_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (conversation_id, user_id)
);

CREATE INDEX IF NOT EXISTS conversation_hype_states_user_id_idx
  ON public.conversation_hype_states (user_id, opened_at DESC);

ALTER TABLE public.conversation_hype_states ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Participants manage their own conversation hype state"
  ON public.conversation_hype_states;

CREATE POLICY "Participants manage their own conversation hype state"
  ON public.conversation_hype_states
  FOR ALL
  TO authenticated
  USING (
    user_id = auth.uid()
    AND EXISTS (
      SELECT 1
      FROM public.conversations c
      JOIN public.matches m ON m.id = c.match_id
      WHERE c.id = conversation_hype_states.conversation_id
        AND auth.uid() IN (m.user_a_id, m.user_b_id)
    )
  )
  WITH CHECK (
    user_id = auth.uid()
    AND EXISTS (
      SELECT 1
      FROM public.conversations c
      JOIN public.matches m ON m.id = c.match_id
      WHERE c.id = conversation_hype_states.conversation_id
        AND auth.uid() IN (m.user_a_id, m.user_b_id)
    )
  );

CREATE TABLE IF NOT EXISTS public.profile_directory (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL UNIQUE,
  display_name text,
  avatar_url text,
  bio text,
  location text,
  created_at timestamptz,
  updated_at timestamptz,
  onboarding_completed boolean
);

INSERT INTO public.profile_directory (
  id, user_id, display_name, avatar_url, bio, location,
  created_at, updated_at, onboarding_completed
)
SELECT id, user_id, display_name, avatar_url, bio, location,
       created_at, updated_at, onboarding_completed
FROM public.profiles
ON CONFLICT (id) DO UPDATE SET
  user_id = EXCLUDED.user_id,
  display_name = EXCLUDED.display_name,
  avatar_url = EXCLUDED.avatar_url,
  bio = EXCLUDED.bio,
  location = EXCLUDED.location,
  created_at = EXCLUDED.created_at,
  updated_at = EXCLUDED.updated_at,
  onboarding_completed = EXCLUDED.onboarding_completed;

ALTER TABLE public.profile_directory ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Anyone can read profile directory" ON public.profile_directory;
CREATE POLICY "Anyone can read profile directory"
  ON public.profile_directory FOR SELECT TO anon, authenticated
  USING (true);

CREATE OR REPLACE FUNCTION public.sync_profile_directory()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    DELETE FROM public.profile_directory WHERE id = OLD.id;
    RETURN OLD;
  END IF;

  INSERT INTO public.profile_directory (
    id, user_id, display_name, avatar_url, bio, location,
    created_at, updated_at, onboarding_completed
  ) VALUES (
    NEW.id, NEW.user_id, NEW.display_name, NEW.avatar_url, NEW.bio, NEW.location,
    NEW.created_at, NEW.updated_at, NEW.onboarding_completed
  )
  ON CONFLICT (id) DO UPDATE SET
    user_id = EXCLUDED.user_id,
    display_name = EXCLUDED.display_name,
    avatar_url = EXCLUDED.avatar_url,
    bio = EXCLUDED.bio,
    location = EXCLUDED.location,
    created_at = EXCLUDED.created_at,
    updated_at = EXCLUDED.updated_at,
    onboarding_completed = EXCLUDED.onboarding_completed;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS sync_profile_directory_from_profiles ON public.profiles;
CREATE TRIGGER sync_profile_directory_from_profiles
AFTER INSERT OR UPDATE OR DELETE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.sync_profile_directory();

CREATE OR REPLACE VIEW public.public_profiles
WITH (security_invoker = true, security_barrier = true)
AS
SELECT id, user_id, display_name, avatar_url, bio, location,
       created_at, updated_at, onboarding_completed
FROM public.profile_directory;

REVOKE ALL ON TABLE public.profile_directory FROM PUBLIC, anon, authenticated;
GRANT SELECT ON TABLE public.profile_directory TO anon, authenticated;
REVOKE ALL ON TABLE public.public_profiles FROM PUBLIC, anon, authenticated;
GRANT SELECT ON TABLE public.public_profiles TO anon, authenticated;
REVOKE ALL ON FUNCTION public.sync_profile_directory() FROM PUBLIC, anon, authenticated;

CREATE TABLE public.runtime_settings(name text PRIMARY KEY,value text NOT NULL);
ALTER TABLE public.runtime_settings ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.runtime_settings FROM PUBLIC,anon,authenticated;
GRANT ALL ON public.runtime_settings TO service_role;
CREATE POLICY "Service manages runtime settings" ON public.runtime_settings TO service_role USING(true) WITH CHECK(true);

CREATE OR REPLACE VIEW public.public_profiles AS SELECT id,user_id,display_name,
 CASE WHEN avatar_url LIKE (SELECT rtrim(value,'/')||'/storage/v1/object/public/avatars/' FROM public.runtime_settings WHERE name='storage_public_origin') || '%' THEN avatar_url ELSE NULL END AS avatar_url,
 bio,location,created_at,updated_at,onboarding_completed FROM public.profile_directory
 WHERE NOT private.users_blocked(auth.uid(),user_id);

ALTER VIEW public.public_profiles SET (security_invoker = false, security_barrier = true);
REVOKE ALL ON public.profile_directory FROM PUBLIC, anon, authenticated;

CREATE INDEX IF NOT EXISTS messages_preview_cursor_idx ON public.messages
  (conversation_id, created_at DESC, id DESC) WHERE deleted_at IS NULL AND message_type <> 'system';
CREATE INDEX IF NOT EXISTS messages_history_cursor_idx ON public.messages (conversation_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS messages_unread_idx ON public.messages (conversation_id, sender_id)
  WHERE read_at IS NULL AND deleted_at IS NULL;

CREATE OR REPLACE FUNCTION public.conversation_page(
  p_mode text DEFAULT 'main', p_limit integer DEFAULT 30,
  p_before timestamptz DEFAULT NULL, p_before_id uuid DEFAULT NULL
) RETURNS SETOF jsonb LANGUAGE sql STABLE SECURITY INVOKER SET search_path = public AS $$
  WITH summaries AS (
    SELECT c.id, c.match_id, c.created_at, m.updated_at, m.status AS match_status,
      m.item_a_id IS NULL AS cash_only, m.cash_amount_cents,
      CASE WHEN m.user_a_id = (SELECT auth.uid()) THEN m.user_b_id ELSE m.user_a_id END AS other_id,
      CASE WHEN m.item_a_id IS NULL OR m.user_a_id = (SELECT auth.uid()) THEN m.item_b_id ELSE m.item_a_id END AS other_item_id,
      CASE WHEN m.user_a_id = (SELECT auth.uid()) THEN m.item_a_id ELSE m.item_b_id END AS my_item_id,
      to_jsonb(preview) AS last_message,
      COALESCE(preview.created_at, m.updated_at, c.created_at) AS last_message_at,
      unread.total AS unread_count, h.opened_at AS hype_opened_at
    FROM public.conversations c JOIN public.matches m ON m.id = c.match_id
    LEFT JOIN LATERAL (
      SELECT msg.* FROM public.messages msg WHERE msg.conversation_id = c.id
        AND msg.deleted_at IS NULL AND msg.message_type <> 'system'
      ORDER BY msg.created_at DESC, msg.id DESC LIMIT 1
    ) preview ON true
    CROSS JOIN LATERAL (
      SELECT count(*) AS total FROM public.messages msg WHERE msg.conversation_id = c.id
        AND msg.sender_id <> (SELECT auth.uid()) AND msg.read_at IS NULL AND msg.deleted_at IS NULL
    ) unread
    LEFT JOIN public.conversation_archives a ON a.conversation_id = c.id AND a.user_id = (SELECT auth.uid())
    LEFT JOIN public.conversation_hype_states h ON h.conversation_id = c.id AND h.user_id = (SELECT auth.uid())
    WHERE (m.user_a_id = (SELECT auth.uid()) OR m.user_b_id = (SELECT auth.uid()))
      AND m.status IN ('accepted','completed','cancelled','rejected')
      AND (p_mode = 'all' OR (p_mode = 'archived' AND a.conversation_id IS NOT NULL)
        OR (p_mode = 'main' AND (a.conversation_id IS NULL OR
          (unread.total > 0 AND preview.sender_id IS DISTINCT FROM (SELECT auth.uid())))))
  ), page AS (
    SELECT * FROM summaries s
    WHERE p_before IS NULL OR (s.last_message_at, s.id) < (p_before, p_before_id)
    ORDER BY s.last_message_at DESC, s.id DESC LIMIT LEAST(GREATEST(p_limit,1),100)
  )
  SELECT (to_jsonb(p) - 'other_id' - 'other_item_id' - 'my_item_id') || jsonb_build_object(
    'other_user', jsonb_build_object('user_id',p.other_id,'display_name',u.display_name,'avatar_url',u.avatar_url),
    'other_item', jsonb_build_object('name',COALESCE(i.name,'Item'),'market_value',COALESCE(i.market_value,0),'image_url',img.image_url),
    'my_item', jsonb_build_object('name',COALESCE(mine.name,'Item'))
  ) FROM page p
  LEFT JOIN public.public_profiles u ON u.user_id = p.other_id
  LEFT JOIN public.items i ON i.id = p.other_item_id
  LEFT JOIN public.items mine ON mine.id = p.my_item_id
  LEFT JOIN LATERAL (SELECT image_url FROM public.item_images WHERE item_id = p.other_item_id ORDER BY position, id LIMIT 1) img ON true
  ORDER BY p.last_message_at DESC, p.id DESC;
$$;
REVOKE ALL ON FUNCTION public.conversation_page(text, integer, timestamptz, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.conversation_page(text, integer, timestamptz, uuid) TO authenticated;

ALTER FUNCTION public.conversation_page(text,integer,timestamptz,uuid) SECURITY DEFINER;
