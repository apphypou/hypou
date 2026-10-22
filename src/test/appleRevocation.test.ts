// @vitest-environment node
import { expect, it, vi } from "vitest";
import { revokeAppleAuthorization } from "../../supabase/functions/delete-account/apple";
const options = async () => {
  const keys = await crypto.subtle.generateKey({name:"ECDSA",namedCurve:"P-256"},true,["sign","verify"]);
  const pem = Buffer.from(await crypto.subtle.exportKey("pkcs8",keys.privateKey)).toString("base64");
  return {code:"fresh-code",subject:"apple-user",clientId:"app.hypou.mobile",teamId:"team",keyId:"key",privateKey:pem};
};
const token = (subject:string) => `header.${Buffer.from(JSON.stringify({sub:subject,iss:"https://appleid.apple.com",aud:"app.hypou.mobile",exp:Math.floor(Date.now()/1000)+300})).toString("base64url")}.signature`;
it("exchanges the fresh code and revokes the refresh token with a signed server credential",async()=>{
  const request = vi.fn().mockResolvedValueOnce(Response.json({id_token:token("apple-user"),refresh_token:"refresh"})).mockResolvedValueOnce(new Response("",{status:200}));
  await revokeAppleAuthorization(await options(),request);
  expect(request).toHaveBeenCalledTimes(2);
  expect(request.mock.calls[0][1].body.get("grant_type")).toBe("authorization_code");
  expect(request.mock.calls[1][0]).toBe("https://appleid.apple.com/auth/revoke");
  expect(request.mock.calls[1][1].body.get("token")).toBe("refresh");
});
it("rejects another Apple identity before revocation",async()=>{
  const request=vi.fn().mockResolvedValue(Response.json({id_token:token("someone-else"),refresh_token:"refresh"}));
  await expect(revokeAppleAuthorization(await options(),request)).rejects.toThrow(/não corresponde/);
  expect(request).toHaveBeenCalledTimes(1);
});
it("does not claim success if Apple revocation fails",async()=>{
  const request=vi.fn().mockResolvedValueOnce(Response.json({id_token:token("apple-user"),refresh_token:"refresh"})).mockResolvedValueOnce(new Response("",{status:503}));
  await expect(revokeAppleAuthorization(await options(),request)).rejects.toThrow(/revogar/);
});
