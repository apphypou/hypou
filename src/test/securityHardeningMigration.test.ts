import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const migration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20260905120000_security_hardening.sql"),
  "utf8",
);
const staffMfaRemovalMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20260906120000_remove_staff_mfa_requirement.sql"),
  "utf8",
);
const publicStatusHelpersMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022090000_restrict_public_status_helpers.sql"),
  "utf8",
);
const waitlistPositionMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022100000_restrict_legacy_waitlist_position.sql"),
  "utf8",
);
const publicRatingItemsMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022110000_filter_hidden_items_from_public_ratings.sql"),
  "utf8",
);
const legacyNearbyItemsMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022120000_restrict_legacy_nearby_items_rpc.sql"),
  "utf8",
);
const itemMediaVisibilityMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022130000_scope_item_media_metadata_select.sql"),
  "utf8",
);
const videoLikeSerializationMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022140000_serialize_video_like_toggles.sql"),
  "utf8",
);
const privateVideoLikesMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022150000_private_video_likes.sql"),
  "utf8",
);
const wishlistWildcardMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022160000_escape_wishlist_like_wildcards.sql"),
  "utf8",
);
const videoViewCounterMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022170000_restrict_video_view_counter.sql"),
  "utf8",
);
const authenticatedRpcSurfaceMigration = readFileSync(
  resolve(process.cwd(), "supabase/migrations/20261022180000_restrict_authenticated_rpc_surface.sql"),
  "utf8",
);

