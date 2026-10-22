import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import {uploadVideo} from '@/services/videoService';
const state=vi.hoisted(()=>({files:new Map<string,Blob>(),rows:[] as any[],writeError:null as Error|null,readbackError:null as Error|null,removeError:null as Error|null,commitBeforeError:false,thumbnail:false}));
vi.mock('@/lib/mediaDiagnostics',()=>({describeMediaFile:()=>({}),logMediaDiagnostic:vi.fn(),logMediaError:vi.fn()}));
vi.mock('@/services/itemMediaService',()=>({canonicalItemMediaUrl:(url:string)=>url,storedItemMediaUrl:(bucket:string,path:string)=>`http://127.0.0.1:55531/functions/v1/item-media/${bucket}/${path}`,previewItemMedia:async(url:string)=>url}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{
 storage:{from:(bucket:string)=>({upload:async(path:string,file:Blob)=>{state.files.set(bucket+'/'+path,file);return{error:null};},remove:async(paths:string[])=>{if(!state.removeError)paths.forEach(path=>state.files.delete(bucket+'/'+path));return{error:state.removeError};}})},
 from:()=>({
  upsert:(row:object)=>({select:()=>({single:async()=>{if(!state.writeError||state.commitBeforeError)state.rows=[{id:'video',...row}];return{data:state.writeError?null:state.rows[0],error:state.writeError};}})}),
  select:()=>{const filters:Record<string,unknown>={};const q={eq:(key:string,value:unknown)=>{filters[key]=value;return q;},maybeSingle:async()=>({data:state.rows.find(row=>Object.entries(filters).every(([key,value])=>row[key]===value))??null,error:state.readbackError})};return q;},
 }),
}}));
const owner='00000000-0000-4000-8000-000000000001',item='00000000-0000-4000-8000-000000000002';
const send=(fallback?:string)=>uploadVideo(owner,item,new File(['video'],'clip.mp4',{type:'video/mp4'}),fallback);
beforeEach(()=>{
 vi.clearAllMocks();state.files.clear();state.rows=[];state.writeError=null;state.readbackError=null;state.removeError=null;state.commitBeforeError=false;state.thumbnail=false;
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
