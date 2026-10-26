import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import { makeQueryBuilder } from "./helpers/mockSupabase";
import Conversa from "@/pages/Conversa";
const state = vi.hoisted(() => ({ user: { id: "me" }, send: vi.fn(), upload: vi.fn(), toast: vi.fn(), profile: vi.fn(), conversation: vi.fn(), matchStatus: "completed" }));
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
  useMessages: () => ({ data: [], isLoading: false, refetch: async () => ({}) }),
}));
vi.mock("@/components/TradeContextCard", () => ({ default: () => null }));
vi.mock("@/pages/Conversa/ChatHeader", () => ({ ChatHeader: () => null }));
vi.mock("@/components/RatingDialog", () => ({ default: () => null }));
vi.mock("@/components/ChatSafetyDialog", () => ({ default: () => null }));
vi.mock("@/lib/fileValidation", async original => ({ ...await original<object>(), prepareImageForUpload: async (file: File) => file }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  from: (table: string) => {
    if (table === "conversations") { const query = makeQueryBuilder(); query.maybeSingle = () => state.conversation(); return query; }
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
beforeEach(() => { state.matchStatus = "completed"; state.conversation.mockResolvedValue({ data: { id: "chat", match_id: "match" }, error: null }); });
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

it.each(["cancelled", "rejected"])("explains a %s negotiation without claiming the item is unavailable", async (status) => {
 state.matchStatus = status;
 state.profile.mockResolvedValue({data:{chat_terms_accepted_at:"2026-10-21T00:00:00Z"},error:null});
 renderWithProviders(<Conversa/>,{route:"/chat/chat"});
 expect(await screen.findByText("Esta negociação foi encerrada. O histórico permanece disponível.")).toBeInTheDocument();
 expect(screen.queryByText("Este item não está mais disponível.")).not.toBeInTheDocument();
 expect(screen.queryByPlaceholderText("Digite sua mensagem...")).not.toBeInTheDocument();
});
