import {createRecoveryWriter,parseRecoveryBundle,MAX_BACKUP_BYTES} from './recovery.ts';

export const MAX_PARTITION_BYTES=128*1024*1024;
export const MAX_RECOVERY_PARTS=16;
export type RecoveryPart={source:string;bytes:number;memos:number;revisions:number;drafts:number};

export function createPartitionWriter(maxPartBytes=MAX_BACKUP_BYTES,maxTotalBytes=MAX_PARTITION_BYTES,maxParts=MAX_RECOVERY_PARTS){
 if(!Number.isSafeInteger(maxTotalBytes)||maxTotalBytes<1||maxTotalBytes>MAX_PARTITION_BYTES||!Number.isSafeInteger(maxParts)||maxParts<1||maxParts>MAX_RECOVERY_PARTS)throw Error('Invalid multipart recovery limits');
 let current=createRecoveryWriter(maxPartBytes),count=0,revisions=0,drafts=0,looks=0,total=0;
 const parts:RecoveryPart[]=[];
 function flush(){
  if(parts.length>=maxParts||total+current.size()>maxTotalBytes)throw Error('Multipart recovery exceeds total export limit');
  const source=current.finish(),bytes=current.size();
  parts.push({source,bytes,memos:count,revisions,drafts});total+=bytes;
  current=createRecoveryWriter(maxPartBytes);count=0;revisions=0;drafts=0;looks=0;
 }
 function appendGroup(source:string){
  const bundle=parseRecoveryBundle(source);
  if(bundle.memos.length>1||(bundle.memos.length&&bundle.drafts?.length))throw Error('Invalid multipart recovery group');
  if(!bundle.memos.length&&!bundle.drafts?.length&&!bundle.labels?.length)return;
  if(!current.tryAppendBundle(bundle)){
   if(!count&&!drafts&&!looks)throw Error('A recovery group exceeds the part limit');
   flush();
   if(!current.tryAppendBundle(bundle))throw Error('A recovery group exceeds the part limit');
  }
  looks+=bundle.labels?.length??0;count+=bundle.memos.length;revisions+=bundle.history.length;drafts+=bundle.drafts?.length??0;
  if(total+current.size()>maxTotalBytes||parts.length>=maxParts)throw Error('Multipart recovery exceeds total export limit');
 }
 function finish(){
  if(count||drafts||looks||!parts.length)flush();
  return parts.slice();
 }
 return {appendGroup,finish};
}
