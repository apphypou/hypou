// Authorization codes are exchanged only here, never persisted or logged.
const encode = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes)).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
const encodeJson = (value: unknown) => encode(new TextEncoder().encode(JSON.stringify(value)));

export async function revokeAppleAuthorization(options: {
  code: string; subject: string; clientId: string; teamId: string; keyId: string; privateKey: string;
}, request: typeof fetch = fetch) {
  const { code, subject, clientId, teamId, keyId, privateKey } = options;
  if (!code || !subject || !clientId || !teamId || !keyId || !privateKey) throw new Error("Revogação Apple não configurada");
  const pem = privateKey.replace(/\\n/g, "\n").replace(/-----[^-]+-----/g, "").replace(/\s/g, "");
  const key = await crypto.subtle.importKey("pkcs8", Uint8Array.from(atob(pem), c => c.charCodeAt(0)),
    { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
  const now = Math.floor(Date.now() / 1000);
  const signingInput = `${encodeJson({alg:"ES256",kid:keyId})}.${encodeJson({iss:teamId,iat:now,exp:now+300,aud:"https://appleid.apple.com",sub:clientId})}`;
  const signature = await crypto.subtle.sign({name:"ECDSA",hash:"SHA-256"},key,new TextEncoder().encode(signingInput));
  const clientSecret = `${signingInput}.${encode(new Uint8Array(signature))}`;
  const exchange = await request("https://appleid.apple.com/auth/token", {
    method: "POST", headers: {"Content-Type":"application/x-www-form-urlencoded"}, signal: AbortSignal.timeout(15_000),
    body: new URLSearchParams({client_id:clientId,client_secret:clientSecret,code,grant_type:"authorization_code"}),
  });
  if (!exchange.ok) throw new Error("Entre novamente com a Apple para confirmar a exclusão");
  const tokens = await exchange.json();
  // This ID token is obtained directly from Apple's authenticated TLS endpoint,
  // not from the request body. Bind its identity to the authenticated account.
  const encoded = tokens.id_token?.split(".")[1]?.replace(/-/g,"+").replace(/_/g,"/");
  if (!encoded) throw new Error("Resposta Apple inválida");
  const claims = JSON.parse(atob(encoded.padEnd(Math.ceil(encoded.length/4)*4,"=")));
  if (claims.sub !== subject || claims.iss !== "https://appleid.apple.com" || claims.aud !== clientId || typeof claims.exp !== "number" || claims.exp <= now) {
    throw new Error("A conta Apple não corresponde à conta que será excluída");
  }
  if (!tokens.refresh_token) throw new Error("A Apple não retornou autorização para revogação");
  const revoked = await request("https://appleid.apple.com/auth/revoke", {
    method: "POST", headers: {"Content-Type":"application/x-www-form-urlencoded"}, signal: AbortSignal.timeout(15_000),
    body: new URLSearchParams({client_id:clientId,client_secret:clientSecret,token:tokens.refresh_token,token_type_hint:"refresh_token"}),
  });
  if (!revoked.ok) throw new Error("Não foi possível revogar a autorização Apple. Tente novamente");
}
