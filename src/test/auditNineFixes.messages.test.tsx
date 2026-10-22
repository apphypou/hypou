import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
const state=vi.hoisted(()=>({listener:null as null|((message:any)=>void),getMessages:vi.fn()}));
vi.mock("@/hooks/useAuth",()=>({useAuth:()=>({user:{id:"me"}})}));
vi.mock("@/services/messageService",()=>({
  CHAT_MESSAGE_PAGE_SIZE:50,getMessages:state.getMessages,markMessagesAsRead:async()=>{},
  subscribeToMessages:(_id:string,fn:any)=>(state.listener=fn,()=>{}),
}));
import {useMessages} from "@/hooks/useMessages";
it("auditNineFixes keeps older messages reachable after a realtime append",async()=>{
  const page=Array.from({length:50},(_,i)=>({id:String(i),created_at:new Date(1000+i).toISOString(),sender_id:"me",message_type:"text"}));
  state.getMessages.mockResolvedValueOnce(page).mockResolvedValueOnce([{id:"older",created_at:new Date(500).toISOString(),sender_id:"me",message_type:"text"}]);
  const client=new QueryClient({defaultOptions:{queries:{retry:false}}});
  const wrapper=({children}:{children:ReactNode})=><QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const {result,unmount}=renderHook(()=>useMessages("chat"),{wrapper});
  await waitFor(()=>expect(result.current.data).toHaveLength(50));
  act(()=>state.listener?.({id:"new",created_at:new Date(2000).toISOString(),sender_id:"me",message_type:"text"}));
  await waitFor(()=>expect(result.current.data).toHaveLength(51));
  expect(result.current.hasNextPage).toBe(true);
  await act(async()=>{await result.current.fetchNextPage();});
  expect(state.getMessages).toHaveBeenLastCalledWith("chat",{id:page[0].id,created_at:page[0].created_at});
  await waitFor(()=>expect(result.current.data?.[0].id).toBe("older"));
  unmount();client.clear();
});
