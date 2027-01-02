import {isColor,validate,isMemoId,isUTCTimestamp,type Memo,type Draft} from './model.ts';
import {makeCheckpoint,MAX_DRAFTS,type CaptureCheckpoint,type DraftTarget} from './capture.ts';

export const MAX_BACKUP_BYTES=32*1024*1024;
export const MAX_BACKUP_MEMOS=50_000;
export function decodeRecoveryFile(data:Uint8Array,maxBytes=MAX_BACKUP_BYTES):string{
 if(data.byteLength>maxBytes)throw Error('Recovery file exceeds byte limit');
 // Reject malformed UTF-8 instead of silently replacing corrupt bytes.
 return new TextDecoder('utf-8',{fatal:true,ignoreBOM:true}).decode(data);
}

function object(value:unknown):Record<string,unknown>{
 if(!value||typeof value!=='object'||Array.isArray(value))throw Error('Invalid backup record');
 return value as Record<string,unknown>;
}
function text(v:unknown,max:number):string{
 if(typeof v!=='string'||v.length>max)throw Error('Invalid backup text');return v;
}
function parseEnvelope(source:string):Record<string,unknown>{
 if(new TextEncoder().encode(source).length>MAX_BACKUP_BYTES)throw Error('Backup exceeds 32 MiB preview limit');
 return object(JSON.parse(source));
}
function parseRecords(raw:unknown):Memo[]{
 if(!Array.isArray(raw)||raw.length>MAX_BACKUP_MEMOS)throw Error("Invalid or oversized record list");
 const ids=new Set<string>();
 return raw.map((raw:unknown)=>{
 const envelopeRecord=object(raw);
 const m=envelopeRecord,id=text(m.id,80),updatedAt=text(m.updatedAt,40);
 if(!isMemoId(id)||ids.has(id))throw Error("Invalid or duplicate memo ID");ids.add(id);
 if(!Number.isSafeInteger(m.revision)||Number(m.revision)<1)throw Error("Invalid revision");
 if(typeof m.status!=="string"||!["active","archived","trashed"].includes(m.status)||typeof m.pinned!=="boolean"||(m.status!=="active"&&m.pinned))throw Error("Invalid memo state");
 if(!Array.isArray(m.labels)||!Array.isArray(m.items)||!isColor(m.color))throw Error("Invalid memo content");
 if(!isUTCTimestamp(updatedAt))throw Error('Invalid memo timestamp');
 const rawDraft:Draft={title:text(m.title,240),body:text(m.body,100000),labels:m.labels.map(x=>text(x,80)),items:m.items.map(x=>{const i=object(x);if(typeof i.done!=="boolean")throw Error("Invalid checklist state");return {id:text(i.id,80),text:text(i.text,1000),done:i.done};}),color:m.color as Draft["color"]};
 const draft=validate(rawDraft);
 if(draft.title!==rawDraft.title||JSON.stringify(draft.labels)!==JSON.stringify(rawDraft.labels))throw Error("Recovery record would require normalization; review original content");
 return {...draft,id,updatedAt,revision:Number(m.revision),pinned:m.pinned,status:m.status as Memo["status"]};
 });
}
export function parseBackup(source:string):Memo[]{
 const envelope=parseEnvelope(source);
 if(envelope.format!=='goreecloud-memos-local'||envelope.version!==1||!Array.isArray(envelope.memos)||envelope.memos.length>MAX_BACKUP_MEMOS)throw Error('Unsupported or oversized memo backup');
 return parseRecords(envelope.memos);
}

export function recoveryPatch(snapshot:Memo):Draft & Pick<Memo,'pinned'|'status'>{
 return {title:snapshot.title,body:snapshot.body,labels:[...snapshot.labels],items:snapshot.items.map(i=>({...i})),color:snapshot.color,pinned:snapshot.pinned,status:snapshot.status};
}

