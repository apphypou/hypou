import WebSocket from 'ws';
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {resolve} from 'node:path';
const config=JSON.parse(readFileSync(process.argv[2] || 'narration.json','utf8'));
const output=resolve(process.argv[3] || '../../build/hypou-tutorial/voice');mkdirSync(output,{recursive:true});
if(!process.env.OPENAI_API_KEY)throw new Error('Configure OPENAI_API_KEY no ambiente');
function wav(pcm){const b=Buffer.alloc(44);b.write('RIFF');b.writeUInt32LE(pcm.length+36,4);b.write('WAVEfmt ',8);b.writeUInt32LE(16,16);b.writeUInt16LE(1,20);b.writeUInt16LE(1,22);b.writeUInt32LE(24000,24);b.writeUInt32LE(48000,28);b.writeUInt16LE(2,32);b.writeUInt16LE(16,34);b.write('data',36);b.writeUInt32LE(pcm.length,40);return Buffer.concat([b,pcm]);}
function generate(clip){return new Promise((resolveClip,reject)=>{
const ws=new WebSocket(`wss://api.openai.com/v1/realtime?model=${config.model}`,{headers:{Authorization:`Bearer ${process.env.OPENAI_API_KEY}`}});
const audio=[];let transcript='',model='';const timer=setTimeout(()=>{ws.close();reject(new Error('Audio generation timed out'));},120000);
const send=(v)=>ws.send(JSON.stringify(v));
ws.on('error',(e)=>{clearTimeout(timer);reject(new Error(e.message));});
ws.on('message',(raw)=>{const e=JSON.parse(raw.toString());
if(e.type==='session.created'){model=e.session.model;send({type:'session.update',session:{type:'realtime',model:config.model,output_modalities:['audio'],instructions:config.instructions,audio:{input:{turn_detection:null},output:{voice:config.voice,format:{type:'audio/pcm',rate:24000}}}}});}
if(e.type==='session.updated'){send({type:'conversation.item.create',item:{type:'message',role:'user',content:[{type:'input_text',text:`Leia exatamente, sem introdução: ${clip.text}`}]}});send({type:'response.create',response:{output_modalities:['audio']}});}
if(e.type==='response.output_audio.delta')audio.push(Buffer.from(e.delta,'base64'));
if(e.type==='response.output_audio_transcript.delta')transcript+=e.delta;
if(e.type==='error'){clearTimeout(timer);ws.close();reject(new Error(JSON.stringify(e.error)));}
if(e.type==='response.done'){clearTimeout(timer);ws.close();if(e.response.status!=='completed')return reject(new Error(JSON.stringify(e.response.status_details)));const pcm=Buffer.concat(audio);const data=wav(pcm);if(pcm.length<24000)return reject(new Error('No audio received'));const file=clip.id+'.wav';writeFileSync(resolve(output,file),data);resolveClip({...clip,file,model,status:e.response.status,transcript,seconds:pcm.length/48000,sha256:createHash('sha256').update(data).digest('hex')});}
});});}
const manifest={provider:'OpenAI',model:config.model,voice:config.voice,endpoint:'/v1/realtime',generatedAt:new Date().toISOString(),clips:[]};
for(const clip of config.clips){const result=await generate(clip);manifest.clips.push(result);writeFileSync(resolve(output,'manifest.json'),JSON.stringify(manifest,null,2));console.log(JSON.stringify({id:result.id,model:result.model,seconds:result.seconds,transcript:result.transcript}));}
