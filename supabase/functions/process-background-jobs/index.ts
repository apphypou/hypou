import { cleanupReplacedMedia } from "./mediaCleanup.ts";
import { deleteUserData } from "../delete-account/cleanup.ts";
import { handlePush } from "../send-push/index.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import { handleModeration } from "../moderate-item/index.ts";
Deno.serve(async req => {
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const workerSecret = Deno.env.get("BACKGROUND_WORKER_SECRET");
  if (!key || !workerSecret || req.method !== "POST" || req.headers.get("Authorization") !== `Bearer ${workerSecret}`) {
    return new Response("Unauthorized", {status:401});
  }
  const admin = createClient(Deno.env.get("SUPABASE_URL")!, key, {auth:{persistSession:false,autoRefreshToken:false}});
  const {data:jobs,error} = await admin.rpc("claim_background_jobs",{p_limit:3});
  if (error) return new Response("Queue unavailable",{status:503});
  const results = await Promise.all((jobs || []).map(async (job: {id:string;kind:string;lock_token:string;payload:{item_id:string;user_id?:string;item_version:string;after?:string;media_path?:string;bucket?:string;conversation_id?:string}}) => {
    let success = false;
    let errorCode = "worker_failure";
    try {
      if (job.kind === "account_deletion") {
        if (!job.payload.user_id) throw new Error("missing_user");
        await deleteUserData(admin, job.payload.user_id);
        success = true;
      } else if (job.kind === "media_cleanup") {
        await cleanupReplacedMedia(admin, job.payload.bucket, job.payload.media_path);
        success = true;
      } else if (job.kind === "chat_media_cleanup") {
        const {media_path,user_id,conversation_id} = job.payload;
        const pathPattern = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\/[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\/[a-z0-9_-]+\.[a-z0-9]+$/i;
        if (!media_path || !user_id || !conversation_id || !pathPattern.test(media_path)
          || !media_path.startsWith(`${conversation_id}/${user_id}/`)) throw new Error("invalid_chat_media_path");
        const {data: reserved, error: reservationError} = await admin.rpc("reserve_chat_media_cleanup", {p_path:media_path});
        if (reservationError) throw reservationError;
        if (reserved) {
          const {error: removalError} = await admin.storage.from("chat-media-private").remove([media_path]);
          if (removalError) throw removalError;
        }
        success = true;
      } else if (job.kind === "push") {
        const response = await handlePush(new Request(`${Deno.env.get("SUPABASE_URL")}/functions/v1/send-push`, {
          method:"POST",headers:{Authorization:`Bearer ${workerSecret}`,"Content-Type":"application/json"},
          body:JSON.stringify({...job.payload,delivery_id:job.id}),
        }));
        success = response.ok;
        errorCode = `push_http_${response.status}`;
      } else if (job.kind === "wishlist") {
        const {error: wishError} = await admin.rpc("process_wishlist_batch", {
          p_item_id:job.payload.item_id,p_version:job.payload.item_version,p_after:job.payload.after || null,
        });
        if (wishError) throw new Error("wishlist_failure");
        success = true;
      } else {
      if (job.kind !== "moderation") throw new Error("unsupported_kind");
      const response = await handleModeration(new Request(`${Deno.env.get("SUPABASE_URL")}/functions/v1/moderate-item`, {
        method:"POST",headers:{Authorization:`Bearer ${key}`,"Content-Type":"application/json"},body:JSON.stringify(job.payload),
      }));
      // A deleted/changed listing is obsolete; retry only transient provider failures.
      success = response.ok || [403,404,409].includes(response.status);
      errorCode = `moderation_http_${response.status}`;
      }
    } catch { /* Keep provider payloads, codes and personal data out of logs. */ }
    const {data:ack,error:ackError} = await admin.rpc("finish_background_job",{
      p_id:job.id,p_token:job.lock_token,p_success:success,p_error:errorCode,
    });
    return {id:job.id,completed:success && ack && !ackError};
  }));
  return Response.json({processed:results.length,results});
});