export const MAX_HISTORY_RECORDS=100_000;
function parseDrafts(raw:unknown):CaptureCheckpoint[]{
 if(!Array.isArray(raw)||raw.length>MAX_DRAFTS)throw Error('Invalid or oversized draft collection');
 const ids=new Set<string>();
 return raw.map((value:unknown)=>{
  const row=object(value),id=text(row.id,80),createdAt=text(row.createdAt,40),draft=object(row.draft);
  if(ids.has(id))throw Error('Duplicate draft checkpoint ID');ids.add(id);
 if(!isUTCTimestamp(createdAt))throw Error('Invalid draft timestamp');
  if(!Array.isArray(draft.labels)||!Array.isArray(draft.items)||!isColor(draft.color))throw Error('Invalid draft content');
  let target:DraftTarget|null=null;
  if(row.target!==null){
   const t=object(row.target);
   if(!Number.isSafeInteger(t.revision)||Number(t.revision)<1)throw Error('Invalid draft target revision');
   target={id:text(t.id,80),revision:Number(t.revision)};
  }
  const checkpoint=makeCheckpoint({title:text(draft.title,240),body:text(draft.body,100000),color:draft.color as Draft['color'],labels:draft.labels.map(v=>text(v,80)),items:draft.items.map(v=>{const i=object(v);if(typeof i.done!=='boolean')throw Error('Invalid draft checklist state');return {id:text(i.id,80),text:text(i.text,1000),done:i.done};})},target,id,createdAt);
  if(row.automatic===true){
   if(!Number.isSafeInteger(row.generation)||Number(row.generation)<1)throw Error('Invalid automatic draft generation');
   return {...checkpoint,automatic:true,generation:Number(row.generation)};
  }
  if(row.automatic!==undefined||row.generation!==undefined)throw Error('Invalid draft metadata');
  return checkpoint;
 });
}
export const MAX_LABEL_LOOKS=10_000;
export type LabelLook={name:string;color:Draft['color'];updatedAt:string};
function parseLooks(value:unknown):LabelLook[]{
 if(!Array.isArray(value)||value.length>MAX_LABEL_LOOKS)throw Error('Invalid label appearance list');
 const names=new Set<string>();
 return value.map(raw=>{
  const row=object(raw),name=text(row.name,80),updatedAt=text(row.updatedAt,40);
  if(!name||name.trim()!==name||names.has(name)||!isColor(row.color)||!isUTCTimestamp(updatedAt))
   throw Error('Invalid or duplicate label appearance');
  names.add(name);
  return {name,color:row.color,updatedAt};
 });
}
export type RecoveryBundle={labels?:LabelLook[];memos:Memo[];history:Memo[];drafts?:CaptureCheckpoint[]};
export function encodeRecoveryBundle(bundle:RecoveryBundle):string{
 const source=JSON.stringify({format:'goreecloud-memos-history',version:bundle.drafts===undefined&&!bundle.labels?1:2,labels:bundle.labels,memos:bundle.memos,history:bundle.history,drafts:bundle.drafts??(bundle.labels?[]:undefined)});
 parseRecoveryBundle(source);
 return source;
}
export function parseRecoveryBundle(source:string):RecoveryBundle{
 const envelope=parseEnvelope(source);
 if(envelope.labels!==undefined&&envelope.version!==2)throw Error('Label appearances require version 2');
 if(envelope.format==='goreecloud-memos-local'&&envelope.version===1){
  if(envelope.drafts!==undefined)throw Error('Draft collection requires recovery format version 2');
  const memos=parseRecords(envelope.memos);return {memos,history:memos};
 }
 if(envelope.format!=='goreecloud-memos-history'||(envelope.version!==1&&envelope.version!==2)||!Array.isArray(envelope.history)||envelope.history.length>MAX_HISTORY_RECORDS)throw Error('Unsupported or oversized recovery bundle');
 const memos=parseRecords(envelope.memos),current=new Map(memos.map(m=>[m.id,m])),seen=new Set<string>(),latest=new Map<string,Memo>();
 const history:Memo[]=[];
 for(const raw of envelope.history){
  const [record]=parseRecords([raw]),note=current.get(record.id),key=record.id+':'+record.revision;
  if(!note||record.revision>note.revision||seen.has(key))throw Error('Invalid or duplicate history revision');
  seen.add(key);history.push(record);
  if(!latest.has(record.id)||latest.get(record.id)!.revision<record.revision)latest.set(record.id,record);
 }
 for(const note of memos){
  const last=latest.get(note.id);
  if(!last||JSON.stringify(last)!==JSON.stringify(note))throw Error('Current memo does not match latest history revision');
 }
 if(envelope.version===2)return {memos,history,drafts:parseDrafts(envelope.drafts),...(envelope.labels===undefined?{}:{labels:parseLooks(envelope.labels)})};
 if(envelope.drafts!==undefined)throw Error('Draft collection requires recovery format version 2');
 return {memos,history};
}

