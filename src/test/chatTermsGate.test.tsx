import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import { makeQueryBuilder } from "./helpers/mockSupabase";
import Conversa from "@/pages/Conversa";
const state = vi.hoisted(() => ({ user: { id: "me" }, send: vi.fn(), upload: vi.fn(), toast: vi.fn(), profile: vi.fn(), conversation: vi.fn(), matchStatus: "completed", messages: [] as unknown[], rating: null as null | { score: number }, historyError: false, olderError: false, loadOlder: vi.fn() }));
vi.mock("react-router-dom", async original => ({ ...await original<object>(), useParams: () => ({ conversationId: "chat" }) }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: state.user }) }));
vi.mock("@/hooks/use-toast", () => ({ toast: (...args: unknown[]) => state.toast(...args), useToast: () => ({ toast: state.toast }) }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/services/reportService", () => ({ isConversationBlocked: async () => false }));
vi.mock("@/services/matchService", () => ({ getMatch: async () => ({
  id: "match", status: state.matchStatus, my_item_side: "a", other_user: { user_id: "other", display_name: "Ana" },
  item_a: { name: "A", item_images: [] }, item_b: { name: "B", item_images: [] },
}) }));
vi.mock("@/hooks/useMessages", async original => ({
  ...await original<object>(),
  useMessages: () => ({ data: state.messages, isLoading: false, isError: state.historyError, isFetchNextPageError: state.olderError, hasNextPage: state.olderError, fetchNextPage: state.loadOlder, refetch: async () => ({}) }),
}));
vi.mock("@/components/TradeContextCard", () => ({ default: () => null }));
vi.mock("@/pages/Conversa/ChatHeader", () => ({ ChatHeader: ({ onOpenRate }: { onOpenRate?: () => void }) => onOpenRate ? <button onClick={onOpenRate}>Avaliar conversa</button> : null }));
vi.mock("@/components/RatingDialog", () => ({ default: () => null }));
vi.mock("@/components/ChatSafetyDialog", () => ({ default: () => null }));
vi.mock("@/lib/fileValidation", async original => ({ ...await original<object>(), prepareImageForUpload: async (file: File) => file }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  from: (table: string) => {
    if (table === "conversations") { const query = makeQueryBuilder(); query.maybeSingle = () => state.conversation(); return query; }
    if (table === "ratings") { const query = makeQueryBuilder(); query.maybeSingle = async () => ({ data: state.rating, error: null }); return query; }
    if (table === "profiles") { const query = makeQueryBuilder(); query.single = () => state.profile(); return query; }
    throw new Error(`Unexpected table ${table}`);
  },
  rpc: (name: string, args: unknown) => {
    if (name === "send_message") return { abortSignal: () => state.send(args) };
    throw new Error(`Unexpected RPC ${name}`);
  },
  storage: { from: () => ({ upload: (...args: unknown[]) => state.upload(...args), createSignedUrl: async () => ({ data: { signedUrl: "http://127.0.0.1:55531/photo.png" }, error: null }) }) },
} }));
afterEach(cleanup);
beforeEach(() => { state.rating = null; state.messages = []; state.historyError = false; state.olderError = false; state.loadOlder.mockReset().mockResolvedValue({ isError: true }); state.matchStatus = "completed"; state.conversation.mockResolvedValue({ data: { id: "chat", match_id: "match" }, error: null }); });
it("keeps composer hidden until terms verification resolves",async()=>{
 let resolve!: (value: unknown)=>void;state.profile.mockReturnValue(new Promise(r=>{resolve=r}));
 renderWithProviders(<Conversa/>,{route:"/chat/chat"});
 expect(screen.queryByPlaceholderText("Digite sua mensagem...")).not.toBeInTheDocument();
 await act(async()=>resolve({data:{chat_terms_accepted_at:"2026-10-21T00:00:00Z"},error:null}));
 await screen.findByPlaceholderText("Digite sua mensagem...");
});
it("reports a verification failure without pretending terms were unaccepted, and permits retry",async()=>{
 state.profile.mockResolvedValueOnce({data:null,error:new Error("Offline")}).mockResolvedValue({data:{chat_terms_accepted_at:"2026-10-21T00:00:00Z"},error:null});
 renderWithProviders(<Conversa/>,{route:"/chat/chat"});
 expect(await screen.findByRole("alert")).toHaveTextContent(/termos/i);
 expect(screen.queryByPlaceholderText("Digite sua mensagem...")).not.toBeInTheDocument();
 fireEvent.click(screen.getByRole("button",{name:"Tentar novamente"}));
 await screen.findByPlaceholderText("Digite sua mensagem...");
});
it("reports failed conversation loading, keeps sending locked and recovers on retry", async () => {
 state.profile.mockResolvedValue({ data: { chat_terms_accepted_at: "2026-10-21T00:00:00Z" }, error: null });
 state.conversation.mockResolvedValueOnce({ data: null, error: new Error("read_timeout") }).mockResolvedValue({ data: { id: "chat", match_id: "match" }, error: null });
 renderWithProviders(<Conversa />, { route: "/chat/chat" });
 expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar a conversa");
 expect(screen.queryByPlaceholderText("Digite sua mensagem...")).not.toBeInTheDocument();
 fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
 expect(await screen.findByPlaceholderText("Digite sua mensagem...")).toBeEnabled();
});

