import { beforeEach, describe, expect, it, vi } from "vitest";
const state = vi.hoisted(() => ({ rpc: vi.fn(), or: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => {
  const query: any = { select:()=>query, eq:()=>query, gt:()=>query, neq:()=>query, order:()=>query,
    or:(value:string)=>(state.or(value),query), range:async()=>({data:[],error:null}) };
  return {supabase:{from:()=>query,rpc:(...args:unknown[])=>({abortSignal:()=>state.rpc(...args)})}};
});
vi.mock("@/services/reportService", () => ({getBlockedUserIds:async()=>[]}));
vi.mock("@/services/productAnalyticsService", () => ({trackProductEventSafely:()=>{}}));
import { searchItems } from "@/services/searchService";
import { saveUserCategories } from "@/services/profileService";
describe("auditNineFixes services", () => {
  beforeEach(()=>vi.clearAllMocks());
  it.each(["mesa, cadeira", 'iPhone "novo"', "cabo\\adaptador", "mesa (nova)"])("quotes PostgREST term: %s", async term=>{
    await searchItems("me",{query:term});
    const quoted=JSON.stringify(`%${term.replace(/[\\%_]/g, "\\$&")}%`);
    expect(state.or).toHaveBeenCalledWith(`name.ilike.${quoted},description.ilike.${quoted},location.ilike.${quoted},category.ilike.${quoted}`);
  });
  it("reports replacement errors, including clearing all interests", async()=>{
    state.rpc.mockResolvedValue({error:new Error("network unavailable")});
    await expect(saveUserCategories("me",[])).rejects.toThrow("network unavailable");
    expect(state.rpc).toHaveBeenCalledWith("replace_user_categories",{p_user_id:"me",p_categories:[]});
  });
});
