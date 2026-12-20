import { act, cleanup, renderHook, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
const state=vi.hoisted(()=>({
  user:{id:"me"} as {id:string}|null,
  handlers:new Map<string,(payload:any)=>void>(),
  profile:vi.fn(),latest:vi.fn(),permissions:vi.fn(),register:vi.fn(),addListener:vi.fn(),navigate:vi.fn(),
  removed:[] as ReturnType<typeof vi.fn>[],
}));
vi.mock("@/hooks/useAuth",()=>({useAuth:()=>({user:state.user})}));
vi.mock("@capacitor/core",()=>({Capacitor:{isNativePlatform:()=>true,getPlatform:()=>"ios"}}));
vi.mock("@capacitor/push-notifications",()=>({PushNotifications:{checkPermissions:state.permissions,addListener:state.addListener,register:state.register}}));
vi.mock("@/lib/androidPush",()=>({ensureAndroidNotificationChannel:async()=>{}}));
vi.mock("@/lib/observability",()=>({createTraceId:()=>"trace",logInfo:vi.fn(),logWarn:vi.fn(),logError:vi.fn()}));
vi.mock("@/integrations/supabase/client",()=>{
  const channel:any={on:(_event:string,filter:any,fn:any)=>(state.handlers.set(filter.event,fn),channel),subscribe:()=>channel};
  const query=(table:string):any=>{const q:any={select:()=>q,eq:()=>q,order:()=>q,limit:()=>q,maybeSingle:()=>table==="public_profiles"?state.profile():state.latest()};return q;};
  return {supabase:{from:query,channel:()=>channel,removeChannel:vi.fn(),rpc:vi.fn()}};
});
import {useIncomingCalls} from "@/hooks/useIncomingCalls";
import {usePushRegistration} from "@/hooks/usePushRegistration";
const deferred=<T,>()=>{let resolve!:(value:T)=>void;const promise=new Promise<T>(r=>resolve=r);return {promise,resolve};};
describe("auditNineFixes async lifecycle",()=>{
  beforeEach(()=>{
    vi.clearAllMocks();state.user={id:"me"};state.handlers.clear();state.removed=[];
    state.latest.mockResolvedValue({data:null});state.profile.mockResolvedValue({data:{display_name:"Caller"}});
    state.permissions.mockResolvedValue({receive:"granted"});state.register.mockResolvedValue(undefined);
    state.addListener.mockImplementation(async()=>{const remove=vi.fn().mockResolvedValue(undefined);state.removed.push(remove);return {remove};});
  });
  afterEach(cleanup);
  it.each(["ended","clear"])("does not resurrect a call after %s while its profile loads",async action=>{
    const pending=deferred<any>();state.profile.mockReturnValue(pending.promise);
    const {result}=renderHook(()=>useIncomingCalls());
    await act(async()=>{});
    act(()=>state.handlers.get("INSERT")?.({new:{id:"call",caller_id:"caller",callee_id:"me",status:"ringing"}}));
    act(()=>action==="ended"?state.handlers.get("UPDATE")?.({new:{id:"call",status:"ended"}}):result.current.clear());
    await act(async()=>pending.resolve({data:{display_name:"Caller"}}));
    expect(result.current.incoming).toBeNull();
  });
  it("discards a delayed ringing query after an ended event",async()=>{
    const pending=deferred<any>();state.latest.mockReturnValue(pending.promise);
    const {result}=renderHook(()=>useIncomingCalls());
    act(()=>state.handlers.get("UPDATE")?.({new:{id:"call",status:"ended"}}));
    await act(async()=>pending.resolve({data:{id:"call",caller_id:"caller",status:"ringing"}}));
    expect(result.current.incoming).toBeNull();expect(state.profile).not.toHaveBeenCalled();
  });
  it("clears the old call after logout",async()=>{
    state.latest.mockResolvedValue({data:{id:"call",caller_id:"caller",status:"ringing"}});
    const {result,rerender}=renderHook(()=>useIncomingCalls());
    await waitFor(()=>expect(result.current.incoming?.id).toBe("call"));
    state.user=null;rerender();
    expect(result.current.incoming).toBeNull();
  });
  it("does not add push listeners after unmount during permissions",async()=>{
    const pending=deferred<any>();state.permissions.mockReturnValue(pending.promise);
    const {unmount}=renderHook(()=>usePushRegistration(state.navigate));
    await waitFor(()=>expect(state.permissions).toHaveBeenCalled());unmount();
    await act(async()=>pending.resolve({receive:"granted"}));
    expect(state.addListener).not.toHaveBeenCalled();expect(state.register).not.toHaveBeenCalled();
  });
  it("removes listeners when unmounted while native registration is pending",async()=>{
    const pending=deferred<void>();state.register.mockReturnValue(pending.promise);
    const {unmount}=renderHook(()=>usePushRegistration(state.navigate));
    await waitFor(()=>expect(state.register).toHaveBeenCalled());unmount();
    await act(async()=>pending.resolve());
    expect(state.removed).toHaveLength(4);state.removed.forEach(remove=>expect(remove).toHaveBeenCalledTimes(1));
  });
  it("removes a listener whose asynchronous creation finishes after unmount",async()=>{
    const pending=deferred<any>();const remove=vi.fn().mockResolvedValue(undefined);
    state.addListener.mockReturnValueOnce(pending.promise);
    const {unmount}=renderHook(()=>usePushRegistration(state.navigate));
    await waitFor(()=>expect(state.addListener).toHaveBeenCalledTimes(1));unmount();
    await act(async()=>pending.resolve({remove}));
    expect(remove).toHaveBeenCalledTimes(1);expect(state.register).not.toHaveBeenCalled();
  });
  it("cleans all listeners when native registration fails",async()=>{
    state.register.mockRejectedValue(new Error("native failure"));
    renderHook(()=>usePushRegistration(state.navigate));
    await waitFor(()=>expect(state.removed).toHaveLength(4));
    await waitFor(()=>state.removed.forEach(remove=>expect(remove).toHaveBeenCalledTimes(1)));
  });
  it("uses the current router without restarting push registration on navigation", async () => {
    const nextNavigate = vi.fn();
    const view = renderHook(navigate => usePushRegistration(navigate), { initialProps: state.navigate });
    await waitFor(() => expect(state.register).toHaveBeenCalledOnce());
    const onTap = state.addListener.mock.calls.find(([event]) => event === "pushNotificationActionPerformed")?.[1];
    expect(onTap).toBeTypeOf("function");
    view.rerender(nextNavigate);
    const action = { notification: { data: { type: "message", conversation_id: "chat-qa" } } };
    act(() => onTap(action));
    expect(nextNavigate).toHaveBeenCalledWith("/chat/chat-qa");
    expect(state.navigate).not.toHaveBeenCalled();
    expect(state.register).toHaveBeenCalledOnce();

    const currentUrl = window.location.href;
    window.history.replaceState(null, "", "/chat/chat-qa");
    try {
      act(() => onTap(action));
      expect(nextNavigate).toHaveBeenCalledOnce();
      view.unmount();
      act(() => onTap({ notification: { data: { type: "proposal", match_id: "trade-qa" } } }));
      expect(nextNavigate).toHaveBeenCalledOnce();
    } finally {
      window.history.replaceState(null, "", currentUrl);
    }
  });
});
