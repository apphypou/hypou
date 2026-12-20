import { cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import ChatSafetyDialog from "@/components/ChatSafetyDialog";
const state = vi.hoisted(() => ({ save: vi.fn(), read: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: () => {
      const save = { single: state.save, abortSignal: () => save };
      const read = { single: state.read, abortSignal: () => read, eq: () => read };
      return { select: () => read, update: () => ({ eq: () => ({ select: () => save }) }) };
    },
  },
}));
afterEach(cleanup);beforeEach(()=>vi.clearAllMocks());
async function open(onAccepted:()=>void){
 renderWithProviders(<ChatSafetyDialog open userId="qa" onAccepted={onAccepted}/>);
 fireEvent.click(screen.getByRole('button',{name:'Continuar'}));
 await screen.findByText('Termos de Uso do Chat');fireEvent.click(screen.getByRole('checkbox'));
}
it('does not report acceptance on database error and allows retry',async()=>{
 state.save.mockResolvedValueOnce({data:null,error:new Error('Offline')}).mockResolvedValue({data:{chat_terms_accepted_at:'2026-10-21T00:00:00Z'},error:null});
 const accepted=vi.fn();await open(accepted);fireEvent.click(screen.getByRole('button',{name:'Aceitar e Continuar'}));
 await waitFor(()=>expect(state.save).toHaveBeenCalledTimes(1));expect(accepted).not.toHaveBeenCalled();
 expect(await screen.findByRole('alert')).toHaveTextContent(/não foi possível/i);
 fireEvent.click(screen.getByRole('button',{name:'Aceitar e Continuar'}));await waitFor(()=>expect(accepted).toHaveBeenCalledTimes(1));
});
it('does not unlock the chat when no profile was updated',async()=>{
 state.save.mockResolvedValue({data:null,error:null});const accepted=vi.fn();await open(accepted);fireEvent.click(screen.getByRole('button',{name:'Aceitar e Continuar'}));
 await waitFor(()=>expect(state.save).toHaveBeenCalledTimes(1));expect(accepted).not.toHaveBeenCalled();expect(await screen.findByRole('alert')).toBeInTheDocument();
});
it('recovers after a rejected transport promise',async()=>{
 state.save.mockRejectedValueOnce(new Error('Disconnected')).mockResolvedValue({data:{chat_terms_accepted_at:'2026-10-21T00:00:00Z'},error:null});
 const accepted=vi.fn();await open(accepted);fireEvent.click(screen.getByRole('button',{name:'Aceitar e Continuar'}));
 expect(await screen.findByRole('alert')).toBeInTheDocument();fireEvent.click(screen.getByRole('button',{name:'Aceitar e Continuar'}));await waitFor(()=>expect(accepted).toHaveBeenCalledOnce());
});


it("unlocks the chat when a failed response is followed by a persisted acceptance", async () => {
  state.save.mockResolvedValueOnce({ status: 503, data: null, error: new Error("Connection lost") });
  state.read.mockResolvedValueOnce({ data: { chat_terms_accepted_at: "2026-10-21T00:00:00Z" }, error: null });
  const accepted = vi.fn();
  await open(accepted);
  fireEvent.click(screen.getByRole("button", { name: "Aceitar e Continuar" }));
  await waitFor(() => expect(accepted).toHaveBeenCalledOnce());
  expect(state.save).toHaveBeenCalledOnce();
  expect(state.read).toHaveBeenCalledOnce();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});
