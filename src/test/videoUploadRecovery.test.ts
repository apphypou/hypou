import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import {deleteVideo,uploadVideo} from '@/services/videoService';
const state=vi.hoisted(()=>({files:new Map<string,Blob>(),rows:[] as any[],writeError:null as Error|null,readbackError:null as Error|null,removeError:null as Error|null,commitBeforeError:false,uploadError:null as Error|null,thumbnail:false,thumbnailUploadError:null as Error|null,writeStatus:400,preview:vi.fn(async(url:string)=>url),replace:vi.fn()}));
vi.mock('@/lib/fileValidation', async (original) => ({ ...await original<object>(), verifyVideoDecoding: async () => {} }));
vi.mock('@/lib/mediaDiagnostics',()=>({describeMediaFile:()=>({}),logMediaDiagnostic:vi.fn(),logMediaError:vi.fn()}));
vi.mock('@/services/itemMediaService',()=>({canonicalItemMediaUrl:(url:string)=>url,storedItemMediaUrl:(bucket:string,path:string)=>`http://127.0.0.1:55531/functions/v1/item-media/${bucket}/${path}`,previewItemMedia:state.preview}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{
 rpc:(name:string,args:unknown)=>({abortSignal:()=>({single:()=>state.replace(name,args)})}),
 storage:{from:(bucket:string)=>({upload:async(path:string,file:Blob)=>{state.files.set(bucket+'/'+path,file);return{error:bucket==="item-images" ? state.thumbnailUploadError : state.uploadError};},exists:async(path:string)=>({data:state.files.has(bucket+'/'+path),error:null}),remove:async(paths:string[])=>{if(!state.removeError)paths.forEach(path=>state.files.delete(bucket+'/'+path));return{error:state.removeError};}})},
 from:()=>({
  delete:()=>{
   const filters:Record<string,unknown>={};
   const query={
    eq:(key:string,value:unknown)=>{filters[key]=value;return query;},
    select:()=>query,
    abortSignal:()=>query,
    maybeSingle:async()=>{
     const row=state.rows.find(record=>Object.entries(filters).every(([key,value])=>record[key]===value));
     if(row)state.rows=state.rows.filter(record=>record!==row);
     return {data:row?{id:row.id}:null,error:null,status:200};
    },
   };
   return query;
  },
  upsert:(row:object)=>({select:()=>({abortSignal:()=>({single:async()=>{if(!state.writeError||state.commitBeforeError)state.rows=[{id:'video',...row}];return{data:state.writeError?null:state.rows[0],error:state.writeError,status:state.writeStatus};}})})}),
  select:()=>{const filters:Record<string,unknown>={};const q={eq:(key:string,value:unknown)=>{filters[key]=value;return q;},abortSignal:()=>q,maybeSingle:async()=>({data:state.rows.find(row=>Object.entries(filters).every(([key,value])=>row[key]===value))??null,error:state.readbackError})};return q;},
 }),
}}));
const owner='00000000-0000-4000-8000-000000000001',item='00000000-0000-4000-8000-000000000002';
const send=(fallback?:string)=>uploadVideo(owner,item,new File(['video'],'clip.mp4',{type:'video/mp4'}),fallback);
beforeEach(()=>{
 vi.clearAllMocks();state.preview.mockReset().mockImplementation(async url=>url);state.files.clear();state.rows=[];state.writeError=null;state.readbackError=null;state.removeError=null;state.commitBeforeError=false;state.uploadError=null;state.thumbnail=false;state.thumbnailUploadError=null;state.writeStatus=400;
 vi.spyOn(URL,'createObjectURL').mockReturnValue('blob:video');vi.spyOn(URL,'revokeObjectURL').mockImplementation(()=>{});
 const create=document.createElement.bind(document);
 vi.spyOn(document,'createElement').mockImplementation(((tag:string,options?:ElementCreationOptions)=>{const el=create(tag,options);if(tag==='video')queueMicrotask(()=>el.dispatchEvent(new Event(state.thumbnail?'seeked':'error')));return el;}) as typeof document.createElement);
 vi.spyOn(HTMLCanvasElement.prototype,'getContext').mockReturnValue({drawImage:vi.fn()} as unknown as CanvasRenderingContext2D);
 vi.spyOn(HTMLCanvasElement.prototype,'toBlob').mockImplementation(callback=>callback(new Blob(['thumb'],{type:'image/jpeg'})));
});
afterEach(()=>vi.restoreAllMocks());
it('removes only the fresh video after a rejected write and preserves the previous video and fallback photo',async()=>{
 state.rows=[{id:'previous',item_id:item,video_url:'old-video',thumbnail_url:'fallback'}];state.files.set('old-video',new Blob(['old']));state.files.set('fallback',new Blob(['photo']));state.writeError=new Error('Write rejected');
 await expect(send('fallback')).rejects.toBe(state.writeError);expect([...state.files.keys()]).toEqual(['old-video','fallback']);expect(state.rows[0].id).toBe('previous');
});
it('removes a generated thumbnail together with the fresh rejected video',async()=>{
 state.thumbnail=true;state.writeError=new Error('Write rejected');await expect(send()).rejects.toBe(state.writeError);expect(state.files.size).toBe(0);expect(state.rows).toHaveLength(0);
});
it('recovers a committed video with a lost response without deleting either saved upload',async()=>{
 state.thumbnail=true;state.writeError=new Error('Lost response');state.commitBeforeError=true;const saved=await send();expect(saved).toEqual({videoId:'video',videoUrl:state.rows[0].video_url});expect(state.files.size).toBe(2);
});
it('keeps uploads when the readback cannot establish whether the write committed',async()=>{
 state.thumbnail=true;state.writeError=new Error('Lost response');state.commitBeforeError=true;state.readbackError=new Error('Read unavailable');await expect(send()).rejects.toBe(state.writeError);expect(state.files.size).toBe(2);expect(state.rows).toHaveLength(1);
});
it('preserves the original failure when rollback storage is unavailable',async()=>{
 state.writeError=new Error('Write rejected');state.removeError=new Error('Storage unavailable');await expect(send()).rejects.toBe(state.writeError);expect(state.files.size).toBe(1);
});
it('keeps the ordinary successful upload and returns its persisted id',async()=>{
 const saved=await send();expect(saved).toEqual({videoId:'video',videoUrl:state.rows[0].video_url});expect(state.files.size).toBe(1);
});

