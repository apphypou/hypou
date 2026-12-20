import { describe, it, expect, vi } from "vitest";
import {
  validateImageFile,
  validateVideoFile,
  validateAudioFile,
  validateChatMedia,
  isHeicFile,
  normalizeVideoFile,
  verifyVideoDecoding,
} from "@/lib/fileValidation";

const makeFile = (name: string, type: string, sizeBytes: number) => {
  const blob = new Blob([new Uint8Array(sizeBytes)], { type });
  return new File([blob], name, { type });
};

describe("fileValidation", () => {
  it("01 aceita JPEG válido", () => {
    expect(validateImageFile(makeFile("a.jpg", "image/jpeg", 1024))).toBeNull();
  });
  it("02 aceita PNG", () => {
    expect(validateImageFile(makeFile("a.png", "image/png", 1024))).toBeNull();
  });
  it("03 aceita WebP", () => {
    expect(validateImageFile(makeFile("a.webp", "image/webp", 1024))).toBeNull();
  });
  it("04 rejeita GIF", () => {
    expect(validateImageFile(makeFile("a.gif", "image/gif", 1024))).toMatch(/não permitido/);
  });
  it("05 rejeita imagem >10MB", () => {
    expect(validateImageFile(makeFile("a.jpg", "image/jpeg", 11 * 1024 * 1024))).toMatch(/10MB/);
  });
  it("06 aceita MP4 50MB exato", () => {
    expect(validateVideoFile(makeFile("v.mp4", "video/mp4", 50 * 1024 * 1024))).toBeNull();
  });
  it("07 rejeita vídeo >50MB", () => {
    expect(validateVideoFile(makeFile("v.mp4", "video/mp4", 51 * 1024 * 1024))).toMatch(/50MB/);
  });
  it("08 aceita MOV nativo do iPhone", () => {
    expect(validateVideoFile(makeFile("v.mov", "video/quicktime", 1024))).toBeNull();
  });
  it("08.1 aceita MOV quando o iOS omite o MIME", () => {
    expect(validateVideoFile(makeFile("v.mov", "", 1024))).toBeNull();
  });
  it("09 aceita áudio webm", () => {
    expect(validateAudioFile(makeFile("a.webm", "audio/webm", 1024))).toBeNull();
  });
  it("10 rejeita áudio >10MB", () => {
    expect(validateAudioFile(makeFile("a.webm", "audio/webm", 11 * 1024 * 1024))).toMatch(/10MB/);
  });
  it("11 validateChatMedia roteia para imagem", () => {
    expect(validateChatMedia(makeFile("x.png", "image/png", 100), "image")).toBeNull();
  });
  it("12 validateChatMedia roteia para vídeo", () => {
    expect(validateChatMedia(makeFile("x.mp4", "video/mp4", 100), "video")).toBeNull();
  });
  it("13 validateChatMedia roteia para áudio", () => {
    expect(validateChatMedia(makeFile("x.webm", "audio/webm", 100), "audio")).toBeNull();
  });
  it("13.1 aceita áudio MP4/M4A do iPhone mesmo com codecs no MIME", () => {
    expect(validateAudioFile(makeFile("a.m4a", "audio/mp4;codecs=mp4a.40.2", 1024))).toBeNull();
  });
  it("13.2 aceita áudio do iPhone quando Safari omite o MIME", () => {
    expect(validateAudioFile(makeFile("a.m4a", "", 1024))).toBeNull();
  });
  it("14 detecta HEIC pelo MIME", () => {
    expect(isHeicFile(makeFile("foto.heic", "image/heic", 100))).toBe(true);
  });
  it("15 detecta HEIC pela extensão (iOS Safari sem MIME)", () => {
    expect(isHeicFile(makeFile("foto.HEIC", "", 100))).toBe(true);
  });
  it("16 aceita HEIC dentro do limite (15MB)", () => {
    expect(validateImageFile(makeFile("foto.heic", "image/heic", 1024))).toBeNull();
  });
  it("17 rejeita HEIC acima de 15MB", () => {
    expect(validateImageFile(makeFile("foto.heic", "image/heic", 16 * 1024 * 1024))).toMatch(/15MB/);
  });

  it.each([
    ["anexo.WEBM", "application/octet-stream", "anexo.webm", "video/webm"],
    ["camera", "video/quicktime", "camera.mov", "video/quicktime"],
    ["anexo.M4V", "video/x-m4v", "anexo.m4v", "video/x-m4v"],
    ["camera.mov", "", "camera.mov", "video/quicktime"],
    ["camera.mp4", "video/webm", "camera.webm", "video/webm"],
  ])("normaliza %s com tipo %s", (name, type, expectedName, expectedType) => {
    const source = makeFile(name, type, 32);
    const normalized = normalizeVideoFile(source);
    expect(normalized).toMatchObject({ name: expectedName, type: expectedType, size: source.size, lastModified: source.lastModified });
  });

  it("preserva um vídeo com nome e MIME já canônicos", () => {
    const source = makeFile("clip.mp4", "video/mp4", 32);
    expect(normalizeVideoFile(source)).toBe(source);
  });

  it.each(["loadeddata", "error", "timeout"] as const)("termina a validação de vídeo em %s", async (event) => {
    vi.useFakeTimers();
    const player = document.createElement("video");
    const create = vi.spyOn(document, "createElement").mockReturnValueOnce(player);
    const url = vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:video");
    const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => {});
    try {
      Object.defineProperties(player, { videoWidth: { value: 320 }, videoHeight: { value: 240 } });
      const result = verifyVideoDecoding(makeFile("clip.mp4", "video/mp4", 64));
      const verified = event === "loadeddata"
        ? expect(result).resolves.toBeUndefined()
        : expect(result).rejects.toThrow("Não foi possível abrir este vídeo");
      if (event === "timeout") await vi.advanceTimersByTimeAsync(8000);
      else player.dispatchEvent(new Event(event));
      await verified;
      expect(player.hasAttribute("src")).toBe(false);
      expect(revoke).toHaveBeenCalledWith("blob:video");
    } finally {
      create.mockRestore();
      url.mockRestore();
      revoke.mockRestore();
      vi.useRealTimers();
    }
  });
});
