import { cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import ChatSafetyDialog from "@/components/ChatSafetyDialog";
const state=vi.hoisted(()=>({save:vi.fn()}));
vi.mock("@/integrations/supabase/client",()=>({supabase:{from:()=>({update:()=>({eq:()=>({select:()=>({single:()=>state.save()}),then:(resolve: (value: unknown)=>unknown,reject: (error: unknown)=>unknown)=>state.save().then(resolve,reject)})})})}}));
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
