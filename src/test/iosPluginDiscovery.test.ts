import { expect, it } from 'vitest';
import { mkdtempSync, mkdirSync, writeFileSync, cpSync, symlinkSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { execFileSync } from 'node:child_process';
it('regenerates all installed native plugins from a stale three-plugin config', () => {
 const root = mkdtempSync(join(tmpdir(), 'hypou-plugins-'));
 try {
  mkdirSync(join(root,'scripts')); mkdirSync(join(root,'dist')); mkdirSync(join(root,'ios/App/App'),{recursive:true});
  for(const f of ['sync-ios-web.mjs','mobile-node.mjs'])cpSync('scripts/'+f,join(root,'scripts',f));
  for(const f of ['package.json','capacitor.config.ts'])cpSync(f,join(root,f));
  symlinkSync(join(process.cwd(),'node_modules'),join(root,'node_modules'));
  writeFileSync(join(root,'ios/App/App/capacitor.config.json'),JSON.stringify({packageClassList:['SharePlugin','NativeGoogleSignInPlugin','GoogleSignInPlugin']}));
  execFileSync(process.execPath,['scripts/sync-ios-web.mjs'],{cwd:root,env:{...process.env,VITE_GOOGLE_WEB_CLIENT_ID:'qa.apps.googleusercontent.com',VITE_GOOGLE_IOS_CLIENT_ID:'qa.apps.googleusercontent.com',VITE_GOOGLE_IOS_REVERSED_CLIENT_ID:'com.googleusercontent.apps.qa'},stdio:'pipe'});
  const {packageClassList: plugins}=JSON.parse(readFileSync(join(root,'ios/App/App/capacitor.config.json'),'utf8'));
  expect(plugins).toEqual(expect.arrayContaining(['AppPlugin','CAPBrowserPlugin','CAPCameraPlugin','HapticsPlugin','KeyboardPlugin','PushNotificationsPlugin','SharePlugin','SplashScreenPlugin','StatusBarPlugin','NativeGoogleSignInPlugin','NativeAppleSignInPlugin']));
  expect(plugins).not.toContain('GoogleSignInPlugin');
 } finally {rmSync(root,{recursive:true,force:true});}
});
