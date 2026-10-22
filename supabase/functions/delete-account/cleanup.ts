import type { SupabaseClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

async function listStoragePaths(client: SupabaseClient, bucket: string, root: string) {
  const pending = [root];
  const paths: string[] = [];
  while (pending.length > 0) {
    const folder = pending.pop()!;
    for (let offset = 0; ; offset += 100) {
      const { data, error } = await client.storage.from(bucket).list(folder, { limit: 100, offset });
      if (error) throw error;
      for (const entry of data || []) {
        const path = `${folder}/${entry.name}`;
        if (entry.id) paths.push(path);
        else pending.push(path);
      }
      if (!data || data.length < 100) break;
    }
  }
  return paths;
}

async function removeStoragePaths(client: SupabaseClient, bucket: string, paths: string[]) {
  for (let offset = 0; offset < paths.length; offset += 100) {
    const { error } = await client.storage.from(bucket).remove([...new Set(paths.slice(offset, offset + 100))]);
    if (error) throw error;
  }
}

export async function deleteUserData(adminClient: SupabaseClient, userId: string) {
    // Remove every object before deleting the auth identity. Failures abort the
    // request so cleanup can be retried instead of reporting a false success.
    const buckets = ["chat-media", "avatars", "item-images", "item-videos"];
    for (const bucket of buckets) {
      const paths = await listStoragePaths(adminClient, bucket, userId);
      await removeStoragePaths(adminClient, bucket, paths);
    }

    const privatePaths: string[] = [];
    for (let offset = 0; ; offset += 1000) {
      const { data, error } = await adminClient
        .from("messages")
        .select("media_url")
        .eq("sender_id", userId)
        .like("media_url", "chat-media-private:%")
        .range(offset, offset + 999);
      if (error) throw error;
      privatePaths.push(...(data || []).map((row) => row.media_url?.replace("chat-media-private:", "")).filter(Boolean) as string[]);
      if (!data || data.length < 1000) break;
    }
    for (let offset = 0; ; offset += 500) {
      const { data: matches, error } = await adminClient.from("matches")
        .select("conversations(id)").or(`user_a_id.eq.${userId},user_b_id.eq.${userId}`).range(offset, offset + 499);
      if (error) throw error;
      for (const match of matches || []) {
        for (const conversation of Array.isArray(match.conversations) ? match.conversations : [match.conversations]) {
          if (!conversation?.id) continue;
          // Deleting the match cascades the whole conversation, including the other participant's messages.
          privatePaths.push(...await listStoragePaths(adminClient, "chat-media-private", conversation.id));
        }
      }
      if (!matches || matches.length < 500) break;
    }
    await removeStoragePaths(adminClient, "chat-media-private", privatePaths);

    const deletions = [
      // Signup events have no anonymous identity, so SET NULL cannot satisfy their check constraint.
      adminClient.from("product_events").delete().eq("user_id", userId),
      adminClient.from("ratings").delete().or(`rater_id.eq.${userId},rated_id.eq.${userId}`),
      adminClient.from("reports").delete().or(`reporter_id.eq.${userId},reported_user_id.eq.${userId}`),
      adminClient.from("notifications").delete().eq("user_id", userId),
      adminClient.from("blocked_users").delete().or(`blocker_id.eq.${userId},blocked_id.eq.${userId}`),
      adminClient.from("video_likes").delete().eq("user_id", userId),
      adminClient.from("device_tokens").delete().eq("user_id", userId),
      adminClient.from("call_sessions").delete().or(`caller_id.eq.${userId},callee_id.eq.${userId}`),
      adminClient.from("messages").delete().eq("sender_id", userId),
      adminClient.from("match_items").delete().eq("user_id", userId),
      adminClient.from("matches").delete().or(`user_a_id.eq.${userId},user_b_id.eq.${userId}`),
      adminClient.from("favorites").delete().eq("user_id", userId),
      adminClient.from("swipes").delete().eq("swiper_id", userId),
      adminClient.from("user_categories").delete().eq("user_id", userId),
      adminClient.from("user_roles").delete().eq("user_id", userId),
      adminClient.from("item_videos").delete().eq("user_id", userId),
      adminClient.from("items").delete().eq("user_id", userId),
      adminClient.from("ai_validation_throttle").delete().eq("user_id", userId),
      adminClient.from("profiles").delete().eq("user_id", userId),
      // Media deletion triggers can enqueue cleanup while rows are removed.
      adminClient.from("background_jobs").delete().eq("payload->>user_id",userId).neq("kind","account_deletion"),
    ];
    for (const deletion of deletions) {
      const { error } = await deletion;
      if (error) {
        throw error;
      }
    }

    const { error: deleteError } = await adminClient.auth.admin.deleteUser(userId);
    if (deleteError && deleteError.status !== 404) throw deleteError;
}
