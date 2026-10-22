import { revokeAppleAuthorization } from "./apple.ts";
import { requestAccountDeletion } from "./requestDeletion.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2.97.0";
import { z } from "https://deno.land/x/zod@v3.22.4/mod.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") return new Response("Method not allowed", { status: 405, headers: corsHeaders });
  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader?.startsWith("Bearer ")) {
      return new Response(JSON.stringify({ error: "Missing authorization" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
    const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

    const anonClient = createClient(supabaseUrl, supabaseAnonKey, {
      global: { headers: { Authorization: authHeader } },
    });

    const { data: { user }, error: authError } = await anonClient.auth.getUser();
    if (authError || !user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const uuidSchema = z.string().uuid();
    const parseResult = uuidSchema.safeParse(user.id);
    if (!parseResult.success) {
      return new Response(JSON.stringify({ error: "Invalid user ID" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const userId = parseResult.data;

    const adminClient = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    });

    const appleIdentity = user.identities?.find(identity => identity.provider === "apple");
    const body = await req.json().catch(() => ({}));
    const result = await requestAccountDeletion({
      id: userId, appleSubject: appleIdentity?.identity_data?.sub || appleIdentity?.id,
    }, body?.apple_authorization_code, {
      revoke: (code, subject) => revokeAppleAuthorization({
        code, subject,
        clientId: Deno.env.get("APPLE_CLIENT_ID") || "app.hypou.mobile",
        teamId: Deno.env.get("APPLE_TEAM_ID") || "",
        keyId: Deno.env.get("APPLE_KEY_ID") || "",
        privateKey: Deno.env.get("APPLE_PRIVATE_KEY") || "",
      }),
      enqueue: async (id) => {
        const { error } = await adminClient.rpc("enqueue_account_deletion", { p_user_id: id });
        if (error) throw error;
      },
    });
    // The durable job remains retryable even when the identity provider is slow.
    return new Response(JSON.stringify(result), {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: (err as Error).message }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
