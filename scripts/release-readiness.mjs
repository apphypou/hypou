import {execFileSync} from 'node:child_process';
import {ensureMobileNode} from './mobile-node.mjs';
ensureMobileNode();
const cli=process.env.HYPOU_SUPABASE_CLI||'./scripts/supabase-hypou';
const query=args=>JSON.parse(execFileSync(cli,[...args,'--output','json'],{encoding:'utf8',stdio:['ignore','pipe','inherit']}));
let failed=false;
const check=(ok,label)=>{console.log(`${ok?'PASS':'FAIL'}: ${label}`);if(!ok)failed=true;};
const secrets=new Set(query(['secrets','list']).map(s=>s.name));
for(const name of ['BACKGROUND_WORKER_SECRET','PUSH_HOOK_SECRET','OPENROUTER_API_KEY','TAVILY_API_KEY','APNS_KEY_ID','APNS_TEAM_ID','APNS_PRIVATE_KEY','FCM_SERVICE_ACCOUNT_JSON','LIVEKIT_API_KEY','LIVEKIT_API_SECRET','LIVEKIT_URL','APPLE_TEAM_ID','APPLE_KEY_ID','APPLE_PRIVATE_KEY','APPLE_CLIENT_ID']){
  check(secrets.has(name),`server configuration ${name}`);
}
const functions=query(['functions','list']);
for(const name of ['item-media','process-background-jobs','moderate-item','validate-item-price','send-push','delete-account','livekit-token','admin-stats','admin-members','admin-waitlist','admin-ai-chat']){
  check(functions.some(f=>f.slug===name&&f.status==='ACTIVE'),`active function ${name}`);
}
const state=query(['db','query','--linked',`
  SELECT
    (SELECT count(*)=2 FROM cron.job WHERE jobname IN ('hypou-background-jobs','hypou-background-jobs-retention') AND active) AS queue_schedules,
    EXISTS(SELECT 1 FROM vault.secrets WHERE name='background_worker_secret') AS queue_credential,
    EXISTS(SELECT 1 FROM vault.decrypted_secrets v JOIN public.runtime_settings r ON r.name='storage_public_origin' WHERE v.name='project_url' AND rtrim(v.decrypted_secret,'/')=rtrim(r.value,'/')) AS consistent_backend_origin,
    NOT EXISTS(SELECT 1 FROM public.background_jobs WHERE status='failed' OR (status IN ('queued','running') AND created_at<now()-interval '2 minutes')) AS queue_healthy,
    EXISTS(SELECT 1 FROM storage.buckets WHERE id='chat-media-private' AND NOT public) AS private_chat_bucket,
    (SELECT count(*)=2 FROM storage.buckets WHERE id IN ('item-images','item-videos') AND NOT public) AS private_item_buckets
`]).rows[0];
for(const [name,ok] of Object.entries(state))check(ok===true,name);
console.log('This checks configuration presence and current backend state; provider credentials, load capacity and physical devices require separate validation.');
if(failed)process.exitCode=1;
