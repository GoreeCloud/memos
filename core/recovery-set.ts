import {MAX_LABEL_LOOKS,MAX_BACKUP_BYTES,parseRecoveryBundle,type RecoveryBundle} from './recovery.ts';
import {MAX_PARTITION_BYTES,MAX_RECOVERY_PARTS,type RecoveryPart} from './partition.ts';
import {MAX_DRAFTS} from './capture.ts';
import {isMemoId} from './model.ts';

export const MAX_MANIFEST_BYTES=64*1024;
export type RecoveryFile={name:string;source:string};
export type PartEntry={name:string;bytes:number;sha256:string;memos:number;revisions:number;drafts:number};
export type RecoveryManifest={format:'goreecloud-memos-recovery-set';version:1;id:string;parts:PartEntry[]};
export function partName(id:string,index:number,total:number){return 'goreecloud-memos-'+id+'-part-'+(index+1)+'-of-'+total+'.json';}
function object(value:unknown):Record<string,unknown>{
 if(!value||typeof value!=='object'||Array.isArray(value))throw Error('Invalid recovery manifest');
 return value as Record<string,unknown>;
}
function count(value:unknown,max:number):number{
 if(typeof value!=='number'||!Number.isSafeInteger(value)||value<0||value>max)throw Error('Invalid recovery manifest count');
 return value;
}
function bytes(source:string,max:number){
 if(source.length>max)throw Error('Recovery file exceeds byte limit');
 const data=new TextEncoder().encode(source);
 if(data.length>max)throw Error('Recovery file exceeds byte limit');
 return data;
}
async function digest(data:Uint8Array<ArrayBuffer>){
 const hash=await crypto.subtle.digest('SHA-256',data);
 return Array.from(new Uint8Array(hash),b=>b.toString(16).padStart(2,'0')).join('');
}
export function parseManifest(source:string):RecoveryManifest{
 bytes(source,MAX_MANIFEST_BYTES);
 const raw=object(JSON.parse(source));
 if(raw.format!=='goreecloud-memos-recovery-set'||raw.version!==1||!isMemoId(raw.id)||!Array.isArray(raw.parts)||raw.parts.length<1||raw.parts.length>MAX_RECOVERY_PARTS)throw Error('Invalid recovery manifest');
 const id=raw.id,total=raw.parts.length;
 let size=0;
 const parts=raw.parts.map((value:unknown,i:number)=>{
  const p=object(value),name=partName(id,i,total),length=count(p.bytes,MAX_BACKUP_BYTES);
  if(p.name!==name||!length||typeof p.sha256!=='string'||! /^[a-f0-9]{64}$/.test(p.sha256))throw Error('Invalid recovery manifest part');
  size+=length;
  return {name,bytes:length,sha256:p.sha256,memos:count(p.memos,50000),revisions:count(p.revisions,100000),drafts:count(p.drafts,MAX_DRAFTS)};
 });
 if(size>MAX_PARTITION_BYTES)throw Error('Recovery set exceeds total byte limit');
 return {format:'goreecloud-memos-recovery-set',version:1,id,parts};
}
export async function createRecoveryManifest(id:string,parts:readonly RecoveryPart[]):Promise<string>{
 if(!isMemoId(id)||parts.length<1||parts.length>MAX_RECOVERY_PARTS)throw Error('Invalid recovery set');
 // Copy input before asynchronous hashing.
 const snapshot=parts.map(p=>({...p})),entries:PartEntry[]=[];
 let total=0;
 for(const [i,p] of snapshot.entries()){
  const data=bytes(p.source,MAX_BACKUP_BYTES);total+=data.length;
  if(total>MAX_PARTITION_BYTES)throw Error('Recovery set exceeds total byte limit');
  const bundle=parseRecoveryBundle(p.source);
  entries.push({name:partName(id,i,snapshot.length),bytes:data.length,sha256:await digest(data),memos:bundle.memos.length,revisions:bundle.history.length,drafts:bundle.drafts?.length??0});
 }
 const source=JSON.stringify({format:'goreecloud-memos-recovery-set',version:1,id,parts:entries});
 parseManifest(source);return source;
}
export async function verifyRecoverySet(manifestSource:string,files:readonly RecoveryFile[]):Promise<RecoveryBundle>{
 const manifest=parseManifest(manifestSource);
 if(files.length!==manifest.parts.length)throw Error('Incomplete or extra recovery parts');
 const byName=new Map(files.map(f=>[f.name,f.source]));
 if(byName.size!==files.length)throw Error('Duplicate recovery part names');
 const names=new Set<string>();
 const result:RecoveryBundle & {drafts:NonNullable<RecoveryBundle['drafts']>}={memos:[],history:[],drafts:[]};
 const ids=new Set<string>(),draftIds=new Set<string>();
 for(const entry of manifest.parts){
  const source=byName.get(entry.name);
  if(source===undefined)throw Error('Missing recovery part: '+entry.name);
  const data=bytes(source,MAX_BACKUP_BYTES);
  if(data.length!==entry.bytes||await digest(data)!==entry.sha256)throw Error('Recovery part checksum or size mismatch: '+entry.name);
  const bundle=parseRecoveryBundle(source),drafts=bundle.drafts??[];
  if(bundle.memos.length!==entry.memos||bundle.history.length!==entry.revisions||drafts.length!==entry.drafts)throw Error('Recovery part count mismatch');
  for(const look of bundle.labels??[]){
   if(names.has(look.name)||names.size>=MAX_LABEL_LOOKS)throw Error('Duplicate or excess label appearance across parts');
   names.add(look.name);(result.labels??=[]).push(look);
  }
  for(const memo of bundle.memos){if(ids.has(memo.id))throw Error('Duplicate memo across recovery parts');ids.add(memo.id);result.memos.push(memo);}
  for(const row of bundle.history)result.history.push(row);
  for(const draft of drafts){if(draftIds.has(draft.id))throw Error('Duplicate draft across recovery parts');draftIds.add(draft.id);result.drafts.push(draft);}
  if(result.drafts.length>MAX_DRAFTS)throw Error('Recovery set exceeds draft limit');
 }
 return result;
}
