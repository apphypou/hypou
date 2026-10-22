import {act,cleanup,renderHook} from '@testing-library/react';
import {beforeEach,afterEach,it,expect,vi} from 'vitest';
const state=vi.hoisted(()=>({read:vi.fn(),status:null as null|((status:string)=>void)}));
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:{id:'me'}})}));
vi.mock('@/integrations/supabase/client',()=>{
 const channel:any={on:()=>channel,subscribe:(callback:any)=>{state.status=callback;return channel;}};
 const query:any={select:()=>query,eq:()=>query,order:()=>query,limit:()=>query,maybeSingle:state.read};
 return {supabase:{from:()=>query,channel:()=>channel,removeChannel:vi.fn()}};
});
import {useIncomingCalls} from '@/hooks/useIncomingCalls';
beforeEach(()=>{vi.useFakeTimers();state.read.mockReset().mockResolvedValue({data:null,error:null});Object.defineProperty(document,'visibilityState',{configurable:true,value:'visible'});});
afterEach(()=>{cleanup();vi.useRealTimers();});
it('does not poll a healthy socket and reconciles push immediately',async()=>{
 renderHook(()=>useIncomingCalls());await act(async()=>{});
 await act(async()=>state.status?.('SUBSCRIBED'));
 const reads=state.read.mock.calls.length;
 await act(async()=>{await vi.advanceTimersByTimeAsync(120_000);});
 expect(state.read).toHaveBeenCalledTimes(reads);
 await act(async()=>window.dispatchEvent(new Event('hypou:incoming-call-push')));
 expect(state.read).toHaveBeenCalledTimes(reads+1);
});
it('backs off during socket failure and stops polling in background',async()=>{
 renderHook(()=>useIncomingCalls());await act(async()=>{});
 await act(async()=>state.status?.('CHANNEL_ERROR'));
 const reads=state.read.mock.calls.length;
 await act(async()=>{await vi.advanceTimersByTimeAsync(9_000);});
 expect(state.read).toHaveBeenCalledTimes(reads+2);
 Object.defineProperty(document,'visibilityState',{configurable:true,value:'hidden'});
 act(()=>document.dispatchEvent(new Event('visibilitychange')));
 await act(async()=>{await vi.advanceTimersByTimeAsync(60_000);});
 expect(state.read).toHaveBeenCalledTimes(reads+2);
});
