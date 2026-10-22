import { createCipheriv, createDecipheriv, randomBytes } from 'node:crypto';
import { createReadStream, createWriteStream } from 'node:fs';
import { open } from 'node:fs/promises';
import { pipeline } from 'node:stream/promises';
const magic=Buffer.from('HYPOUBAK1');

export async function encryptBackup(source, destination, key) {
  const iv=randomBytes(12);
  const cipher=createCipheriv('aes-256-gcm',key,iv);
  cipher.setAAD(magic);
  const handle=await open(destination,'wx',0o600);
  try { await handle.write(Buffer.concat([magic,iv])); } finally { await handle.close(); }
  await pipeline(createReadStream(source),cipher,createWriteStream(destination,{flags:'a',mode:0o600}));
  const tail=await open(destination,'a');
  try { await tail.write(cipher.getAuthTag()); } finally { await tail.close(); }
}

export async function decryptBackup(source, destination, key) {
  const file=await open(source,'r');
  let size,header,tag;
  try {
    size=(await file.stat()).size;
    header=Buffer.alloc(magic.length+12);tag=Buffer.alloc(16);
    await file.read(header,0,header.length,0); await file.read(tag,0,16,size-16);
  } finally { await file.close(); }
  if(size<header.length+16||!header.subarray(0,magic.length).equals(magic)) throw Error('Invalid backup format');
  const decipher=createDecipheriv('aes-256-gcm',key,header.subarray(magic.length));
  decipher.setAAD(magic);decipher.setAuthTag(tag);
  await pipeline(createReadStream(source,{start:header.length,end:size-17}),decipher,createWriteStream(destination,{flags:'wx',mode:0o600}));
}
