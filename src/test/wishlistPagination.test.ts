import { beforeEach, expect, it, vi } from "vitest";
import { getWishlistItems } from "@/services/wishlistService";
const state=vi.hoisted(()=>({rows:[] as Array<{id:string;created_at:string;name:string}>,calls:0,failAt:0}));
vi.mock("@/integrations/supabase/client",()=>({supabase:{from:()=>{
 let start=0,limit=1000;const q={select:()=>q,eq:()=>q,order:()=>q,
 limit:(n:number)=>{limit=n;return q;},
 or:(filter:string)=>{const last=filter.match(/id\.lt\.([^)]*)/)!;start=state.rows.findIndex(row=>row.id===last[1])+1;return q;},
 then:(resolve:(v:unknown)=>unknown)=>{state.calls++;return Promise.resolve({data:state.rows.slice(start,start+limit),error:state.calls===state.failAt?new Error('Offline page'):null}).then(resolve);},
 };return q;
}}}));
beforeEach(()=>{state.calls=0;state.failAt=0;state.rows=Array.from({length:1001},(_,n)=>({id:String(1001-n),created_at:'2026-10-21T00:00:00Z',name:'Wish '+n}));});
it('loads beyond the default response cap without duplicates when timestamps tie',async()=>{
 const rows=await getWishlistItems('qa');expect(rows).toHaveLength(1001);expect(new Set(rows.map(row=>row.id)).size).toBe(1001);expect(rows.at(-1)?.id).toBe('1');
});
it('rejects a later-page failure instead of presenting an incomplete successful list',async()=>{
 state.failAt=2;await expect(getWishlistItems('qa')).rejects.toThrow('Offline page');
});
it('stops after an empty list',async()=>{
 state.rows=[];expect(await getWishlistItems('qa')).toEqual([]);expect(state.calls).toBe(1);
});
