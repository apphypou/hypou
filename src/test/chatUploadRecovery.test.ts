import { beforeEach, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import { sendMessage, uploadChatMedia } from "@/services/messageService";
vi.mock("@/integrations/supabase/client",async()=>({supabase:(await import("./helpers/mockSupabase")).mockSupabaseClient}));
vi.mock("@/services/productAnalyticsService",()=>({trackProductEventSafely:vi.fn()}));
vi.mock("heic2any", () => ({ default: vi.fn().mockRejectedValue(new Error("Invalid HEIC")) }));
const remove=vi.fn();const url='chat-media-private:chat/sender/photo.jpg';
beforeEach(()=>{vi.clearAllMocks();remove.mockResolvedValue({error:null});mockSupabaseClient.rpc.mockReturnValue(makeQueryBuilder(null,new Error('lost response')));mockSupabaseClient.storage.from.mockReturnValue({remove,createSignedUrl:async()=>({data:{signedUrl:'blob:signed'},error:null})} as any);});
it('removes an unpublished upload after an explicit database rejection and successful readback',async()=>{
 const rejected = makeQueryBuilder();
 rejected.then = (resolve: (value: unknown) => unknown) => Promise.resolve({
   data: null, error: Object.assign(new Error("conversation_closed"), { code: "P0001" }), status: 400,
 }).then(resolve);
 mockSupabaseClient.rpc.mockReturnValue(rejected);
 mockSupabaseClient.from.mockReturnValue(makeQueryBuilder(null));
 await expect(sendMessage('chat','sender','','image',url)).rejects.toThrow('conversation_closed');
 expect(remove).toHaveBeenCalledWith(['chat/sender/photo.jpg']);
});
it('recovers a committed media message after its response was lost',async()=>{
 mockSupabaseClient.from.mockReturnValue(makeQueryBuilder({id:'committed',message_type:'image',media_url:url}));
 await expect(sendMessage('chat','sender','','image',url)).resolves.toMatchObject({id:'committed',media_url:'blob:signed'});
 expect(remove).not.toHaveBeenCalled();
});
it('preserves bytes when the independent readback is unavailable',async()=>{
 mockSupabaseClient.from.mockReturnValue(makeQueryBuilder(null,new Error('read offline')));
 const log=vi.spyOn(console,'error').mockImplementation(()=>{});
 try {await expect(sendMessage('chat','sender','','image',url)).rejects.toThrow('lost response');expect(remove).not.toHaveBeenCalled();} finally {log.mockRestore();}
});

it("recovers a committed text message by its sender, conversation and request ID", async () => {
  const failed = makeQueryBuilder(null, new Error("gateway unavailable"));
  failed.then = (resolve: (value: unknown) => unknown) => Promise.resolve({ data: null, error: new Error("gateway unavailable"), status: 503 }).then(resolve);
  mockSupabaseClient.rpc.mockReturnValue(failed);
  const receipt = makeQueryBuilder({ id: "saved", content: "Olá", message_type: "text", media_url: null });
  mockSupabaseClient.from.mockReturnValue(receipt);

  await expect(sendMessage("chat", "sender", "\u200BOlá\u200B", "text", null, "request")).resolves.toMatchObject({ id: "saved" });
  expect(receipt.eq.mock.calls).toEqual([["conversation_id", "chat"], ["sender_id", "sender"], ["request_id", "request"]]);
});

it("keeps a closed-conversation error when the matching request has no receipt", async () => {
  mockSupabaseClient.rpc.mockReturnValue(makeQueryBuilder(null, new Error("conversation_closed")));
  const receipt = makeQueryBuilder(null);
  mockSupabaseClient.from.mockReturnValue(receipt);

  await expect(sendMessage("chat", "sender", "Olá", "text", null, "request")).rejects.toThrow("conversation_closed");
  expect(receipt.maybeSingle).toHaveBeenCalledOnce();
});

it("does not accept a receipt for a different text on the same request ID", async () => {
  mockSupabaseClient.rpc.mockReturnValue(makeQueryBuilder(null, new Error("conversation_closed")));
  mockSupabaseClient.from.mockReturnValue(makeQueryBuilder({ id: "saved", content: "Outro texto", message_type: "text" }));

  await expect(sendMessage("chat", "sender", "Olá", "text", null, "request")).rejects.toThrow("conversation_closed");
});

it("keeps an attachment when the send times out before its message is visible", async () => {
  const failed = makeQueryBuilder(null, new Error("lost response"));
  failed.then = (resolve: (value: unknown) => unknown) => Promise.resolve({
    data: null, error: new Error("lost response"), status: 0,
  }).then(resolve);
  mockSupabaseClient.rpc.mockReturnValue(failed);
  mockSupabaseClient.from.mockReturnValue(makeQueryBuilder(null));

  await expect(sendMessage("chat", "sender", "", "image", url)).rejects.toThrow("lost response");
  expect(remove).not.toHaveBeenCalled();
});

it("acknowledges a media message that becomes visible after the first readback", async () => {
  const failed = makeQueryBuilder();
  failed.then = (resolve: (value: unknown) => unknown) => Promise.resolve({
    data: null, error: new Error("gateway unavailable"), status: 503,
  }).then(resolve);
  mockSupabaseClient.rpc.mockReturnValue(failed);
  mockSupabaseClient.from.mockReturnValueOnce(makeQueryBuilder(null)).mockReturnValueOnce(
    makeQueryBuilder({ id: "late", message_type: "image", media_url: url }),
  );

  await expect(sendMessage("chat", "sender", "", "image", url)).resolves.toMatchObject({ id: "late" });
  expect(mockSupabaseClient.rpc).toHaveBeenCalledOnce();
  expect(remove).not.toHaveBeenCalled();
});

it("confirms a text message that commits after the first receipt lookup", async () => {
  const failed = makeQueryBuilder();
  failed.then = (resolve: (value: unknown) => unknown) => Promise.resolve({
    data: null, error: new Error("gateway unavailable"), status: 503,
  }).then(resolve);
  mockSupabaseClient.rpc.mockReturnValue(failed);
  mockSupabaseClient.from.mockReturnValueOnce(makeQueryBuilder(null)).mockReturnValueOnce(
    makeQueryBuilder({ id: "late-text", content: "Olá", message_type: "text", media_url: null }),
  );

  await expect(sendMessage("chat", "sender", "Olá", "text", null, "request")).resolves.toMatchObject({ id: "late-text" });
  expect(mockSupabaseClient.rpc).toHaveBeenCalledOnce();
});

it("continues receipt recovery after a temporary read failure", async () => {
  const failed = makeQueryBuilder();
  failed.then = (resolve: (value: unknown) => unknown) => Promise.resolve({
    data: null, error: new Error("send receipt unavailable"), status: 503,
  }).then(resolve);
  mockSupabaseClient.rpc.mockReturnValue(failed);
  const read = makeQueryBuilder();
  read.maybeSingle
    .mockResolvedValueOnce({ data: null, error: new Error("read gateway unavailable"), status: 503 })
    .mockResolvedValueOnce({ data: { id: "saved", message_type: "text", content: "Olá", media_url: null }, error: null, status: 200 });
  mockSupabaseClient.from.mockReturnValue(read);

  await expect(sendMessage("chat", "sender", "Olá", "text", null, "request")).resolves.toMatchObject({ id: "saved" });
  expect(read.maybeSingle).toHaveBeenCalledTimes(2);
  expect(mockSupabaseClient.rpc).toHaveBeenCalledOnce();
});

it("stops receipt recovery when the read is explicitly unauthorized", async () => {
  const failed = makeQueryBuilder();
  failed.then = (resolve: (value: unknown) => unknown) => Promise.resolve({
    data: null, error: new Error("send receipt unavailable"), status: 503,
  }).then(resolve);
  mockSupabaseClient.rpc.mockReturnValue(failed);
  const read = makeQueryBuilder();
  read.maybeSingle.mockResolvedValue({ data: null, error: new Error("unauthorized"), status: 401 });
  mockSupabaseClient.from.mockReturnValue(read);

  await expect(sendMessage("chat", "sender", "Olá", "text", null, "request")).rejects.toThrow("send receipt unavailable");
  expect(read.maybeSingle).toHaveBeenCalledOnce();
});

it.each([true, false])("requires confirmation of a saved chat attachment after a lost receipt (%s)", async (saved) => {
  const error = new Error("Upload receipt lost");
  const upload = vi.fn().mockResolvedValue({ error });
  const exists = vi.fn().mockResolvedValue({ data: saved, error: null });
  mockSupabaseClient.storage.from.mockReturnValue({ upload, exists } as any);
  const result = uploadChatMedia("chat", "sender", new File(["audio"], "clip.m4a", { type: "audio/mp4" }), "audio");
  if (saved) await expect(result).resolves.toMatch(/^chat-media-private:chat\/sender\/.+\.m4a$/);
  else await expect(result).rejects.toBe(error);
  expect(exists).toHaveBeenCalledWith(upload.mock.calls[0][0]);
});

it("keeps an unconvertible HEIC out of chat storage", async () => {
  const warning = vi.spyOn(console, "warn").mockImplementation(() => {});
  try {
    await expect(uploadChatMedia("chat", "sender", new File(["invalid"], "photo.heic", { type: "image/heic" }), "image"))
      .rejects.toThrow("Não foi possível preparar esta foto HEIC.");
    expect(mockSupabaseClient.storage.from).not.toHaveBeenCalled();
  } finally {
    warning.mockRestore();
  }
});
