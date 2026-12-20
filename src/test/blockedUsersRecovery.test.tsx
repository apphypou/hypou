import { act, cleanup, fireEvent, screen } from '@testing-library/react';
import { QueryClient } from '@tanstack/react-query';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import Configuracoes from '@/pages/Configuracoes';
import { getBlockedUsers } from '@/services/reportService';
import { hideBlockedListings } from '@/lib/blockedListingsCache';
import { renderWithProviders } from './helpers/renderWithProviders';
const state=vi.hoisted(()=>({blocks:vi.fn(), remove:vi.fn()}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:{id:'qa'}})}));
vi.mock('@/hooks/useRealtimeInvalidate',()=>({useRealtimeInvalidate:()=>{}}));
vi.mock('@/components/BottomNav',()=>({default:()=>null}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{rpc:()=>({abortSignal:()=>state.blocks()}),from:()=>({delete:()=>({eq:()=>({eq:()=>({abortSignal:state.remove})})})})}}));
beforeEach(()=>{state.remove.mockReset();state.blocks.mockReset().mockResolvedValue({data:[{user_id:'blocked',display_name:'Bruno QA',avatar_url:null,blocked_at:'2026-10-21T00:00:00Z'}],error:null});});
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
it('propagates a failed private block-list read',async()=>{
 state.blocks.mockResolvedValue({data:null,error:new Error('Profiles unavailable')});await expect(getBlockedUsers()).rejects.toThrow('Profiles unavailable');
});
it('still permits unblocking when a profile is legitimately missing',async()=>{
 state.blocks.mockResolvedValue({data:[{user_id:'blocked',display_name:'Usuário bloqueado',avatar_url:null,blocked_at:'2026-10-21T00:00:00Z'}],error:null});const rows=await getBlockedUsers();expect(rows).toHaveLength(1);expect(rows[0].user_id).toBe('blocked');expect(rows[0].display_name).toBe('Usuário bloqueado');
});

it("removes an acknowledged unblock from the visible list when the refresh fails", async () => {
  state.remove.mockResolvedValueOnce({ error: null, status: 204 });
  open();
  const button = await screen.findByRole("button", { name: "Desbloquear" });
  state.blocks.mockResolvedValueOnce({ data: null, error: new Error("Offline") });
  fireEvent.click(button);

  expect(await screen.findByRole("alert")).toHaveTextContent(/bloqueados/i);
  expect(screen.queryByText("Bruno QA")).not.toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Desbloquear" })).not.toBeInTheDocument();
});

it("prevents another unblock for the same user until the pending request settles", async () => {
  let finish!: (response: unknown) => void;
  state.remove.mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
  open();
  const button = await screen.findByRole("button", { name: "Desbloquear" });
  fireEvent.click(button);
  expect(button).toBeDisabled();
  fireEvent.click(button);
  expect(state.remove).toHaveBeenCalledTimes(1);

  await act(async () => finish({ error: new Error("Rejeitado"), status: 403 }));
  expect(button).toBeEnabled();
  expect(screen.getByText("Bruno QA")).toBeInTheDocument();
});

it("hides blocked listings across cached surfaces and cancels an older refresh", async () => {
  const client = new QueryClient();
  const blocked = { id: "blocked-item", user_id: "blocked" };
  const allowed = { id: "allowed-item", user_id: "allowed" };
  const feed = ["explore-items", "viewer", { categories: ["Eletrônicos"] }];
  const saved = ["my-favorites", "viewer"];
  const otherSession = ["my-favorites", "other-viewer"];
  const focused = ["explore-focused-item", blocked.id, "viewer", "visit"];
  client.setQueryData(feed, { items: [blocked, allowed], has_more: true });
  client.setQueryData(saved, [blocked, allowed]);
  client.setQueryData(otherSession, [blocked]);
  client.setQueryData(focused, blocked);
  let finish!: (items: typeof blocked[]) => void;
  const pending = client.fetchQuery({
    queryKey: saved,
    queryFn: () => new Promise<typeof blocked[]>(resolve => { finish = resolve; }),
  }).catch(() => undefined);
  expect(client.isFetching({ queryKey: saved })).toBe(1);

  await hideBlockedListings(client, "viewer", "blocked");
  finish([blocked, allowed]);
  await pending;

  expect(client.getQueryData(feed)).toEqual({ items: [allowed], has_more: true });
  expect(client.getQueryData(saved)).toEqual([allowed]);
  expect(client.getQueryData(focused)).toBeNull();
  expect(client.getQueryData(otherSession)).toEqual([blocked]);
  for (const query of [feed, saved, focused]) expect(client.getQueryState(query)?.isInvalidated).toBe(true);
  client.clear();
});
