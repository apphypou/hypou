const path = "/probe";
const target = "https://hypou-stage.test:8443/probe";
const marker = "hypou-edge-tls-local-probe-v1";
Deno.serve(async (request) => {
  const url = new URL(request.url);
  if (url.pathname !== path || url.search) return new Response(null, { status: 404 });
  if (request.method === "GET") {
    return new Response(marker, { headers: { "content-type": "text/plain" } });
  }
  if (request.method !== "POST") return new Response(null, { status: 405 });
  try {
    const result = await fetch(target, {
      method: "GET",
      redirect: "error",
      signal: AbortSignal.timeout(5000),
    });
    if (result.status !== 200 || await result.text() !== marker) {
      return new Response(null, { status: 502 });
    }
    return new Response(marker, { headers: { "content-type": "text/plain" } });
  } catch {
    return new Response(null, { status: 503 });
  }
});