it.each([false,true])('returns the saved video even when preview signing is unavailable (lost response: %s)',async lost=>{
 state.preview.mockRejectedValue(new Error('Preview unavailable'));
 if(lost){state.writeError=new Error('Lost response');state.commitBeforeError=true;}
 await expect(send()).resolves.toMatchObject({videoId:'video',videoUrl:expect.stringContaining('/item-media/item-videos/')});
 expect(state.preview).not.toHaveBeenCalled();
 expect(state.rows).toHaveLength(1);
});

it('preserves the uploaded video when a timed-out write is not yet visible',async()=>{
 state.writeError=new DOMException('Timeout','TimeoutError');state.writeStatus=0;
 await expect(send()).rejects.toBe(state.writeError);
 expect(state.rows).toHaveLength(0);expect(state.files.size).toBe(1);
});

it("links an already stored video after losing the upload receipt", async () => {
 state.uploadError = new Error("Upload receipt lost");
 await expect(send()).resolves.toMatchObject({ videoId: "video" });
 expect(state.files.size).toBe(1);
 expect(state.rows).toHaveLength(1);
});

it("links the generated thumbnail when its upload response is lost", async () => {
 state.thumbnail = true;
 state.thumbnailUploadError = new Error("Thumbnail receipt lost");
 await send();
 expect(state.rows[0].thumbnail_url).toContain("/item-images/");
 expect(state.files.size).toBe(2);
});

it("preserves the original video revision and media paths after an unconfirmed replacement", async () => {
 const file=new File(['video'],'clip.mp4',{type:'video/mp4'});
 const replacement={expectedVideoUrl:"original-video",uploadId:"fixed-attempt"};
 const lostReply=new Error("Response unavailable");
 state.thumbnail=true;
 state.readbackError=new Error("Readback unavailable");
 state.replace.mockReset()
   .mockResolvedValueOnce({data:null,error:lostReply,status:503})
   .mockResolvedValueOnce({data:{id:"video"},error:null,status:200});

 await expect(uploadVideo(owner,item,file,null,undefined,replacement)).rejects.toBe(lostReply);
 await expect(uploadVideo(owner,item,file,null,undefined,replacement)).resolves.toMatchObject({videoId:"video"});

 expect(state.replace).toHaveBeenCalledTimes(2);
 expect(state.replace.mock.calls[0]).toEqual(state.replace.mock.calls[1]);
 expect(state.replace.mock.calls[0]).toEqual(["replace_item_video_if_current",expect.objectContaining({
   p_expected_video_url:"original-video",
   p_video_url:expect.stringContaining("/fixed-attempt.mp4"),
   p_thumbnail_url:expect.stringContaining("/thumb_fixed-attempt.jpg"),
 })]);
 expect(state.files.size).toBe(2);
});

it("reports a replacement conflict without removing the other session's video", async () => {
 state.files.set("other-session",new Blob(["other video"]));
 state.rows=[{id:"video",item_id:item,video_url:"other-session"}];
 state.replace.mockReset().mockResolvedValue({data:null,error:new Error("item_video_changed"),status:400});
 const file=new File(["video"],"clip.mp4",{type:"video/mp4"});
 await expect(uploadVideo(owner,item,file,null,undefined,{expectedVideoUrl:"original-video",uploadId:"stale-attempt"}))
   .rejects.toThrow("O vídeo deste anúncio mudou em outra sessão.");
 expect(state.files.has("other-session")).toBe(true);
 expect(state.rows[0].video_url).toBe("other-session");
});

it("does not delete a replacement that kept the same record ID", async () => {
 state.rows=[{id:"video",video_url:"newer-video"}];
 await expect(deleteVideo("video","old-video")).rejects.toThrow("O vídeo deste anúncio mudou em outra sessão.");
 expect(state.rows).toEqual([{id:"video",video_url:"newer-video"}]);
});

it("accepts removal of the expected video and a retry after it is absent", async () => {
 state.rows=[{id:"video",video_url:"current-video"}];
 await expect(deleteVideo("video","current-video")).resolves.toBeUndefined();
 await expect(deleteVideo("video","current-video")).resolves.toBeUndefined();
 expect(state.rows).toHaveLength(0);
});
