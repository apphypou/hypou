import { beforeEach, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import { sendMessage } from "@/services/messageService";
vi.mock("@/integrations/supabase/client",async()=>({supabase:(await import("./helpers/mockSupabase")).mockSupabaseClient}));
vi.mock("@/services/productAnalyticsService",()=>({trackProductEventSafely:vi.fn()}));
const remove=vi.fn();const url='chat-media-private:chat/sender/photo.jpg';
beforeEach(()=>{vi.clearAllMocks();remove.mockResolvedValue({error:null});mockSupabaseClient.rpc.mockResolvedValue({data:null,error:new Error('lost response')} as any);mockSupabaseClient.storage.from.mockReturnValue({remove,createSignedUrl:async()=>({data:{signedUrl:'blob:signed'},error:null})} as any);});
it('removes an unpublished upload only after a successful independent readback',async()=>{
 mockSupabaseClient.from.mockReturnValue(makeQueryBuilder(null));
 await expect(sendMessage('chat','sender','','image',url)).rejects.toThrow('lost response');
 expect(remove).toHaveBeenCalledWith(['chat/sender/photo.jpg']);
});
it('recovers a committed media message after its response was lost',async()=>{
 mockSupabaseClient.from.mockReturnValue(makeQueryBuilder({id:'committed',message_type:'image',media_url:url}));
 await expect(sendMessage('chat','sender','','image',url)).resolves.toMatchObject({id:'committed',media_url:'blob:signed'});
 expect(remove).not.toHaveBeenCalled();
});
it('preserves bytes when the independent readback is unavailable',async()=>{
 mockSupabaseClient.from.mockReturnValue(makeQueryBuilder(null,new Error('read offline')));
 const log=vi.spyOn(console,'error').mockImplementation(()=>{});
 try {await expect(sendMessage('chat','sender','','image',url)).rejects.toThrow('lost response');expect(remove).not.toHaveBeenCalled();} finally {log.mockRestore();}
});
