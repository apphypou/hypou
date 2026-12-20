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
let capturedVideo:HTMLVideoElement;
beforeEach(()=>{
 vi.clearAllMocks();state.files.clear();state.rows=[];state.writeError=null;state.readbackError=null;state.removeError=null;state.commitBeforeError=false;state.thumbnail=true;state.imageUpload.mockReset().mockResolvedValue({error:null});vi.useFakeTimers();
 vi.spyOn(URL,'createObjectURL').mockReturnValue('blob:video');vi.spyOn(URL,'revokeObjectURL').mockImplementation(()=>{});
 const create=document.createElement.bind(document);
 vi.spyOn(document,'createElement').mockImplementation(((tag:string,options?:ElementCreationOptions)=>{const el=create(tag,options);if(tag==='video'){capturedVideo=el as HTMLVideoElement;Object.defineProperty(el,'currentTime',{set:()=>queueMicrotask(()=>el.dispatchEvent(new Event('seeked')))});queueMicrotask(()=>el.dispatchEvent(new Event('loadedmetadata')));}return el;}) as typeof document.createElement);
 vi.spyOn(HTMLCanvasElement.prototype,'getContext').mockReturnValue({drawImage:vi.fn()} as unknown as CanvasRenderingContext2D);
 vi.spyOn(HTMLCanvasElement.prototype,'toBlob').mockImplementation(callback=>callback(new Blob(['thumb'],{type:'image/jpeg'})));
});
afterEach(()=>{vi.useRealTimers();vi.restoreAllMocks();});

it('waits for frame data before capturing instead of treating metadata as a decoded image',async()=>{
 const pending=send('fallback');await vi.advanceTimersByTimeAsync(0);expect(state.rows).toHaveLength(0);
 capturedVideo.dispatchEvent(new Event('loadeddata'));await vi.advanceTimersByTimeAsync(0);await pending;
 expect(state.rows[0].thumbnail_url).toContain('/thumb_');expect(state.files.size).toBe(2);
});
