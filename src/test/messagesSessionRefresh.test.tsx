import type {ReactNode} from 'react';
import {QueryClient,QueryClientProvider} from '@tanstack/react-query';
import {act,cleanup,renderHook,waitFor} from '@testing-library/react';
import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import {useMessages} from '@/hooks/useMessages';
const state=vi.hoisted(()=>({user:{id:'me'},page:vi.fn(),sign:vi.fn(),listener:null as null|((payload:any)=>Promise<void>),cursors:[] as string[]}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:state.user})}));
vi.mock('@/services/productAnalyticsService',()=>({trackProductEventSafely:()=>{}}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{
 from:()=>{const q={select:()=>q,eq:()=>q,neq:()=>q,is:()=>q,order:()=>q,limit:()=>q,abortSignal:()=>q,or:(cursor:string)=>{state.cursors.push(cursor);return q;},update:()=>Promise.resolve({error:null}),then:(resolve:(v:unknown)=>unknown)=>state.page().then(resolve)};return {...q,update:()=>({eq:()=>({neq:()=>({is:async()=>({error:null})})})})};},
 channel:()=>{const q={on:(_event:string,_filter:unknown,fn:any)=>{state.listener=fn;return q;},subscribe:()=>q};return q;},removeChannel:vi.fn(),
 storage:{from:()=>({createSignedUrl:()=>state.sign()})},
}}));
const row=(n:number,extra={})=>({id:`00000000-0000-4000-8000-${String(n).padStart(12,'0')}`,conversation_id:'chat',sender_id:'me',content:'Message '+n,message_type:'text',media_url:null,read_at:null,created_at:new Date(Date.UTC(2026,9,22)+n*1000).toISOString(),...extra});
function mount(){const client=new QueryClient({defaultOptions:{queries:{retry:false,gcTime:0}}});const wrapper=({children}:{children:ReactNode})=><QueryClientProvider client={client}>{children}</QueryClientProvider>;return{client,...renderHook(()=>useMessages('chat'),{wrapper})};}
const deliver=(message:ReturnType<typeof row>)=>state.listener!({new:message});
beforeEach(()=>{vi.clearAllMocks();state.user={id:'me'};state.listener=null;state.cursors=[];state.page.mockResolvedValue({data:[],error:null});state.sign.mockResolvedValue({data:{signedUrl:'http://127.0.0.1:55531/signed.png'},error:null});});afterEach(cleanup);
it('retains an in-flight image when the same account gets a refreshed user object',async()=>{
 state.page.mockResolvedValue({data:[row(0)],error:null});let resolve!:(value:unknown)=>void;state.sign.mockReturnValueOnce(new Promise(r=>{resolve=r}));const view=mount();await waitFor(()=>expect(view.result.current.data).toHaveLength(1));
 let delayed!:Promise<void>;act(()=>{delayed=deliver(row(1,{message_type:'image',media_url:'chat-media-private:chat/me/image.png'}));});
 await waitFor(()=>expect(state.sign).toHaveBeenCalledTimes(1));act(()=>{state.user={id:'me'};view.rerender();});
 await act(async()=>{resolve({data:{signedUrl:'http://127.0.0.1:55531/signed.png'},error:null});await delayed;});
 await waitFor(()=>expect(view.result.current.data?.map(m=>m.id)).toEqual([row(0).id,row(1).id]));
});
it('still rejects the old account image after a real identity change',async()=>{
 state.page.mockResolvedValue({data:[row(0)],error:null});let resolve!:(value:unknown)=>void;state.sign.mockReturnValueOnce(new Promise(r=>{resolve=r}));const view=mount();await waitFor(()=>expect(view.result.current.data).toHaveLength(1));
 let delayed!:Promise<void>;act(()=>{delayed=deliver(row(1,{message_type:'image',media_url:'chat-media-private:chat/me/image.png'}));});
 await waitFor(()=>expect(state.sign).toHaveBeenCalledTimes(1));state.page.mockResolvedValue({data:[],error:null});act(()=>{state.user={id:'other'};view.rerender();});await waitFor(()=>expect(view.result.current.data).toEqual([]));
 await act(async()=>{resolve({data:{signedUrl:'http://127.0.0.1:55531/signed.png'},error:null});await delayed;});
 expect(view.result.current.data).toEqual([]);expect(view.client.getQueryData(['messages','other','chat'])).toEqual({pages:[[]],pageParams:[null]});
});
