import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { Blob as NodeBlob, File as NodeFile } from "node:buffer";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import { makeQueryBuilder } from "./helpers/mockSupabase";
import Conversa from "@/pages/Conversa";
import type { Message } from "@/services/messageService";
const state = vi.hoisted(() => ({ user: { id: "me" }, send: vi.fn(), upload: vi.fn(), toast: vi.fn(), confirmTrade: vi.fn(), cancelProposal: vi.fn(), matchStatus: "completed", otherConfirmed: false, historyRefreshFailed: false, refetchHistory: vi.fn(), messages: [] as Message[] }));
const discardAudio = vi.hoisted(() => vi.fn());
vi.mock("react-router-dom", async original => ({ ...await original<object>(), useParams: () => ({ conversationId: "chat" }) }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: state.user }) }));
vi.mock("@/hooks/use-toast", () => ({ toast: (...args: unknown[]) => state.toast(...args), useToast: () => ({ toast: state.toast }) }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/services/reportService", () => ({ isConversationBlocked: async () => false }));
vi.mock("@/services/matchService", () => ({ confirmTrade: state.confirmTrade, cancelProposal: state.cancelProposal, getMatch: async () => ({
  id: "match", status: state.matchStatus, confirmed_by_b: state.otherConfirmed, my_item_side: "a", other_user: { user_id: "other", display_name: "Ana" },
  item_a: { name: "A", item_images: [] }, item_b: { name: "B", item_images: [] },
}) }));
vi.mock("@/hooks/useMessages", async original => ({
  ...await original<object>(),
  useMessages: () => ({ data: state.messages, isLoading: false, isError: state.historyRefreshFailed, isRefetchError: state.historyRefreshFailed, refetch: state.refetchHistory }),
}));
vi.mock("@/components/TradeContextCard", () => ({ default: () => null }));
vi.mock("@/pages/Conversa/ChatHeader", () => ({ ChatHeader: () => null }));
vi.mock("@/components/RatingDialog", () => ({ default: () => null }));
vi.mock("@/components/ChatSafetyDialog", () => ({ default: () => null }));
vi.mock("@/lib/fileValidation", async original => ({ ...await original<object>(), prepareImageForUpload: async (file: File) => file }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  from: (table: string) => {
    if (table === "conversations") return makeQueryBuilder({ id: "chat", match_id: "match" });
    if (table === "messages") return makeQueryBuilder(null);
    if (table === "profiles") return makeQueryBuilder({ chat_terms_accepted_at: "2026-10-21T12:00:00Z" });
    throw new Error(`Unexpected table ${table}`);
  },
  rpc: (name: string, args: unknown) => {
    if (name === "send_message") return { abortSignal: () => state.send(args) };
    if (name === "discard_pending_chat_audio") return { abortSignal: () => discardAudio(args) };
    throw new Error(`Unexpected RPC ${name}`);
  },
  storage: { from: () => ({ upload: (...args: unknown[]) => state.upload(...args), createSignedUrl: async () => ({ data: { signedUrl: "http://127.0.0.1:55531/photo.png" }, error: null }) }) },
} }));
const persisted = (content: string) => ({ data: { id: "message", conversation_id: "chat", sender_id: "me", message_type: "text", content, created_at: "2026-10-21T12:00:00Z", media_url: null }, error: null });
const input = () => screen.getByPlaceholderText("Digite sua mensagem...");
async function mount() { const view = renderWithProviders(<Conversa />, { route: "/chat/chat" }); await waitFor(() => expect(input()).toBeEnabled()); return view; }
describe("chat sends through the real page, mutation and service", () => {
  beforeEach(() => {
    vi.clearAllMocks(); state.matchStatus = "completed"; state.messages = []; state.historyRefreshFailed = false; sessionStorage.clear(); state.send.mockImplementation(async (args) => persisted(args.p_content));
    state.upload.mockResolvedValue({ data: { path: "photo.png" }, error: null });
  });
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
  it("keeps cached history and the composer available when a history refresh fails", async () => {
    state.messages = [{ ...persisted("Mensagem já carregada").data, message_type: "text", read_at: null }];
    state.historyRefreshFailed = true;
    const view = await mount();

    expect(screen.getByText("Mensagem já carregada")).toBeVisible();
    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível atualizar o histórico de mensagens.");
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(state.refetchHistory).toHaveBeenCalledOnce();

    state.historyRefreshFailed = false;
    view.rerender(<Conversa />);
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(input()).toBeEnabled();
  });
  it("keeps the draft and reports a server failure, then permits retry", async () => {
    state.send.mockResolvedValueOnce({ data: null, error: new Error("Offline") });
    await mount(); fireEvent.change(input(), { target: { value: "Vamos escolher um lugar público" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Não foi possível enviar a mensagem" })));
    expect(input()).toHaveValue("Vamos escolher um lugar público");
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(input()).toHaveValue(""));
  });
  it.each([false, true])("reconciles an acknowledged draft while preserving newer text (%s)", async (edit) => {
    const dismiss = vi.fn();
    state.toast.mockReturnValueOnce({ dismiss });
    state.send.mockResolvedValueOnce({ data: null, error: new Error("Offline") });
    const view = await mount();
    fireEvent.change(input(), { target: { value: "Texto confirmado depois" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Não foi possível enviar a mensagem" })));
    const requestId = state.send.mock.calls[0][0].p_request_id;
    if (edit) fireEvent.change(input(), { target: { value: "Novo rascunho" } });

    state.messages = [{ ...persisted("Texto confirmado depois").data, message_type: "text", read_at: null, request_id: requestId }];
    view.rerender(<Conversa />);

    await waitFor(() => expect(input()).toHaveValue(edit ? "Novo rascunho" : ""));
    expect(dismiss).toHaveBeenCalledOnce();
    expect(JSON.parse(sessionStorage.getItem("hypou:pending-chat:me:chat") ?? "null")).toEqual(edit ? { draft: "Novo rascunho" } : null);
    expect(state.send).toHaveBeenCalledOnce();
  });

  it("reuses the unresolved request after clearing the field and retyping the same message", async () => {
    state.send.mockResolvedValueOnce({ data: null, error: new Error("Offline") });
    const first = await mount();
    fireEvent.change(input(), { target: { value: "Mesmo texto" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.toast).toHaveBeenCalled());
    const requestId = state.send.mock.calls[0][0].p_request_id;
    fireEvent.change(input(), { target: { value: "" } });
    first.unmount();

    await mount();
    expect(input()).toHaveValue("");
    fireEvent.change(input(), { target: { value: "Mesmo texto" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(2));
    expect(state.send.mock.calls[1][0].p_request_id).toBe(requestId);
  });

  it("keeps the first unresolved request after a different send and returning to the conversation", async () => {
    state.send.mockResolvedValue({ data: null, error: new Error("Offline") });
    const first = await mount();
    for (const draft of ["Primeiro texto", "Segundo texto"]) {
      fireEvent.change(input(), { target: { value: draft } });
      fireEvent.keyDown(input(), { key: "Enter" });
      await waitFor(() => expect(state.toast).toHaveBeenCalledTimes(draft === "Primeiro texto" ? 1 : 2));
    }
    first.unmount();

    await mount();
    fireEvent.change(input(), { target: { value: "Primeiro texto" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(3));
    const ids = state.send.mock.calls.map(([args]) => args.p_request_id);
    expect(ids[2]).toBe(ids[0]);
    expect(ids[1]).not.toBe(ids[0]);
  });

  it("restores edited text after leaving and uses a new ID for the changed message", async () => {
    state.send.mockResolvedValueOnce({ data: null, error: new Error("Offline") });
    const first = await mount();
    fireEvent.change(input(), { target: { value: "Texto original" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.toast).toHaveBeenCalled());
    const previousId = state.send.mock.calls[0][0].p_request_id;
    fireEvent.change(input(), { target: { value: "Texto editado e ainda não enviado" } });
    first.unmount();

    await mount();
    expect(input()).toHaveValue("Texto editado e ainda não enviado");
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(2));
    expect(state.send.mock.calls[1][0].p_request_id).not.toBe(previousId);
  });

  it("locks a cancelled conversation when sending reveals a missed realtime update", async () => {
    state.matchStatus = "accepted";
    await mount();
    state.matchStatus = "cancelled";
    state.send.mockResolvedValueOnce({ data: null, error: new Error("conversation_closed") });
    fireEvent.change(input(), { target: { value: "Mensagem após o cancelamento" } });
    fireEvent.keyDown(input(), { key: "Enter" });

    await waitFor(() => expect(screen.queryByPlaceholderText("Digite sua mensagem...")).not.toBeInTheDocument());
    expect(state.send).toHaveBeenCalledOnce();
  });

  it("does not discard a newer draft while an earlier send is pending", async () => {
    let resolve!: (value: unknown) => void; state.send.mockReturnValueOnce(new Promise(r => { resolve = r; }));
    await mount(); fireEvent.change(input(), { target: { value: "Primeira mensagem" } });
    fireEvent.keyDown(input(), { key: "Enter" });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(1));
    expect(input()).toHaveValue("Primeira mensagem");
    fireEvent.change(input(), { target: { value: "Rascunho novo" } });
    await act(async () => resolve(persisted("Primeira mensagem")));
    expect(input()).toHaveValue("Rascunho novo");
  });
  it("keeps media pending until the message is persisted and reports send failure", async () => {
    let resolve!: (value: unknown) => void; state.send.mockReturnValueOnce(new Promise(r => { resolve = r; }));
    const view = await mount();
    const picker = view.container.querySelector('input[type="file"][accept="image/*"]')!;
    fireEvent.change(picker, { target: { files: [new File(["fake image"], "photo.png", { type: "image/png" })] } });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(1));
    expect(screen.getByText("Enviando mídia...")).toBeInTheDocument(); expect(input()).toBeDisabled();
    await act(async () => resolve({ data: null, error: new Error("Message rejected") }));
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ description: "Falha ao enviar mídia." })));
    expect(input()).toBeEnabled(); expect(screen.queryByText("Enviando mídia...")).not.toBeInTheDocument();
  });
  it.each(["discarded", "sent"])("keeps recorded audio until the server confirms it was %s", async (result) => {
    const recorder = {
      start: vi.fn(), stop: vi.fn(), state: "recording", mimeType: "audio/webm",
      ondataavailable: (_event: { data: Blob }) => {},
      onstop: async () => {},
    };
    vi.stubGlobal("Blob", NodeBlob);
    vi.stubGlobal("File", NodeFile);
    vi.stubGlobal("MediaRecorder", Object.assign(vi.fn(function () { return recorder; }), { isTypeSupported: () => true }));
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: {
      getUserMedia: async () => ({ getTracks: () => [{ stop: vi.fn() }] }),
    } });
    state.send.mockResolvedValueOnce({ data: null, error: new Error("Send unavailable") });
    let acknowledge!: (response: { data: string; error: null }) => void;
    discardAudio.mockReset()
      .mockResolvedValueOnce({ data: null, error: new Error("Discard unavailable") })
      .mockReturnValueOnce(new Promise(resolve => { acknowledge = resolve; }));
    await mount();
    const now = vi.spyOn(Date, "now").mockReturnValue(Date.now());
    try {
      const mic = screen.getByRole("button", { name: "Segure para gravar áudio" });
      fireEvent.pointerDown(mic, { pointerId: 1 });
      await waitFor(() => expect(recorder.start).toHaveBeenCalledOnce());
      now.mockReturnValue(Date.now() + 600);
      fireEvent.pointerUp(mic, { pointerId: 1 });
      expect(recorder.stop).toHaveBeenCalledOnce();
      await act(async () => {
        recorder.ondataavailable({ data: new Blob([new Uint8Array([0x1a, 0x45, 0xdf, 0xa3])], { type: "audio/webm" }) });
        await recorder.onstop();
      });
    } finally {
      now.mockRestore();
    }

    const discard = await screen.findByRole("button", { name: "Descartar áudio" });
    const resend = screen.getByRole("button", { name: "Reenviar áudio" });
    const requestId = state.send.mock.calls[0][0].p_request_id;
    expect(requestId).toEqual(expect.any(String));
    expect(state.upload.mock.calls[0][0]).toBe(`chat/me/${requestId}.webm`);
    fireEvent.click(discard);
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Não foi possível descartar o áudio" })));
    expect(discard).toBeEnabled();
    expect(resend).toBeEnabled();

    fireEvent.click(discard);
    expect(resend).toBeDisabled();
    expect(discardAudio.mock.calls).toEqual(Array.from({ length: 2 }, () => [{
      p_conversation_id: "chat", p_request_id: requestId, p_extension: "webm",
    }]));
    await act(async () => acknowledge({ data: result, error: null }));
    expect(screen.queryByText("Áudio pendente")).not.toBeInTheDocument();
    expect(state.send).toHaveBeenCalledOnce();
    if (result === "sent") {
      expect(state.refetchHistory).toHaveBeenCalledOnce();
      expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "O áudio já foi enviado" }));
    } else {
      expect(state.refetchHistory).not.toHaveBeenCalled();
    }
  });
  it("sends only once when Enter repeats before the first response", async () => {
    let resolve!: (value: unknown) => void; state.send.mockReturnValue(new Promise(r => { resolve = r; }));
    await mount(); fireEvent.change(input(), { target: { value: "Uma mensagem" } });
    act(() => { fireEvent.keyDown(input(), { key: "Enter" }); fireEvent.keyDown(input(), { key: "Enter" }); });
    await waitFor(() => expect(state.send).toHaveBeenCalledTimes(1));
    await act(async () => resolve(persisted("Uma mensagem")));
    expect(input()).toHaveValue("");
  });
  it.each(["release", "leave"])("does not start recording after a late microphone grant following %s", async (action) => {
    let grant!: (stream: MediaStream) => void;
    const stop = vi.fn();
    const recorder = { start: vi.fn(), stop: vi.fn(), state: "inactive", mimeType: "audio/webm" };
    const Recorder = Object.assign(vi.fn(function () { return recorder; }), { isTypeSupported: () => true });
    vi.stubGlobal("MediaRecorder", Recorder);
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: { getUserMedia: () => new Promise<MediaStream>(r => { grant = r; }) } });
    const view = await mount();
    const button = screen.getByRole("button", { name: "Segure para gravar áudio" });
    fireEvent.pointerDown(button, { pointerId: 1 });
    if (action === "release") fireEvent.pointerUp(button, { pointerId: 1 });
    else view.unmount();
    await act(async () => grant({ getTracks: () => [{ stop }] } as unknown as MediaStream));
    expect(Recorder).not.toHaveBeenCalled();
    expect(stop).toHaveBeenCalledTimes(1);
    expect(state.upload).not.toHaveBeenCalled();
  });
  it.each(["start", "recording"])("releases the microphone after a %s error and permits a new recording", async (failure) => {
    const stopTrack = vi.fn();
    const recorder = {
      start: vi.fn(), stop: vi.fn(), state: "recording", mimeType: "audio/webm",
      onerror: (_event: Event) => {},
    };
    if (failure === "start") recorder.start.mockImplementationOnce(() => { throw new Error("Recorder failed"); });
    vi.stubGlobal("MediaRecorder", Object.assign(vi.fn(function () { return recorder; }), { isTypeSupported: () => true }));
    const getUserMedia = vi.fn(async () => ({ getTracks: () => [{ stop: stopTrack }] }));
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: { getUserMedia } });
    await mount();
    const press = () => fireEvent.pointerDown(screen.getByRole("button", { name: "Segure para gravar áudio" }), { pointerId: 1 });
    press();
    await waitFor(() => expect(recorder.start).toHaveBeenCalledOnce());
    if (failure === "recording") await act(async () => recorder.onerror(new Event("error")));

    await waitFor(() => expect(stopTrack).toHaveBeenCalledOnce());
    expect(state.upload).not.toHaveBeenCalled();
    press();
    await waitFor(() => expect(getUserMedia).toHaveBeenCalledTimes(2));
  });

  it("releases the microphone when the negotiation closes during recording", async () => {
    const stop = vi.fn();
    const recorder = { start: vi.fn(), stop: vi.fn(), state: "recording", mimeType: "audio/webm" };
    vi.stubGlobal("MediaRecorder", Object.assign(vi.fn(function () { return recorder; }), { isTypeSupported: () => true }));
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: { getUserMedia: async () => ({ getTracks: () => [{ stop }] }) } });
    state.matchStatus = "accepted";
    const view = await mount();
    fireEvent.pointerDown(screen.getByRole("button", { name: "Segure para gravar áudio" }), { pointerId: 1 });
    await waitFor(() => expect(recorder.start).toHaveBeenCalledTimes(1));

    state.matchStatus = "cancelled";
    await act(async () => { await view.queryClient.invalidateQueries({ queryKey: ["conversation-detail", "chat", "me"] }); });

    await waitFor(() => expect(screen.getByText(/Conversa encerrada/)).toBeInTheDocument());
    expect(recorder.stop).toHaveBeenCalledOnce();
    expect(stop).toHaveBeenCalledOnce();
    expect(state.upload).not.toHaveBeenCalled();
  });

  it("stops microphone tracks and recorder when leaving an active recording", async () => {
    const stop = vi.fn();
    const recorder = { start: vi.fn(), stop: vi.fn(), state: "recording", mimeType: "audio/webm" };
    vi.stubGlobal("MediaRecorder", Object.assign(vi.fn(function () { return recorder; }), { isTypeSupported: () => true }));
    vi.stubGlobal("navigator", { ...navigator, mediaDevices: { getUserMedia: async () => ({ getTracks: () => [{ stop }] }) } });
    const view = await mount();
    fireEvent.pointerDown(screen.getByRole("button", { name: "Segure para gravar áudio" }), { pointerId: 1 });
    await waitFor(() => expect(recorder.start).toHaveBeenCalledTimes(1));
    view.unmount();
    expect(stop).toHaveBeenCalledTimes(1);
    expect(recorder.stop).toHaveBeenCalledTimes(1);
    expect(state.upload).not.toHaveBeenCalled();
  });

});

