alter table public.items
  alter column status SET DEFAULT 'pending_moderation',
  add column if not exists moderation_reason text,
  add column if not exists moderation_reason_code text,
  add column if not exists moderation_model text,
  add column if not exists moderated_at timestamptz;

create or replace function public.enforce_item_moderation_status()
returns trigger
language plpgsql
set search_path = public
as $$
declare
  content_changed boolean := false;
begin
  if auth.role() = 'service_role' then
    return new;
  end if;

  if tg_op = 'INSERT' then
    NEW.status := 'pending_moderation';
    new.moderation_reason := null;
    new.moderation_reason_code := null;
    new.moderation_model := null;
    new.moderated_at := null;
    return new;
  end if;

  new.moderation_reason := old.moderation_reason;
  new.moderation_reason_code := old.moderation_reason_code;
  new.moderation_model := old.moderation_model;
  new.moderated_at := old.moderated_at;

  content_changed := row(
    new.name, new.description, new.category, new.condition, new.market_value,
    new.location, new.margin_up, new.margin_down
  ) is distinct from row(
    old.name, old.description, old.category, old.condition, old.market_value,
    old.location, old.margin_up, old.margin_down
  );

  if old.status in ('inactive', 'completed', 'deleted') and
     new.status in ('active', 'rejected', 'pending_moderation') then
    new.status := old.status;
  elsif new.status in ('active', 'rejected') and
     (new.status is distinct from old.status or content_changed) then
    new.status := 'pending_moderation';
  elsif content_changed and old.status in ('active', 'rejected', 'pending_moderation') then
    new.status := 'pending_moderation';
  end if;

  if new.status = 'pending_moderation' then
    new.moderation_reason := null;
    new.moderation_reason_code := null;
    new.moderation_model := null;
    new.moderated_at := null;
  end if;
  return new;
end;
$$;

drop trigger if exists enforce_item_moderation_status on public.items;
create trigger enforce_item_moderation_status
before insert or update on public.items
for each row execute function public.enforce_item_moderation_status();

create or replace function public.item_media_requires_moderation()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_item_id uuid := new.item_id;
begin
  if auth.role() = 'service_role' then
    return new;
  end if;

  update public.items
  set status = 'pending_moderation',
      moderation_reason = null,
      moderation_reason_code = null,
      moderation_model = null,
      moderated_at = null,
      updated_at = now()
  where id = target_item_id
    and status in ('active', 'rejected', 'pending_moderation');
  return new;
end;
$$;

drop trigger if exists item_images_require_moderation on public.item_images;
create trigger item_images_require_moderation
after insert or update on public.item_images
for each row execute function public.item_media_requires_moderation();

drop trigger if exists item_videos_require_moderation on public.item_videos;
create trigger item_videos_require_moderation
after insert or update on public.item_videos
for each row execute function public.item_media_requires_moderation();

revoke all on function public.enforce_item_moderation_status() from public;
revoke all on function public.item_media_requires_moderation() from public;
