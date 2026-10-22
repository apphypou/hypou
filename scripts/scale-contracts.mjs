import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {createHash,createHmac} from 'node:crypto';
import {createClient} from '@supabase/supabase-js';
import {ensureMobileNode} from './mobile-node.mjs';
import {deleteUserData} from '../supabase/functions/delete-account/cleanup.ts';
ensureMobileNode();
const config=JSON.parse(execFileSync('supabase',['status','--workdir','/tmp/hypou-scale-local','--output','json'],{encoding:'utf8',stdio:['ignore','pipe','ignore']}));
assert.ok(['127.0.0.1','localhost'].includes(new URL(config.API_URL).hostname),'Local API only');
const uuid=n=>{const h=createHash('md5').update(`scale-user-${n}`).digest('hex');return `${h.slice(0,8)}-${h.slice(8,12)}-${h.slice(12,16)}-${h.slice(16,20)}-${h.slice(20)}`;};
const client=n=>{
 const encode=x=>Buffer.from(JSON.stringify(x)).toString('base64url');
 const input=`${encode({alg:'HS256',typ:'JWT'})}.${encode({sub:uuid(n),role:'authenticated',aal:'aal1',aud:'authenticated',exp:Math.floor(Date.now()/1000)+600})}`;
 const token=`${input}.${createHmac('sha256',config.JWT_SECRET).update(input).digest('base64url')}`;
 return createClient(config.API_URL,config.ANON_KEY,{global:{headers:{Authorization:`Bearer ${token}`}},auth:{persistSession:false,autoRefreshToken:false}});
};
const admin=createClient(config.API_URL,config.SERVICE_ROLE_KEY,{auth:{persistSession:false,autoRefreshToken:false}});
const buyer=client(1),seller=client(2),stranger=client(3);
const itemIds=[];let matchId;let mediaPath;
try{
 for(const user of [1,2,3]){
  const {data,error}=await admin.from('items').insert({user_id:uuid(user),name:'Contrato local',category:'Eletrônicos',market_value:10000,status:'active'}).select('id').single();
  assert.equal(error,null);itemIds.push(data.id);
 }
 const password=crypto.randomUUID()+"aA1!";
 const email=`contract-${crypto.randomUUID()}@example.invalid`;
 const created=await admin.auth.admin.createUser({email,password,email_confirm:true});assert.equal(created.error,null);
 try {
  const authClient=createClient(config.API_URL,config.ANON_KEY,{auth:{persistSession:false,autoRefreshToken:false}});
  const login=await authClient.auth.signInWithPassword({email,password});assert.equal(login.error,null);assert.ok(login.data.session);
  assert.equal((await authClient.auth.getUser()).data.user.id,created.data.user.id);
  assert.equal((await admin.from('user_roles').insert({user_id:created.data.user.id,role:'admin'})).error,null);
  assert.equal((await authClient.rpc('has_role',{_user_id:created.data.user.id,_role:'admin'})).data,false);
  const enrollment=await authClient.auth.mfa.enroll({factorType:'totp',friendlyName:'Contrato local'});assert.equal(enrollment.error,null);
  const alphabet='ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  const bits=[...enrollment.data.totp.secret.replace(/=/g,'')].map(c=>alphabet.indexOf(c).toString(2).padStart(5,'0')).join('');
  const key=Buffer.from(bits.match(/.{8}/g).map(b=>parseInt(b,2)));
  const counter=Buffer.alloc(8);counter.writeBigUInt64BE(BigInt(Math.floor(Date.now()/30000)));
  const digest=createHmac('sha1',key).update(counter).digest();const offset=digest.at(-1)&15;
  const code=((digest.readUInt32BE(offset)&0x7fffffff)%1000000).toString().padStart(6,'0');
  const mfa=await authClient.auth.mfa.challengeAndVerify({factorId:enrollment.data.id,code});assert.equal(mfa.error,null);
  assert.equal((await authClient.rpc('has_role',{_user_id:created.data.user.id,_role:'admin'})).data,true);
  const demote=await admin.rpc('set_staff_role',{p_actor:created.data.user.id,p_user:created.data.user.id,p_role:'user'});
  assert.ok(demote.error,'Self-demotion of the only administrator must fail');
  assert.ok((await authClient.rpc('set_staff_role',{p_actor:created.data.user.id,p_user:uuid(1),p_role:'admin'})).error,'Client cannot invoke service-only role mutation');

  assert.equal((await authClient.auth.signOut()).error,null);
 } finally {await deleteUserData(admin,created.data.user.id);}
 const forged=await buyer.from('matches').insert({user_a_id:uuid(1),user_b_id:uuid(2),item_a_id:itemIds[2],item_b_id:itemIds[1],status:'completed',confirmed_by_a:true,confirmed_by_b:true});
 assert.ok(forged.error,'Direct fabricated match must fail');
 const proposal=await buyer.rpc('create_proposal',{p_my_item_ids:[itemIds[0]],p_their_item_id:itemIds[1],p_cash_amount_cents:0});
 assert.equal(proposal.error,null);matchId=proposal.data;
 const saved=await admin.from('matches').select('status,confirmed_by_a,confirmed_by_b').eq('id',matchId).single();
 assert.deepEqual(saved.data,{status:'proposal',confirmed_by_a:false,confirmed_by_b:false});
 assert.ok((await buyer.from('match_items').insert({match_id:matchId,user_id:uuid(1),item_id:itemIds[2],side:'a'})).error);
 assert.equal((await seller.rpc('accept_match',{p_match_id:matchId})).error,null);
 const conv=await admin.from('conversations').select('id').eq('match_id',matchId).single();assert.equal(conv.error,null);
 const png=Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl6lXsAAAAASUVORK5CYII=','base64');
 mediaPath=`${conv.data.id}/${uuid(1)}/${crypto.randomUUID()}.png`;
 assert.equal((await buyer.storage.from('chat-media-private').upload(mediaPath,png,{contentType:'image/png'})).error,null);
 assert.equal((await buyer.rpc('send_message',{p_conversation_id:conv.data.id,p_content:'Anexo do contrato local',p_message_type:'image',p_media_url:'chat-media-private:'+mediaPath})).error,null);
 const downloaded=await seller.storage.from('chat-media-private').download(mediaPath);assert.equal(downloaded.error,null);
 assert.deepEqual(Buffer.from(await downloaded.data.arrayBuffer()),png,'Participant reads the original private media bytes');
 assert.ok((await stranger.storage.from('chat-media-private').download(mediaPath)).error,'Outsider cannot read private media');
 assert.ok((await stranger.storage.from('chat-media-private').createSignedUrl(mediaPath,60)).error,'Outsider cannot mint private media links');
 assert.ok((await stranger.storage.from('chat-media-private').upload(`${conv.data.id}/${uuid(3)}/forged.png`,png,{contentType:'image/png'})).error,'Outsider cannot upload into another conversation');
 assert.ok((await buyer.storage.from('chat-media-private').upload(`${conv.data.id}/${uuid(2)}/forged.png`,png,{contentType:'image/png'})).error,'Participant cannot impersonate the other media owner');
 assert.ok((await buyer.storage.from('chat-media').upload(`${uuid(1)}/legacy.png`,png,{contentType:'image/png'})).error,'Legacy public chat uploads remain sealed');
 const publicUrl=buyer.storage.from('chat-media-private').getPublicUrl(mediaPath).data.publicUrl;
 assert.equal((await fetch(publicUrl)).ok,false,'Private objects cannot be fetched through the public route');
 const signed=await seller.storage.from('chat-media-private').createSignedUrl(mediaPath,1);assert.equal(signed.error,null);
 assert.equal((await fetch(signed.data.signedUrl)).ok,true);
 await new Promise(resolve=>setTimeout(resolve,2200));
 assert.equal((await fetch(signed.data.signedUrl,{cache:'no-store'})).ok,false,'Signed media URL expires');
 assert.equal((await stranger.from('messages').select('id').eq('conversation_id',conv.data.id)).data.length,0);
 const sent=await buyer.rpc('send_message',{p_conversation_id:conv.data.id,p_content:'Contrato local',p_message_type:'text'});assert.equal(sent.error,null);
 const row=await admin.from('messages').select('recipient_id').eq('id',sent.data.id).single();assert.equal(row.data.recipient_id,uuid(2));
 const inbox=await seller.rpc('conversation_page',{p_mode:'all',p_limit:30});assert.equal(inbox.error,null);assert.ok(inbox.data.some(c=>c.id===conv.data.id&&c.last_message.content==='Contrato local'));
 const outsider=await stranger.rpc('conversation_page',{p_mode:'all',p_limit:100});assert.equal(outsider.error,null);assert.ok(!outsider.data.some(c=>c.id===conv.data.id));
 assert.ok((await buyer.rpc('claim_background_jobs',{p_limit:3})).error);
 assert.ok((await buyer.from('background_jobs').insert({kind:'moderation',dedupe_key:'evil',payload:{}})).error);
 assert.ok((await buyer.rpc('recommended_items',{p_user_id:uuid(2),p_limit:10})).error);
 console.log('PASS: real local Auth login/MFA, private Storage access/expiry, PostgREST grants, ownership, proposals, message recipients, inbox isolation and queue permissions');
}finally{
 if(mediaPath)assert.equal((await admin.storage.from('chat-media-private').remove([mediaPath])).error,null);
 if(matchId){const result=await admin.from('matches').delete().eq('id',matchId);assert.equal(result.error,null);}
 if(itemIds.length){const result=await admin.from('items').delete().in('id',itemIds);assert.equal(result.error,null);}
}
