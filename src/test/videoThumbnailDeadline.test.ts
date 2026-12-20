import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import {uploadVideo} from '@/services/videoService';
const state=vi.hoisted(()=>({files:new Map<string,Blob>(),rows:[] as any[],writeError:null as Error|null,readbackError:null as Error|null,removeError:null as Error|null,commitBeforeError:false,thumbnail:true,imageUpload:vi.fn()}));
vi.mock('@/lib/fileValidation', async (original) => ({ ...await original<object>(), verifyVideoDecoding: async () => {} }));
vi.mock('@/lib/mediaDiagnostics',()=>({describeMediaFile:()=>({}),logMediaDiagnostic:vi.fn(),logMediaError:vi.fn()}));
vi.mock('@/services/itemMediaService',()=>({canonicalItemMediaUrl:(url:string)=>url,storedItemMediaUrl:(bucket:string,path:string)=>`http://127.0.0.1:55531/functions/v1/item-media/${bucket}/${path}`,previewItemMedia:async(url:string)=>url}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{
 storage:{from:(bucket:string)=>({upload:async(path:string,file:Blob)=>{const result=bucket==='item-images'?await state.imageUpload():{error:null};state.files.set(bucket+'/'+path,file);return result;},remove:async(paths:string[])=>{if(!state.removeError)paths.forEach(path=>state.files.delete(bucket+'/'+path));return{error:state.removeError};}})},
 from:()=>({
  upsert:(row:object)=>({select:()=>({abortSignal:()=>({single:async()=>{if(!state.writeError||state.commitBeforeError)state.rows=[{id:'video',...row}];return{data:state.writeError?null:state.rows[0],error:state.writeError,status:400};}})})}),
  select:()=>{const filters:Record<string,unknown>={};const q={eq:(key:string,value:unknown)=>{filters[key]=value;return q;},abortSignal:()=>q,maybeSingle:async()=>({data:state.rows.find(row=>Object.entries(filters).every(([key,value])=>row[key]===value))??null,error:state.readbackError})};return q;},
 }),
}}));
const owner='00000000-0000-4000-8000-000000000001',item='00000000-0000-4000-8000-000000000002';
const send=(fallback?:string)=>uploadVideo(owner,item,new File(['video'],'clip.mp4',{type:'video/mp4'}),fallback);
beforeEach(()=>{
 vi.clearAllMocks();state.files.clear();state.rows=[];state.writeError=null;state.readbackError=null;state.removeError=null;state.commitBeforeError=false;state.thumbnail=true;state.imageUpload.mockReset().mockResolvedValue({error:null});vi.useFakeTimers();
 vi.spyOn(URL,'createObjectURL').mockReturnValue('blob:video');vi.spyOn(URL,'revokeObjectURL').mockImplementation(()=>{});
 const create=document.createElement.bind(document);
 vi.spyOn(document,'createElement').mockImplementation(((tag:string,options?:ElementCreationOptions)=>{const el=create(tag,options);if(tag==='video')queueMicrotask(()=>el.dispatchEvent(new Event(state.thumbnail?'seeked':'error')));return el;}) as typeof document.createElement);
 vi.spyOn(HTMLCanvasElement.prototype,'getContext').mockReturnValue({drawImage:vi.fn()} as unknown as CanvasRenderingContext2D);
 vi.spyOn(HTMLCanvasElement.prototype,'toBlob').mockImplementation(callback=>callback(new Blob(['thumb'],{type:'image/jpeg'})));
});
afterEach(()=>{vi.useRealTimers();vi.restoreAllMocks();});

it('keeps an on-time thumbnail linked to its saved video',async()=>{
 const pending=send('fallback');await vi.advanceTimersByTimeAsync(0);await pending;expect(state.files.size).toBe(2);expect(state.rows[0].thumbnail_url).toContain('/item-images/');
});
it('removes a thumbnail uploaded after the deadline while preserving the video and fallback',async()=>{
 let release!:(v:unknown)=>void;state.imageUpload.mockReturnValue(new Promise(resolve=>{release=resolve}));const pending=send('fallback');await vi.advanceTimersByTimeAsync(0);expect(state.imageUpload).toHaveBeenCalledTimes(1);
 await vi.advanceTimersByTimeAsync(5000);await pending;expect(state.rows[0].thumbnail_url).toBe('fallback');release({error:null});await vi.advanceTimersByTimeAsync(0);
 expect([...state.files.keys()].filter(k=>k.startsWith('item-images/'))).toEqual([]);expect(state.files.size).toBe(1);expect(state.rows[0].thumbnail_url).toBe('fallback');
});
it('cleans a committed thumbnail whose upload response reports an error',async()=>{
 state.imageUpload.mockResolvedValue({error:new Error('Lost thumbnail response')});const pending=send('fallback');await vi.advanceTimersByTimeAsync(0);await pending;
 expect(state.rows[0].thumbnail_url).toBe('fallback');expect(state.files.size).toBe(1);
});
it('does not reject the saved video when late thumbnail cleanup fails',async()=>{
 let release!:(v:unknown)=>void;state.imageUpload.mockReturnValue(new Promise(resolve=>{release=resolve}));state.removeError=new Error('Storage offline');const pending=send('fallback');await vi.advanceTimersByTimeAsync(0);await vi.advanceTimersByTimeAsync(5000);const saved=await pending;
 release({error:null});await vi.advanceTimersByTimeAsync(0);expect(saved.videoId).toBe('video');expect(state.rows[0].thumbnail_url).toBe('fallback');expect(state.files.size).toBe(2);
});
