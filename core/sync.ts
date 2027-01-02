import {isMemoId} from './model.ts';
import {mergeEntries,mergeMemo,readWords,same,type Words} from './merge.ts';

// How one device stays the same as the server. No network, storage or clock in here: the caller asks for
// the next request, sends it, and hands over the answer. docs/SYNC.md explains the rules in words.

/**
 * memo:ID      a memo
 * clash:ID     the version of a memo that lost its place when two devices changed the same words
 * draft:ID     something unfinished
 * labels       the colors of labels
 * settings     choices that are the same everywhere
 */
export type Key=string;
/** `trail` names the last changes that led here, newest first. It shows who knew what. A deletion keeps it, with null as its value. */
export type Content={value:unknown;trail:string[]};
export type Row={key:Key;position:number;content:Content};
export type Change={key:Key;expect:number|null;content:Content};
export type Result={key:Key;ok:true;position:number}|{key:Key;ok:false;reason:'changed'|'refused'};

type Known={position:number;content:Content};
export type Entry={
 /** What this device shows. Null when it was deleted for good. */
 here:unknown;
 /** The newest version that this device has from the server. A waiting change is based on exactly this one. */
 server:Known|null;
 /** Sent, but maybe the answer got lost. */
 sent:Content[];
 waiting:boolean;
};
export type Device={epoch:string|null;last:number;entries:Map<Key,Entry>};
export type Tools={newId:()=>string};

const TRAIL=24;
export const LIST=200;
const kindOf=(key:Key)=>key.split(':',1)[0];
export const isKey=(key:unknown):key is Key=>key==='labels'||key==='settings'||typeof key==='string'&&/^(memo|clash|draft):/.test(key)&&isMemoId(key.slice(key.indexOf(':')+1));

export const newDevice=():Device=>({epoch:null,last:0,entries:new Map()});

/** Somebody changed something on this device. Null deletes it for good. */
export function write(device:Device,key:Key,value:unknown):void{
 const entry=device.entries.get(key);
 if(!entry){if(value!==null)device.entries.set(key,{here:value,server:null,sent:[],waiting:true});return;}
 entry.here=value;
 // After a restore, the server may lack what this device still has from it. Then it waits, even without a change.
 entry.waiting=entry.waiting&&entry.server?.position===0||!same(value,entry.server?.content.value??null)||entry.sent.length>0;
 // It was never sent, so nobody else has to hear of it.
 if(value===null&&!entry.server&&!entry.sent.length)device.entries.delete(key);
}

/** What is waiting, at most one list. Each change names the version that it was based on.
 * `fits` may leave one change out, or end the list before it. Neither counts as sent. */
export function outgoing(device:Device,tools:Tools,most=LIST,fits?:(change:Change,index:number)=>'take'|'skip'|'stop'):Change[]{
 const list:Change[]=[];
 for(const [key,entry] of device.entries){
  if(!entry.waiting)continue;if(list.length>=most)break;
  // The same words are sent under the same name, so a repeated try is recognized.
  const again=entry.sent.at(-1),content=again&&same(again.value,entry.here)?again:{value:entry.here,trail:[tools.newId(),...(entry.server?.content.trail??[])].slice(0,TRAIL)};
  const change={key,expect:entry.server?.position||null,content};
  const answer=fits?.(change,list.length);if(answer==='stop')break;if(answer==='skip')continue;
  if(content!==again)entry.sent.push(content);
  list.push(change);
 }
 return list;
}

/** The answers to one list. What has no answer stays waiting and is sent again. */
export function answered(device:Device,list:readonly Change[],results:readonly Result[]):void{
 for(const result of results){
  const change=list.find(one=>one.key===result.key),entry=device.entries.get(result.key);if(!change||!entry)continue;
  if(!result.ok){
   // Changed: the newer version comes with the next reading, and is combined there.
   if(result.reason==='refused')entry.sent=entry.sent.filter(content=>content!==change.content);
   continue;
  }
  // A version that was read in the meantime is newer than this answer.
  if((entry.server?.position??0)>=result.position)continue;
  settle(device,result.key,entry,{position:result.position,content:change.content});
 }
}

function settle(device:Device,key:Key,entry:Entry,server:Known):void{
 entry.server=server;entry.sent=[];entry.waiting=!same(entry.here,server.content.value);
}

