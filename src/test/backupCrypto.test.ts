// @vitest-environment node
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { randomBytes } from 'node:crypto';
import { expect, it } from 'vitest';
import { encryptBackup, decryptBackup } from '../../scripts/backup-crypto.mjs';
it('restores encrypted backup bytes and rejects a tampered archive or a different key',async()=>{
 const dir=await mkdtemp(join(tmpdir(),'hypou-backup-test-'));
 try {
  const key=randomBytes(32),payload=randomBytes(65536);
  await writeFile(join(dir,'source'),payload);
  await encryptBackup(join(dir,'source'),join(dir,'encrypted'),key);
  expect((await readFile(join(dir,'encrypted'))).includes(payload.subarray(0,64))).toBe(false);
  await decryptBackup(join(dir,'encrypted'),join(dir,'restored'),key);
  expect(await readFile(join(dir,'restored'))).toEqual(payload);
  await expect(decryptBackup(join(dir,'encrypted'),join(dir,'wrong-key'),randomBytes(32))).rejects.toThrow();
  const corrupt=await readFile(join(dir,'encrypted'));corrupt[40]^=1;
  await writeFile(join(dir,'corrupt'),corrupt);
  await expect(decryptBackup(join(dir,'corrupt'),join(dir,'tampered'),key)).rejects.toThrow();
 }finally{await rm(dir,{recursive:true,force:true});}
});
