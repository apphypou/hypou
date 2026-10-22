import { act, cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import App from "@/App";
import { useAuth } from "@/hooks/useAuth";
import { useMessages } from "@/hooks/useMessages";
const state=vi.hoisted(()=>({userId:'alice',listeners:new Set<(event:string,session:any)=>void>(),reads:vi.fn()}));
vi.mock('@capacitor/core',()=>({Capacitor:{isNativePlatform:()=>false}}));
vi.mock('@/lib/domainRouting',()=>({isMarketingRoute:()=>false}));
vi.mock('@/hooks/useAppLifecycleSync',()=>({useAppLifecycleSync:()=>{}}));
vi.mock('@/hooks/useGlobalRealtimeAlerts',()=>({useGlobalRealtimeAlerts:()=>{}}));
vi.mock('@/hooks/usePushRegistration',()=>({usePushRegistration:()=>{}}));
vi.mock('@/components/AuthRedirectHandler',()=>({default:()=>null}));
vi.mock('@/components/IncomingCallSheet',()=>({default:()=>null}));
vi.mock('@/components/PendingTradeConfirmationDialog',()=>({default:()=>null}));
vi.mock('@/routes/MarketingRoutes',()=>({default:()=>null}));
vi.mock('@/routes/ProductRoutes',()=>({default:()=> <Probe/>}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{auth:{
 getSession:async()=>({data:{session:{user:{id:state.userId}}},error:null}),
 onAuthStateChange:(fn:(event:string,session:any)=>void)=>{state.listeners.add(fn);queueMicrotask(()=>fn('INITIAL_SESSION',{user:{id:state.userId}}));return{data:{subscription:{unsubscribe:()=>state.listeners.delete(fn)}}};},
}}}));
vi.mock('@/services/messageService',()=>({CHAT_MESSAGE_PAGE_SIZE:50,CONVERSATION_PAGE_SIZE:30,
 getMessages:()=>state.reads(state.userId),markMessagesAsRead:async()=>{},subscribeToMessages:()=>()=>{},
}));
function Probe(){const {user}=useAuth();const messages=useMessages('alice-private-chat');return <><span>{user?.id??'guest'}</span>{user&&messages.data?.map(m=><p key={m.id}>{m.content}</p>)}</>}
const emit=(id:string|null)=>act(()=>{state.userId=id??'';state.listeners.forEach(fn=>fn(id?'SIGNED_IN':'SIGNED_OUT',id?{user:{id}}:null));});
beforeEach(()=>{state.userId='alice';state.listeners.clear();state.reads.mockReset().mockImplementation(async(id)=>{
 if(id!=='alice')throw Error('Forbidden private conversation');return[{id:'message',content:'Alice private text',created_at:'2026-10-21T00:00:00Z'}];
});});
afterEach(()=>{window.dispatchEvent(new Event('hypou:signed-out'));cleanup();});
it('does not display a previous account private cached chat on direct account replacement',async()=>{
 render(<App/>);await screen.findByText('Alice private text');emit('bob');await screen.findByText('bob');
 expect(screen.queryByText('Alice private text')).not.toBeInTheDocument();
});
it('clears cached private data after an SDK sign-out rather than only the Settings action',async()=>{
 render(<App/>);await screen.findByText('Alice private text');emit(null);await screen.findByText('guest');emit('bob');await screen.findByText('bob');
 expect(screen.queryByText('Alice private text')).not.toBeInTheDocument();
});
it('does not discard the current account cache on a same-user token refresh',async()=>{
 render(<App/>);await screen.findByText('Alice private text');const reads=state.reads.mock.calls.length;
 act(()=>state.listeners.forEach(fn=>fn('TOKEN_REFRESHED',{user:{id:'alice'}})));
 await waitFor(()=>expect(screen.getByText('Alice private text')).toBeInTheDocument());expect(state.reads).toHaveBeenCalledTimes(reads);
});