// Bounded version-2 serialization. Count exact UTF-8 bytes including JSON framing.
const recoveryPrefix='{"format":"goreecloud-memos-history","version":2,"memos":[';
const historyPrefix='],"history":[';
const draftsPrefix='],"drafts":[';
const recoverySuffix=']}';
const labelsPrefix='],"labels":[';
type RecoverySection='memos'|'history'|'drafts'|'labels';
export function createRecoveryWriter(maxBytes=MAX_BACKUP_BYTES){
 if(!Number.isSafeInteger(maxBytes)||maxBytes<1||maxBytes>MAX_BACKUP_BYTES)throw Error('Invalid recovery byte limit');
 const encoder=new TextEncoder();
 const sections:Record<RecoverySection,string[]>={memos:[],history:[],drafts:[],labels:[]};
 const limits={memos:MAX_BACKUP_MEMOS,history:MAX_HISTORY_RECORDS,drafts:MAX_DRAFTS,labels:MAX_LABEL_LOOKS};
 let bytes=encoder.encode(recoveryPrefix+historyPrefix+draftsPrefix+recoverySuffix).length;
 if(bytes>maxBytes)throw Error('Backup exceeds byte limit');
 function append(section:RecoverySection,record:unknown){
  const rows=sections[section];
  if(rows.length>=limits[section])throw Error('Recovery record limit exceeded: '+section);
  const serialized=JSON.stringify(record);
  if(typeof serialized!=='string')throw Error('Invalid recovery record');
  const next=bytes+encoder.encode(serialized).length+(rows.length?1:section==='labels'?labelsPrefix.length:0);
  if(next>maxBytes)throw Error('Backup exceeds byte limit');
  rows.push(serialized);bytes=next;
 }
 function finish(){
  const source=recoveryPrefix+sections.memos.join(',')+historyPrefix+sections.history.join(',')+draftsPrefix+sections.drafts.join(',')+(sections.labels.length?labelsPrefix+sections.labels.join(','):'')+recoverySuffix;
  parseRecoveryBundle(source);
  return source;
 }
 // Add a complete memo/history group atomically; do not split a memo's revisions.
 function tryAppendBundle(bundle:RecoveryBundle):boolean{
  const pending={memos:bundle.memos,history:bundle.history,drafts:bundle.drafts??[],labels:bundle.labels??[]};
  const staged:Record<RecoverySection,string[]>={memos:[],history:[],drafts:[],labels:[]};
  let next=bytes;
  for(const section of ['memos','history','drafts','labels'] as const){
   const rows=sections[section];
   if(rows.length+pending[section].length>limits[section])return false;
   for(const record of pending[section]){
    const serialized=JSON.stringify(record);
    next+=encoder.encode(serialized).length+(rows.length+staged[section].length?1:section==='labels'?labelsPrefix.length:0);
    if(next>maxBytes)return false;
    staged[section].push(serialized);
   }
  }
  for(const section of ['memos','history','drafts','labels'] as const)for(const row of staged[section])sections[section].push(row);
  bytes=next;return true;
 }
 return {append,finish,tryAppendBundle,size:()=>bytes};
}
