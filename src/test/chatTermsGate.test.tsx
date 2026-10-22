import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import { makeQueryBuilder } from "./helpers/mockSupabase";
import Conversa from "@/pages/Conversa";
const state = vi.hoisted(() => ({ user: { id: "me" }, send: vi.fn(), upload: vi.fn(), toast: vi.fn(), profile: vi.fn() }));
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
    if (table === "profiles") return {select:()=>({eq:()=>({single:()=>state.profile()})})};
    throw new Error(`Unexpected table ${table}`);
  },
  rpc: (name: string, args: unknown) => {
    if (name === "send_message") return state.send(args);
    throw new Error(`Unexpected RPC ${name}`);
  },
  storage: { from: () => ({ upload: (...args: unknown[]) => state.upload(...args), createSignedUrl: async () => ({ data: { signedUrl: "http://127.0.0.1:55531/photo.png" }, error: null }) }) },
} }));
afterEach(cleanup);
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
