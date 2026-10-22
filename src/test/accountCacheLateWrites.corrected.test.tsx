import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import App from "@/App";
import { useAuth } from "@/hooks/useAuth";
import { useSendMessage, useMessages } from "@/hooks/useMessages";
const state=vi.hoisted(()=>({userId:'alice',listeners:new Set<(event:string,session:any)=>void>(),reads:vi.fn(),send:vi.fn(),callbacks:[] as Array<(message:any)=>void>}));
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
 getMessages:()=>state.reads(state.userId),markMessagesAsRead:async()=>{},sendMessage:()=>state.send(),subscribeToMessages:(_id:string,fn:(message:any)=>void)=>{state.callbacks.push(fn);return()=>{};},
}));
function Probe(){const {user}=useAuth();const messages=useMessages('alice-private-chat');const send=useSendMessage('alice-private-chat');return <><button onClick={()=>send.mutate({content:'Late private text'})}>Send</button><span>{user?.id??'guest'}</span>{user&&messages.data?.map(m=><p key={m.id}>{m.content}</p>)}</>}
const emit=(id:string|null)=>act(()=>{state.userId=id??'';state.listeners.forEach(fn=>fn(id?'SIGNED_IN':'SIGNED_OUT',id?{user:{id}}:null));});
beforeEach(()=>{state.userId='alice';state.listeners.clear();state.callbacks=[];state.send.mockReset();state.reads.mockReset().mockImplementation(async(id)=>{
 if(id!=='alice')throw Error('Forbidden private conversation');return[{id:'message',content:'Alice private text',created_at:'2026-10-21T00:00:00Z'}];
});});
afterEach(()=>{window.dispatchEvent(new Event('hypou:signed-out'));cleanup();});
it('does not restore old private messages when a realtime callback resolves after account replacement',async()=>{
 render(<App/>);await screen.findByText('Alice private text');const late=state.callbacks.at(-1)!;emit('bob');await screen.findByText('bob');
 act(()=>late({id:'late',content:'Late private text',created_at:'2026-10-21T00:00:00Z'}));
 await act(async()=>{await new Promise(resolve=>setTimeout(resolve,20));});
 expect(screen.queryByText('Late private text')).not.toBeInTheDocument();
});
it('does not insert a late send response from the previous account into the next account chat',async()=>{
 let resolve!:(value:unknown)=>void;state.send.mockReturnValue(new Promise(r=>{resolve=r}));
 render(<App/>);await screen.findByText('Alice private text');fireEvent.click(screen.getByRole('button',{name:'Send'}));
 await waitFor(()=>expect(state.send).toHaveBeenCalledTimes(1));emit('bob');await screen.findByText('bob');
 await act(async()=>resolve({id:'late-send',content:'Late private text',created_at:'2026-10-21T00:00:00Z'}));
 await act(async()=>{await new Promise(resolve=>setTimeout(resolve,20));});
 expect(screen.queryByText('Late private text')).not.toBeInTheDocument();
});
