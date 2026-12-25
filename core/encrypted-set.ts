import {encryptRecovery,decryptRecovery,encryptRecoveryManifest,decryptRecoveryManifest,MAX_ENCRYPTED_BACKUP_BYTES,MAX_ENCRYPTED_MANIFEST_BYTES,ENCRYPTION_OVERHEAD} from './encrypted-recovery.ts';
import {createRecoveryManifest,parseManifest,verifyRecoverySet,type RecoveryFile} from './recovery-set.ts';
import {MAX_PARTITION_BYTES,MAX_RECOVERY_PARTS,type RecoveryPart} from './partition.ts';
import type {RecoveryBundle} from './recovery.ts';

export type EncryptedRecoveryFile={name:string;data:Uint8Array<ArrayBuffer>};
export const MAX_ENCRYPTED_SET_BYTES=MAX_PARTITION_BYTES+MAX_ENCRYPTED_MANIFEST_BYTES+MAX_RECOVERY_PARTS*ENCRYPTION_OVERHEAD;
export function encryptedManifestName(id:string){return 'goreecloud-memos-'+id+'-manifest.gcmset';}
function encryptedPartName(name:string){return name.slice(0,-5)+'.gcmemo';}
export async function encryptRecoverySet(id:string,parts:readonly RecoveryPart[],passphrase:string):Promise<EncryptedRecoveryFile[]>{
 const snapshot=parts.map(p=>({...p}));
 const manifest=await createRecoveryManifest(id,snapshot),info=parseManifest(manifest);
 // Validate completeness and cross-part identity before returning any encrypted files.
 await verifyRecoverySet(manifest,info.parts.map((p,i)=>({name:p.name,source:snapshot[i].source})));
 const files:EncryptedRecoveryFile[]=[{name:encryptedManifestName(id),data:await encryptRecoveryManifest(manifest,passphrase)}];
 for(const [i,part] of snapshot.entries()){
  files.push({name:encryptedPartName(info.parts[i].name),data:await encryptRecovery(part.source,passphrase)});
 }
 return files;
}
export async function decryptRecoverySet(files:readonly {name:string;data:Uint8Array}[],passphrase:string):Promise<RecoveryBundle>{
 if(files.length<2||files.length>MAX_RECOVERY_PARTS+1)throw Error('Invalid encrypted recovery set file count');
 const manifests=files.filter(f=>f.name.endsWith('-manifest.gcmset'));
 if(manifests.length!==1)throw Error('Select exactly one encrypted manifest');
 let total=0;
 for(const f of files){
  const max=f===manifests[0]?MAX_ENCRYPTED_MANIFEST_BYTES:MAX_ENCRYPTED_BACKUP_BYTES;
  if(f.data.byteLength>max||f.data.byteLength<=ENCRYPTION_OVERHEAD)throw Error('Invalid encrypted recovery file size');
  total+=f.data.byteLength;
 }
 if(total>MAX_ENCRYPTED_SET_BYTES)throw Error('Encrypted recovery set exceeds total byte limit');
 const snapshot=new Map(files.map(f=>[f.name,new Uint8Array(f.data)]));
 if(snapshot.size!==files.length)throw Error('Duplicate encrypted recovery filenames');
 const manifest=await decryptRecoveryManifest(snapshot.get(manifests[0].name)!,passphrase);
 const info=parseManifest(manifest);
 if(manifests[0].name!==encryptedManifestName(info.id)||files.length!==info.parts.length+1)throw Error('Incomplete or mismatched encrypted recovery set');
 const sources:RecoveryFile[]=[];
 for(const part of info.parts){
  const data=snapshot.get(encryptedPartName(part.name));
  if(!data)throw Error('Missing encrypted recovery part');
  if(data.byteLength!==part.bytes+ENCRYPTION_OVERHEAD)throw Error('Encrypted recovery part size mismatch');
  sources.push({name:part.name,source:await decryptRecovery(data,passphrase)});
 }
 return verifyRecoverySet(manifest,sources);
}
