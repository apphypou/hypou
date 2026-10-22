import {loadEnv} from 'vite';
import {ensureMobileNode} from './mobile-node.mjs';
ensureMobileNode();
const env={...loadEnv('production',process.cwd(),'VITE_'),...process.env};
const url=env.VITE_SUPABASE_URL;const key=env.VITE_SUPABASE_PUBLISHABLE_KEY;
if(!url||!key)throw new Error('Missing public Supabase build configuration');
const host=new URL(url).hostname;
if(key.startsWith('sb_secret_'))throw new Error('A server secret cannot be bundled in the client');
if(key.split('.').length===3){
 const payload=JSON.parse(Buffer.from(key.split('.')[1],'base64url').toString());
 if(payload.role!=='anon')throw new Error('Only an anon/publishable key can be bundled');
}
if(env.VITE_APP_ENV==='staging'&&host==='gfvqympaaglkplzbocbl.supabase.co')throw new Error('Staging points to production');
console.log(`Public configuration checked (${env.VITE_APP_ENV||'production'})`);
