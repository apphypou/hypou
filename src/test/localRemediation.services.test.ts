import { beforeEach, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import { getFavoriteItemIds, getFavorites } from "@/services/favoriteService";
import { updateProfile } from "@/services/profileService";
import { firstGrapheme } from "@/lib/profileText";
vi.mock("@/integrations/supabase/client", async () => ({supabase:(await import("./helpers/mockSupabase")).mockSupabaseClient}));
vi.mock("@/services/productAnalyticsService",()=>({trackProductEventSafely:vi.fn()}));
beforeEach(()=>vi.clearAllMocks());
it("loads more than the server's 1000 favorites and fails on a late page error",async()=>{
 let page=0;
 mockSupabaseClient.from.mockImplementation(()=>makeQueryBuilder(Array.from({length:page++<2?500:1},(_,i)=>({item_id:`${page}-${i}`}))));
 expect(await getFavoriteItemIds("viewer")).toHaveLength(1001);
 page=0;
 mockSupabaseClient.from.mockImplementation(()=>page++===0?makeQueryBuilder(Array.from({length:500},(_,i)=>({item_id:String(i)}))):makeQueryBuilder(null,new Error("offline page 2")));
 await expect(getFavoriteItemIds("viewer")).rejects.toThrow("offline page 2");
});
it("paginates complete favorite cards and omits hidden owners",async()=>{
 let page=0;
 mockSupabaseClient.from.mockImplementation(table=>table==='favorites'?makeQueryBuilder(Array.from({length:page++===0?500:1},(_,i)=>({id:`${page}-${i}`,created_at:'2026-10-22',items:{id:`${page}-${i}`,user_id:i===0?'hidden':'visible'}}))):makeQueryBuilder([{user_id:'visible',display_name:'Pessoa'}]));
 const rows=await getFavorites('viewer');expect(rows).toHaveLength(499);expect(rows.every(r=>r.user_id==='visible')).toBe(true);
});
it("rejects invalid profile text before writing and keeps a full emoji grapheme",async()=>{
 await expect(updateProfile('viewer',{display_name:'  '})).rejects.toThrow('nome');
 await expect(updateProfile('viewer',{bio:'x'.repeat(501)})).rejects.toThrow('bio');
 expect(mockSupabaseClient.from).not.toHaveBeenCalled();
 expect(firstGrapheme('👩🏽‍🚀 Nome')).toBe('👩🏽‍🚀');
});

it("hydrates every owner when saved items span more than 1000 profiles",async()=>{
 let page=0;const batches: string[][]=[];
 mockSupabaseClient.from.mockImplementation(table=>{
  if(table==='favorites') { const start=page++*500;return makeQueryBuilder(Array.from({length:start<1000?500:1},(_,n)=>({id:String(start+n),created_at:'2026-10-22',items:{id:String(start+n),user_id:`owner-${start+n}`}}))); }
  const query=makeQueryBuilder([]);query.in=(_column:string,ids:string[])=>{batches.push(ids);return makeQueryBuilder(ids.map(user_id=>({user_id,display_name:user_id})));};return query;
 });
 const rows=await getFavorites('viewer');expect(rows).toHaveLength(1001);expect(rows.at(-1)?.profiles.user_id).toBe('owner-1000');expect(batches).toHaveLength(11);expect(batches.every(ids=>ids.length<=100)).toBe(true);
});

it("applies one deadline to the paginated saved IDs used by Explore", async () => {
  const first = makeQueryBuilder(Array.from({ length: 500 }, (_, i) => ({ item_id: String(i) })));
  const second = makeQueryBuilder([{ item_id: "last" }]);
  mockSupabaseClient.from.mockReturnValueOnce(first).mockReturnValueOnce(second);

  await expect(getFavoriteItemIds("viewer")).resolves.toHaveLength(501);
  const signal = first.abortSignal.mock.calls[0]?.[0];
  expect(signal).toBeInstanceOf(AbortSignal);
  expect(second.abortSignal).toHaveBeenCalledWith(signal);
});
