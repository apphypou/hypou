import { act, cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import Configuracoes from '@/pages/Configuracoes';
import { getBlockedUsers } from '@/services/reportService';
import { renderWithProviders } from './helpers/renderWithProviders';
const state=vi.hoisted(()=>({blocks:vi.fn(),profiles:vi.fn()}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:{id:'qa'}})}));
vi.mock('@/hooks/useRealtimeInvalidate',()=>({useRealtimeInvalidate:()=>{}}));
vi.mock('@/components/BottomNav',()=>({default:()=>null}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{from:(table:string)=>{
 if(table==='blocked_users')return{select:()=>({eq:()=>({order:()=>state.blocks()})})};
 if(table==='public_profiles')return{select:()=>({in:()=>state.profiles()})};
 throw Error('Unexpected table '+table);
}}}));
beforeEach(()=>{state.blocks.mockReset().mockResolvedValue({data:[{blocked_id:'blocked',created_at:'2026-10-21T00:00:00Z'}],error:null});state.profiles.mockReset().mockResolvedValue({data:[{user_id:'blocked',display_name:'Bruno QA',avatar_url:null}],error:null});});
afterEach(cleanup);
const open=()=>{renderWithProviders(<Configuracoes/>);fireEvent.click(screen.getByRole('button',{name:'Pessoas bloqueadas'}));};
it('does not mistake a loading blocked list for an empty list',async()=>{
 let resolve!:(v:unknown)=>void;state.blocks.mockReturnValue(new Promise(r=>{resolve=r}));open();
 expect(screen.queryByText('Nenhum usuário bloqueado')).not.toBeInTheDocument();expect(screen.getByRole('status')).toHaveTextContent(/carregando/i);
 await act(async()=>resolve({data:[],error:null}));await screen.findByText('Nenhum usuário bloqueado');
});
it('reports failed block reads and permits recovery instead of showing an empty list',async()=>{
 state.blocks.mockResolvedValueOnce({data:null,error:new Error('Offline')});open();
 expect(await screen.findByRole('alert')).toHaveTextContent(/bloqueados/i);expect(screen.queryByText('Nenhum usuário bloqueado')).not.toBeInTheDocument();
 fireEvent.click(screen.getByRole('button',{name:'Tentar novamente'}));await screen.findByText('Bruno QA');
});
it('propagates a profile lookup error rather than replacing every name with a deleted-profile fallback',async()=>{
 state.profiles.mockResolvedValue({data:null,error:new Error('Profiles unavailable')});await expect(getBlockedUsers('qa')).rejects.toThrow('Profiles unavailable');
});
it('still permits unblocking when a profile is legitimately missing',async()=>{
 state.profiles.mockResolvedValue({data:[],error:null});const rows=await getBlockedUsers('qa');expect(rows).toHaveLength(1);expect(rows[0].user_id).toBe('blocked');expect(rows[0].display_name).toBe('Usuário bloqueado');
});