it("does not display an empty history when reading messages fails", async () => {
 state.profile.mockResolvedValue({data:{chat_terms_accepted_at:"2026-10-21T00:00:00Z"},error:null});
 state.historyError = true;
 renderWithProviders(<Conversa/>,{route:"/chat/chat"});
 expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar a conversa");
 expect(screen.queryByText("Vocês deram match! Comece a negociar.")).not.toBeInTheDocument();
});

it("keeps the composer open when only loading older messages fails", async () => {
 state.profile.mockResolvedValue({data:{chat_terms_accepted_at:"2026-10-21T00:00:00Z"},error:null});
 state.messages = [{ id:"recent", sender_id:"other", content:"Mensagem recente", message_type:"text", created_at:"2026-10-21T00:00:00Z" }];
 state.historyError = true;
 state.olderError = true;
 renderWithProviders(<Conversa/>,{route:"/chat/chat"});
 expect(await screen.findByPlaceholderText("Digite sua mensagem...")).toBeEnabled();
 expect(screen.getByText("Mensagem recente")).toBeInTheDocument();
 expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar as mensagens anteriores.");
 fireEvent.click(screen.getByRole("button",{name:"Tentar novamente"}));
 expect(state.loadOlder).toHaveBeenCalledTimes(1);
});

it.each(["cancelled", "rejected"])("explains a %s negotiation without claiming the item is unavailable", async (status) => {
 state.matchStatus = status;
 state.profile.mockResolvedValue({data:{chat_terms_accepted_at:"2026-10-21T00:00:00Z"},error:null});
 renderWithProviders(<Conversa/>,{route:"/chat/chat"});
 expect(await screen.findByText("Esta negociação foi encerrada. O histórico permanece disponível.")).toBeInTheDocument();
 expect(screen.queryByText("Este item não está mais disponível.")).not.toBeInTheDocument();
 expect(screen.queryByPlaceholderText("Digite sua mensagem...")).not.toBeInTheDocument();
});

it("removes the chat rating action once this participant has rated the trade", async () => {
  state.profile.mockResolvedValue({ data: { chat_terms_accepted_at: "2026-10-21T00:00:00Z" }, error: null });
  const view = renderWithProviders(<Conversa />, { route: "/chat/chat" });
  await screen.findByRole("button", { name: "Avaliar conversa" });

  state.rating = { score: 4 };
  await act(async () => { await view.queryClient.invalidateQueries({ queryKey: ["match-rating", "match", "me"] }); });
  await waitFor(() => expect(screen.queryByRole("button", { name: "Avaliar conversa" })).not.toBeInTheDocument());
});
