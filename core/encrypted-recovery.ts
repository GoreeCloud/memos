import {MAX_BACKUP_BYTES,parseRecoveryBundle} from './recovery.ts';
import {MAX_MANIFEST_BYTES,parseManifest} from './recovery-set.ts';

// Fixed version-1 envelope: magic/version (8), salt (16), nonce (12), ciphertext + tag (16).
// Only application recovery files are encrypted; there is no filesystem access.
const magic=new TextEncoder().encode('GCMEMO01'),manifestMagic=new TextEncoder().encode('GCMSET01');
const HEADER_BYTES=36,TAG_BYTES=16;
export const ENCRYPTION_OVERHEAD=HEADER_BYTES+TAG_BYTES;
export const MAX_ENCRYPTED_BACKUP_BYTES=MAX_BACKUP_BYTES+ENCRYPTION_OVERHEAD;
export const MAX_ENCRYPTED_MANIFEST_BYTES=MAX_MANIFEST_BYTES+ENCRYPTION_OVERHEAD;
export const RECOVERY_KDF_ITERATIONS=600_000;
const encoder=new TextEncoder();
async function derive(passphrase:string,salt:Uint8Array<ArrayBuffer>,usage:'encrypt'|'decrypt'){
 if(typeof passphrase!=='string'||passphrase.length>1024||Array.from(passphrase).length<16)throw Error('Use a recovery passphrase of at least 16 characters');
 const password=encoder.encode(passphrase);
 if(password.length>1024){password.fill(0);throw Error('Recovery passphrase exceeds byte limit');}
 try{
  const material=await crypto.subtle.importKey('raw',password,'PBKDF2',false,['deriveKey']);
  return await crypto.subtle.deriveKey({name:'PBKDF2',salt,iterations:RECOVERY_KDF_ITERATIONS,hash:'SHA-256'},material,{name:'AES-GCM',length:256},false,[usage]);
 }finally{password.fill(0);}
}
async function encryptEnvelope(source:string,passphrase:string,format:Uint8Array<ArrayBuffer>):Promise<Uint8Array<ArrayBuffer>>{
 const plaintext=encoder.encode(source),header=new Uint8Array(HEADER_BYTES);
 header.set(format);
 const salt=crypto.getRandomValues(new Uint8Array(16)),iv=crypto.getRandomValues(new Uint8Array(12));
 header.set(salt,8);header.set(iv,24);
 try{
  const key=await derive(passphrase,salt,'encrypt');
  const ciphertext=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:header,tagLength:128},key,plaintext);
  const output=new Uint8Array(HEADER_BYTES+ciphertext.byteLength);
  output.set(header);output.set(new Uint8Array(ciphertext),HEADER_BYTES);
  return output;
 }finally{plaintext.fill(0);}
}
async function decryptEnvelope(input:Uint8Array,passphrase:string,format:Uint8Array<ArrayBuffer>,maxBytes:number):Promise<string>{
 if(input.byteLength<=HEADER_BYTES+TAG_BYTES||input.byteLength>maxBytes)throw Error('Invalid encrypted recovery size');
 // Snapshot input before asynchronous operations.
 const data=new Uint8Array(input);
 if(!format.every((b,i)=>data[i]===b))throw Error('Unsupported encrypted recovery format');
 const header=data.slice(0,HEADER_BYTES),salt=header.slice(8,24),iv=header.slice(24,36);
 const key=await derive(passphrase,salt,'decrypt');
 let result:ArrayBuffer;
 try{
  result=await crypto.subtle.decrypt({name:'AES-GCM',iv,additionalData:header,tagLength:128},key,data.subarray(HEADER_BYTES));
 }catch{throw Error('Unable to authenticate recovery file: incorrect passphrase or damaged file');}
 const plaintext=new Uint8Array(result);
 try{
  const source=new TextDecoder('utf-8',{fatal:true,ignoreBOM:true}).decode(plaintext);
  return source;
 }finally{plaintext.fill(0);}
}

export async function encryptRecovery(source:string,passphrase:string){parseRecoveryBundle(source);return encryptEnvelope(source,passphrase,magic);}
export async function decryptRecovery(input:Uint8Array,passphrase:string){const source=await decryptEnvelope(input,passphrase,magic,MAX_ENCRYPTED_BACKUP_BYTES);parseRecoveryBundle(source);return source;}
export async function encryptRecoveryManifest(source:string,passphrase:string){parseManifest(source);return encryptEnvelope(source,passphrase,manifestMagic);}
export async function decryptRecoveryManifest(input:Uint8Array,passphrase:string){const source=await decryptEnvelope(input,passphrase,manifestMagic,MAX_ENCRYPTED_MANIFEST_BYTES);parseManifest(source);return source;}