it.each([
  ["Já troquei, confirmar entrega", "Sim, já troquei", "Conclusão confirmada! ✅", state.confirmTrade],
  ["Desistir da negociação", "Desistir", "Negociação cancelada", state.cancelProposal],
] as const)("acknowledges %s while refreshing chat details in the background", async (open, submit, title, write) => {
  state.matchStatus = "accepted";
  state.toast.mockClear();
  write.mockReset().mockResolvedValue(undefined);
  try {
    const view = await mount();
    const refresh = vi.spyOn(view.queryClient, "invalidateQueries").mockReturnValue(new Promise(() => {}));
    fireEvent.click(await screen.findByRole("button", { name: open }));
    fireEvent.click(await screen.findByRole("button", { name: submit }));
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title })));
    expect(write).toHaveBeenCalledExactlyOnceWith("match", "me");
    expect(screen.queryByRole("button", { name: open })).not.toBeInTheDocument();
    expect(refresh).toHaveBeenCalledWith({ queryKey: ["conversation-detail", "chat"] });
    expect(refresh).toHaveBeenCalledWith({ queryKey: ["matches", "me"] });
  } finally {
    cleanup();
    state.matchStatus = "completed";
  }
});

it("announces completion when the other participant confirmed after the chat loaded", async () => {
  state.matchStatus = "accepted";
  state.toast.mockClear();
  state.confirmTrade.mockReset().mockImplementation(async () => {
    state.matchStatus = "completed";
    state.otherConfirmed = true;
  });
  try {
    await mount();
    fireEvent.click(await screen.findByRole("button", { name: "Já troquei, confirmar entrega" }));
    fireEvent.click(await screen.findByRole("button", { name: "Sim, já troquei" }));
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({
      title: "Negociação concluída! ✅",
    })));
    expect(state.toast).not.toHaveBeenCalledWith(expect.objectContaining({
      description: "Aguardando o outro lado confirmar para concluir.",
    }));
  } finally {
    cleanup();
    state.matchStatus = "completed";
    state.otherConfirmed = false;
  }
});

