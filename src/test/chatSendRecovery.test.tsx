import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import { makeQueryBuilder } from "./helpers/mockSupabase";
import Conversa from "@/pages/Conversa";
const state = vi.hoisted(() => ({ user: { id: "me" }, send: vi.fn(), upload: vi.fn(), toast: vi.fn() }));
vi.mock("react-router-dom", async original => ({ ...await original<object>(), useParams: () => ({ conversationId: "chat" }) }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: state.user }) }));
vi.mock("@/hooks/use-toast", () => ({ toast: (...args: unknown[]) => state.toast(...args), useToast: () => ({ toast: state.toast }) }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/services/reportService", () => ({ isConversationBlocked: async () => false }));
vi.mock("@/services/matchService", () => ({ getMatch: async () => ({
  id: "match", status: "completed", my_item_side: "a", other_user: { user_id: "other", display_name: "Ana" },
  item_a: { name: "A", item_images: [] }, item_b: { name: "B", item_images: [] },
}) }));
vi.mock("@/hooks/useMessages", async original => ({
  ...await original<object>(),
  useMessages: () => ({ data: [], isLoading: false }),
}));
vi.mock("@/components/TradeContextCard", () => ({ default: () => null }));
vi.mock("@/pages/Conversa/ChatHeader", () => ({ ChatHeader: () => null }));
vi.mock("@/components/RatingDialog", () => ({ default: () => null }));
vi.mock("@/components/ChatSafetyDialog", () => ({ default: () => null }));
vi.mock("@/lib/fileValidation", async original => ({ ...await original<object>(), prepareImageForUpload: async (file: File) => file }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  from: (table: string) => {
    if (table === "conversations") return makeQueryBuilder({ id: "chat", match_id: "match" });
    if (table === "profiles") return makeQueryBuilder({ chat_terms_accepted_at: "2026-10-21T12:00:00Z" });
    throw new Error(`Unexpected table ${table}`);
  },
  rpc: (name: string, args: unknown) => {
    if (name === "send_message") return { abortSignal: () => state.send(args) };
    throw new Error(`Unexpected RPC ${name}`);
  },
  storage: { from: () => ({ upload: (...args: unknown[]) => state.upload(...args), createSignedUrl: async () => ({ data: { signedUrl: "http://127.0.0.1:55531/photo.png" }, error: null }) }) },
} }));
const persisted = (content: string) => ({ data: { id: "message", conversation_id: "chat", sender_id: "me", message_type: "text", content, created_at: "2026-10-21T12:00:00Z", media_url: null }, error: null });
const input = () => screen.getByPlaceholderText("Digite sua mensagem...");
async function mount() { const view = renderWithProviders(<Conversa />, { route: "/chat/chat" }); await waitFor(() => expect(input()).toBeEnabled()); return view; }
describe("chat sends through the real page, mutation and service", () => {
  beforeEach(() => {
    vi.clearAllMocks(); state.send.mockImplementation(async (args) => persisted(args.p_content));
    state.upload.mockResolvedValue({ data: { path: "photo.png" }, error: null });
  });
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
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
