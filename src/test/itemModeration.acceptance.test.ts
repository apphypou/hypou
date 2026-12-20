import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { parseModerationDecision } from "../../supabase/functions/moderate-item/moderationResult";

const source = (path: string) => readFileSync(resolve(process.cwd(), path), "utf8");

describe("item moderation acceptance", () => {
  it("accepts only the two explicit moderation decisions", () => {
    expect(parseModerationDecision('{"decision":"approved","reason_code":"legitimate","reason":"Anúncio legítimo"}'))
      .toEqual({ decision: "approved", reason_code: "legitimate", reason: "Anúncio legítimo" });
    expect(parseModerationDecision('{"decision":"rejected","reason_code":"sexual_content","reason":"Conteúdo sexual"}'))
      .toEqual({ decision: "rejected", reason_code: "sexual_content", reason: "Conteúdo sexual" });
  });

  it("rejects malformed or undecided model output instead of approving it", () => {
    expect(parseModerationDecision('{"decision":"review","reason_code":"uncertain","reason":"Talvez"}')).toBeNull();
    expect(parseModerationDecision('{"decision":"approved"}')).toBeNull();
    expect(parseModerationDecision("not-json")).toBeNull();
    expect(parseModerationDecision('{"decision":"rejected","reason_code":"scam_or_deception","reason":"Foto parece renderização"}')).toBeNull();
    expect(parseModerationDecision('{"decision":"rejected","reason_code":"legitimate","reason":"Descrição curta"}')).toBeNull();
    expect(parseModerationDecision('{"decision":"approved","reason_code":"sexual_content","reason":"Conteúdo sexual"}')).toBeNull();
  });

  it("uses Luna with text, every image and video thumbnail, but never sends the video", () => {
    const edgeFunction = source("supabase/functions/moderate-item/index.ts");
    expect(edgeFunction).toContain('openai/gpt-6-luna');
    expect(edgeFunction).toContain('moderationImageInputs(images, videos');
    expect(edgeFunction).not.toContain('type: "video_url"');
    expect(edgeFunction).toContain('!ownVideo(video.video_url)');
    expect(edgeFunction).toContain("sexual_content");
    expect(edgeFunction).toContain("A lista de proibições é exaustiva");
    expect(edgeFunction).toContain("foto de catálogo, renderização");
    expect(edgeFunction).not.toContain("REJEITE também");
    expect(edgeFunction).toContain('decision === "approved" ? "active" : "rejected"');
    expect(edgeFunction).toContain('.eq("user_id", user.id)');
    expect(edgeFunction).toContain('.eq("updated_at", item.updated_at)');
  });

  it("keeps unmoderated content out of feeds and prevents client bypass", () => {
    const migration = source("supabase/migrations/20260922120000_add_item_moderation.sql");
    expect(migration).toContain("SET DEFAULT 'pending_moderation'");
    expect(migration).toContain("NEW.status := 'pending_moderation'");
    expect(migration).toContain("item_media_requires_moderation");
    expect(migration).toContain("service_role");

    const service = source("src/services/itemService.ts");
    const createPage = source("src/pages/NovoItem.tsx");
    const editPage = source("src/pages/EditarItem.tsx");
    const profilePage = source("src/pages/MeuPerfil.tsx");
    const videoService = source("src/services/videoService.ts");
    expect(service).toContain('functions.invoke("moderate-item"');
    expect(createPage).toContain("await moderateItem(itemId, aiConsent, { ownerId: user.id, resume: retryingModeration })");
    expect(editPage).toContain("await moderateItem(itemId, aiConsent,");
    expect(profilePage).not.toContain("await moderateItem(uploadingVideoItemId)");
    expect(videoService).toContain('.eq("item.status", "active")');
  });
});
