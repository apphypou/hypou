import { createClient } from "https://esm.sh/@supabase/supabase-js@2.97.0";
import { itemMediaHandler } from "./handler.ts";

const origin = Deno.env.get("SUPABASE_URL")!;
const client = createClient(origin, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
  auth: { persistSession: false, autoRefreshToken: false },
});
Deno.serve(itemMediaHandler(origin, {
  isPublic: async ({ bucket, path }) => {
    const { data, error } = await client.rpc("is_public_item_media", { p_bucket: bucket, p_path: path });
    if (error) throw error;
    return data === true;
  },
  sign: async ({ bucket, path }, seconds, transform) => {
    const { data, error } = await client.storage.from(bucket).createSignedUrl(path, seconds, transform ? { transform } : undefined);
    if (error || !data?.signedUrl) throw error || new Error("Unable to sign media");
    return data.signedUrl;
  },
}));