it("ignores an older confirmation acknowledgement after the trade was cancelled", async () => {
  state.matchStatus = "accepted";
  state.toast.mockClear();
  let acknowledge!: () => void;
  state.confirmTrade.mockReset().mockReturnValueOnce(new Promise<void>(resolve => { acknowledge = resolve; }));
  try {
    const view = await mount();
    fireEvent.click(await screen.findByRole("button", { name: "Já troquei, confirmar entrega" }));
    fireEvent.click(await screen.findByRole("button", { name: "Sim, já troquei" }));
    expect(state.confirmTrade).toHaveBeenCalledOnce();

    state.matchStatus = "cancelled";
    await act(async () => {
      await view.queryClient.invalidateQueries({ queryKey: ["conversation-detail", "chat", "me"] });
    });
    await waitFor(() => expect(screen.queryByRole("button", { name: "Desistir da negociação" })).not.toBeInTheDocument());

    await act(async () => acknowledge());
    expect(view.queryClient.getQueryData(["conversation-detail", "chat", "me"])).toMatchObject({ match_status: "cancelled" });
    expect(state.toast).not.toHaveBeenCalledWith(expect.objectContaining({ title: "Conclusão confirmada! ✅" }));
  } finally {
    cleanup();
    state.matchStatus = "completed";
  }
});

it.each([
  ["Já troquei, confirmar entrega", "Sim, já troquei", "cancelled", state.confirmTrade],
  ["Desistir da negociação", "Desistir", "completed", state.cancelProposal],
] as const)("refreshes the chat when %s loses a concurrent trade action", async (open, submit, terminalStatus, write) => {
  state.matchStatus = "accepted";
  state.toast.mockClear();
  write.mockReset().mockImplementationOnce(async () => {
    state.matchStatus = terminalStatus;
    throw new Error("A negociação mudou");
  });
  try {
    const view = await mount();
    fireEvent.click(await screen.findByRole("button", { name: open }));
    fireEvent.click(await screen.findByRole("button", { name: submit }));

    await waitFor(() => expect(view.queryClient.getQueryData(["conversation-detail", "chat", "me"]))
      .toMatchObject({ match_status: terminalStatus }));
    expect(screen.queryByRole("button", { name: open })).not.toBeInTheDocument();
  } finally {
    cleanup();
    state.matchStatus = "completed";
  }
});