describe("security hardening migration", () => {
  it("makes public profiles read-only through an invoker view", () => {
    expect(migration).toContain("WITH (security_invoker = true, security_barrier = true)");
    expect(migration).toContain("REVOKE ALL ON TABLE public.public_profiles FROM PUBLIC, anon, authenticated");
    expect(migration).toContain("GRANT SELECT ON TABLE public.public_profiles TO anon, authenticated");
  });

  it("removes direct writes from server-owned workflows", () => {
    expect(migration).toContain("REVOKE INSERT, DELETE ON TABLE public.matches FROM anon, authenticated");
    expect(migration).toContain("REVOKE INSERT ON TABLE public.call_sessions FROM anon, authenticated");
    expect(migration).toContain("CREATE OR REPLACE FUNCTION public.enforce_messages_insert_guard()");
    expect(migration).toContain("NEW.message_type NOT IN ('text', 'image', 'video', 'audio')");
    expect(migration).toContain("REVOKE ALL ON FUNCTION public.notify_push(uuid, text, text, jsonb) FROM PUBLIC, anon, authenticated");
    expect(migration).toContain("REVOKE INSERT, UPDATE, DELETE ON TABLE public.user_roles FROM anon, authenticated");
  });

  it("uses participant-scoped private media and an atomic server-only quota", () => {
    expect(migration).toContain("'chat-media-private', 'chat-media-private', false");
    expect(migration).toContain("Participants can read private chat media");
    expect(migration).toContain("pg_advisory_xact_lock(hashtextextended(p_user_id::text, 0))");
    expect(migration).toContain("GRANT EXECUTE ON FUNCTION public.consume_ai_validation_quota(uuid, integer, integer) TO service_role");
  });

  it("records the original AAL2 hardening in immutable migration history", () => {
    expect(migration).toContain("NULLIF(current_setting('request.jwt.claims', true), '')::jsonb ->> 'aal'");
  });

  it("removes the AAL2 requirement while retaining role lookup", () => {
    expect(staffMfaRemovalMigration).toContain("CREATE OR REPLACE FUNCTION public.has_role");
    expect(staffMfaRemovalMigration).toContain("FROM public.user_roles");
    expect(staffMfaRemovalMigration).not.toContain("aal");
  });

  it("keeps account status helpers private to authenticated callers", () => {
    expect(publicStatusHelpersMigration).toContain("REVOKE ALL ON FUNCTION public.has_role(uuid, public.app_role) FROM PUBLIC, anon");
    expect(publicStatusHelpersMigration).toContain("REVOKE ALL ON FUNCTION public.is_staff(uuid) FROM PUBLIC, anon");
    expect(publicStatusHelpersMigration).toContain("REVOKE ALL ON FUNCTION public.is_user_suspended(uuid) FROM PUBLIC, anon");
    expect(publicStatusHelpersMigration).toContain("TO authenticated, service_role");
  });

  it("revokes the unused waitlist count RPC from client roles", () => {
    expect(waitlistPositionMigration).toContain("REVOKE ALL ON FUNCTION public.get_waitlist_position() FROM PUBLIC, anon, authenticated");
  });

  it("keeps hidden rating items private while preserving owner access", () => {
    expect(publicRatingItemsMigration).toContain("rater_item.status = 'active' OR rater_item.user_id = auth.uid()");
    expect(publicRatingItemsMigration).toContain("rated_item.status = 'active' OR rated_item.user_id = auth.uid()");
    expect(publicRatingItemsMigration).toContain("GRANT EXECUTE ON FUNCTION public.get_user_ratings_with_items(uuid) TO anon, authenticated");
  });

  it("disables the unused location-oracle RPC for client roles", () => {
    expect(legacyNearbyItemsMigration).toContain("FROM PUBLIC, anon, authenticated");
    expect(legacyNearbyItemsMigration).toContain("TO service_role");
  });

  it("limits media metadata to items visible through item RLS", () => {
    expect(itemMediaVisibilityMigration).toContain("i.id = item_images.item_id");
    expect(itemMediaVisibilityMigration).toContain("i.id = item_videos.item_id");
    expect(itemMediaVisibilityMigration).toContain('DROP POLICY IF EXISTS "Anyone can view item images"');
    expect(itemMediaVisibilityMigration).toContain('DROP POLICY IF EXISTS "Anyone can view item videos"');
  });

  it("serializes like toggles and limits the RPC to signed-in users", () => {
    expect(videoLikeSerializationMigration).toContain("FOR UPDATE");
    expect(videoLikeSerializationMigration).toContain("IF _user_id IS NULL THEN RAISE EXCEPTION 'Unauthorized'");
    expect(videoLikeSerializationMigration).toContain("FROM PUBLIC, anon");
    expect(videoLikeSerializationMigration).toContain("TO authenticated");
  });

  it("keeps video likes private and delegates writes to the toggle RPC", () => {
    expect(privateVideoLikesMigration).toContain('CREATE POLICY "Users can view own likes"');
    expect(privateVideoLikesMigration).toContain("auth.uid() = user_id");
    expect(privateVideoLikesMigration).toContain("REVOKE ALL ON public.video_likes FROM PUBLIC, anon");
    expect(privateVideoLikesMigration).toContain("REVOKE INSERT, UPDATE, DELETE ON public.video_likes FROM authenticated");
  });

  it("treats wildcard characters in wishes as literal text", () => {
    expect(wishlistWildcardMigration).toContain("chr(92), '＼'");
    expect(wishlistWildcardMigration).toContain("'%', '％'");
    expect(wishlistWildcardMigration).toContain("'_', '＿'");
  });

  it("requires a session to increment views of active videos", () => {
    expect(videoViewCounterMigration).toContain("IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Unauthorized'");
    expect(videoViewCounterMigration).toContain("i.id = v.item_id AND i.status = 'active'");
    expect(videoViewCounterMigration).toContain("FROM PUBLIC, anon");
    expect(videoViewCounterMigration).toContain("TO authenticated");
  });

  it("limits app mutations and RLS helpers to authenticated or server roles", () => {
    expect(authenticatedRpcSurfaceMigration).toContain("public.admin_set_user_suspension(uuid, text, boolean)");
    expect(authenticatedRpcSurfaceMigration).toContain("public.soft_delete_item(uuid)");
    expect(authenticatedRpcSurfaceMigration).toContain("FROM PUBLIC, anon");
    expect(authenticatedRpcSurfaceMigration).toContain("TO authenticated, service_role");
  });
});