/** One page of news from the server, in the order of their numbers. */
export function incoming(device:Device,rows:readonly Row[],tools:Tools):void{
 for(const row of rows){
  if(row.position>device.last)device.last=row.position;
  if(!isKey(row.key))continue;
  const content=readContent(row.key,row.content);
  // Something that this version cannot read is left alone. It is neither shown nor sent back.
  if(!content)continue;
  const server:Known={position:row.position,content},entry=device.entries.get(row.key);
  // A new device may be the only one left that saw a deletion before a restore.
  if(!entry){device.entries.set(row.key,{here:content.value,server,sent:[],waiting:false});continue;}
  if((entry.server?.position??0)>=row.position)continue;
  if(!entry.waiting){entry.here=content.value;settle(device,row.key,entry,server);continue;}
  combine(device,row.key,entry,server,tools);
 }
}

/** The version that both sides started from. */
function startOf(entry:Entry,theirs:Content):Content|null{
 // The answer to an earlier try got lost, and it did arrive: their version is built on it.
 for(let i=entry.sent.length-1;i>=0;i--)if(theirs.trail.includes(entry.sent[i].trail[0]))return entry.sent[i];
 const known=entry.server?.content;
 // Usual case: the server went on from what this device knew.
 if(!known)return null;
 if(entry.server!.position>0||theirs.trail.includes(known.trail[0]))return known;
 // After a restore: the server is behind this device, or both went on from something older that nobody has any more.
 return known.trail.includes(theirs.trail[0])?theirs:null;
}

function combine(device:Device,key:Key,entry:Entry,server:Known,tools:Tools):void{
 const kind=kindOf(key),theirs=server.content,mine=entry.here,known=entry.server?.content,start=startOf(entry,theirs);
 const keepBeside=(prefix:string,value:unknown)=>device.entries.set(`${prefix}:${tools.newId()}`,{here:value,server:null,sent:[],waiting:true});
 let next:unknown;
 if(mine===null)
  // Deleted here. If somebody wrote in it without knowing that, the words stay.
  next=theirs.value===null||(known?.value===null?known.trail.includes(theirs.trail[0]):start&&!changedWords(kind,start.value,theirs.value))?null:theirs.value;
 else if(theirs.value===null){
  // Deleted there, and written in here: the words come back as a new memo.
  if((kind==='memo'||kind==='draft')&&(!start||changedWords(kind,start.value,mine)))keepBeside(kind,mine);
  next=null;
 }else if(kind==='memo'){
  const {memo,clash}=mergeMemo((start?.value??null) as Words|null,mine as Words,theirs.value as Words);
  if(clash)keepBeside('clash',{memo:key.slice(5),words:mine});
  next=memo;
 }else if(kind==='labels'||kind==='settings')next=mergeEntries((start?.value??null) as Record<string,unknown>|null,mine as Record<string,unknown>,theirs.value as Record<string,unknown>);
 else{
  // Unfinished text that two devices went on with is kept twice. A clash never changes, it only goes away.
  if(kind==='draft'&&!same(mine,theirs.value)&&!same(mine,start?.value)&&!same(theirs.value,start?.value))keepBeside('draft',mine);
  next=same(theirs.value,start?.value)?mine:theirs.value;
 }
 entry.here=next;settle(device,key,entry,server);
}

function changedWords(kind:string,start:unknown,now:unknown):boolean{
 if(kind!=='memo')return !same(start,now);
 if(start===null||now===null)return start!==now;
 const [a,b]=[start,now].map(value=>{const {title,body,items}=value as Words;return [title,body,items.map(({id,text})=>[id,text])];});
 return !same(a,b);
}

/** The server came back from a backup, or this is the first time. This device offers everything that it has, and reads everything again. */
export function meet(device:Device,epoch:string):boolean{
 if(device.epoch===epoch)return false;
 device.epoch=epoch;device.last=0;
 for(const entry of device.entries.values()){
  // What it knew stays, so that an older version from the backup is not mistaken for a change. A deletion stays a deletion.
  entry.waiting=true;if(entry.server)entry.server={...entry.server,position:0};
 }
 return true;
}

function plain(value:unknown,most:number):value is Record<string,unknown>{return !!value&&typeof value==='object'&&!Array.isArray(value)&&Object.keys(value).length<=most;}
export function readContent(key:Key,content:Content):Content|null{
 if(!plain(content,10)||!Array.isArray(content.trail)||!content.trail.length||content.trail.length>TRAIL||content.trail.some(id=>typeof id!=='string'||!id||id.length>80))return null;
 if(content.value===null)return {value:null,trail:content.trail};
 const kind=kindOf(key),value=content.value;let read:unknown=null;
 if(kind==='memo')read=readWords(value);
 else if(kind==='clash'){const words=plain(value,2)?readWords(value.words):null;if(words&&isMemoId((value as Record<string,unknown>).memo))read={memo:(value as Record<string,unknown>).memo,words};}
 else if(plain(value,10_000))read=value;
 return read===null?null:{value:read,trail:content.trail};
}
