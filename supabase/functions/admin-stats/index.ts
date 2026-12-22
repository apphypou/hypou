import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
  const authorization = request.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) {
    return Response.json({ error: "Unauthorized" }, { status: 401, headers: corsHeaders });
  }
  const client = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: authorization } },
  });
  const { data: { user }, error: authError } = await client.auth.getUser();
  if (authError || !user) return Response.json({ error: "Unauthorized" }, { status: 401, headers: corsHeaders });

  const body = request.method === "POST" ? await request.json().catch(() => null) : {};
  if (!body || Array.isArray(body) || typeof body !== "object") {
    return Response.json({ error: "Invalid period" }, { status: 400, headers: corsHeaders });
  }
  const { data, error } = await client.rpc("admin_metrics_snapshot", {
    p_days: body.periodDays === undefined ? 30 : Number(body.periodDays),
    p_start: body.startDate ?? null,
    p_end: body.endDate ?? null,
  });
  if (error) {
    const status = error.code === "42501" ? 403 : error.code === "22023" || error.code === "22007" || error.code === "22008" ? 400 : 500;
    return Response.json({ error: status === 500 ? "Métricas indisponíveis" : error.message }, { status, headers: corsHeaders });
  }
  return Response.json(data, { headers: corsHeaders });
});
