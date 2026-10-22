import type { ReactNode } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { useSendMessage } from '@/hooks/useMessages';
const state=vi.hoisted(()=>({user:{id:'alice'},send:vi.fn()}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:state.user})}));
vi.mock('@/services/messageService',()=>({sendMessage:()=>state.send()}));
const message={id:'ack',conversation_id:'private-chat',sender_id:'alice',content:'Private send',message_type:'text',media_url:null,read_at:null,created_at:'2026-10-21T00:00:00Z'};
const empty={pages:[[]],pageParams:[null]};
function mount(){const client=new QueryClient();const wrapper=({children}:{children:ReactNode})=><QueryClientProvider client={client}>{children}</QueryClientProvider>;return{client,...renderHook(()=>useSendMessage('private-chat'),{wrapper})};}
beforeEach(()=>{state.user={id:'alice'};state.send.mockReset();});
it('does not write an old-account send acknowledgement into the active account cache',async()=>{
 let resolve!:(value:typeof message)=>void;state.send.mockReturnValue(new Promise(r=>{resolve=r}));
 const view=mount();view.client.setQueryData(['messages','alice','private-chat'],empty);
 let pending!:Promise<unknown>;act(()=>{pending=view.result.current.mutateAsync({content:message.content});});
 await act(async()=>{await Promise.resolve();});
 act(()=>{view.client.clear();state.user={id:'bob'};});view.rerender();view.client.setQueryData(['messages','bob','private-chat'],empty);
 await act(async()=>{resolve(message);await pending;});
 expect(view.client.getQueryData(['messages','bob','private-chat'])).toEqual(empty);
 expect(view.client.getQueryData(['messages','alice','private-chat'])).toBeUndefined();
});
it('still appends a valid acknowledgement for the current account',async()=>{
 state.send.mockResolvedValue(message);const view=mount();view.client.setQueryData(['messages','alice','private-chat'],empty);
 await act(()=>view.result.current.mutateAsync({content:message.content}));
 expect(view.client.getQueryData(['messages','alice','private-chat'])).toEqual({pages:[[message]],pageParams:[null]});
});
