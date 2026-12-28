import assert from 'node:assert/strict';
import type {Words} from './merge.ts';
import * as sync from './sync.ts';
import {newDevice,type Change,type Device,type Result,type Row,type Tools} from './sync.ts';

// Only for tests: a server in memory, and small worlds with chance.

/** Everything that happened to one device, in order. The Android app does the same in its tests and has to end the same. */
export type Diary={calls:unknown[][];ids:string[]};
export const diaries=new Map<Device,Diary>();
let ids=0,drawn:string[]=[];
export const tools:Tools={newId:()=>{const id=`n${++ids}`;drawn.push(id);return id;}};
export const startIds=(from=0)=>{ids=from;};
function noted<T>(device:Device,call:unknown[],run:()=>T,after?:(result:T)=>unknown):T{
 const diary=diaries.get(device),before=diary&&structuredClone(call);drawn=[];const result=run();
 if(diary){diary.calls.push(after?[...before!,structuredClone(after(result))]:before!);diary.ids.push(...drawn);}
 return result;
}
const write=(device:Device,key:string,value:unknown)=>noted(device,['write',key,value],()=>sync.write(device,key,value));
const meet=(device:Device,epoch:string)=>noted(device,['meet',epoch],()=>sync.meet(device,epoch));
const incoming=(device:Device,rows:readonly Row[],tools:Tools)=>noted(device,['incoming',rows],()=>sync.incoming(device,rows,tools));
const outgoing=(device:Device,tools:Tools,most:number)=>noted(device,['outgoing',most],()=>sync.outgoing(device,tools,most),list=>list);
const answered=(device:Device,list:readonly Change[],results:readonly Result[])=>noted(device,['answered',results],()=>sync.answered(device,list,results));

export const memo=(patch:Partial<Words>={}):Words=>({title:'Cabin',body:'Leave Friday by 2 pm.\nKeys are in the lockbox.',labels:['Travel'],items:[{id:'1',text:'Rain shell',done:false},{id:'2',text:'Boots',done:false}],color:'sky',pinned:false,status:'active',updatedAt:'2026-12-20T08:00:00.000Z',...patch});

// A server in memory, with the promises of the database: one number after the other, a named base, and repeats that do no harm.
export class Server{
 rows=new Map<string,Row>();last=0;epoch='e1';
 apply(list:readonly Change[]):Result[]{
  return list.map(({key,expect,content})=>{
   const old=this.rows.get(key);
   if((old?.position??null)!==expect)return {key,ok:false,reason:'changed'} as const;
   if(old&&old.content.value===null&&content.value!==null)return {key,ok:false,reason:'refused'} as const;
   this.rows.set(key,{key,position:++this.last,content:structuredClone(content)});
   return {key,ok:true,position:this.last} as const;
  });
 }
 since(last:number,limit:number){return structuredClone([...this.rows.values()].filter(row=>row.position>last).sort((a,b)=>a.position-b.position).slice(0,limit));}
}
// `lost` decides at every step whether the connection breaks: before the server hears it, or before its answer arrives.
export function talk(device:Device,server:Server,lost:()=>'before'|'after'|null,between:()=>void=()=>{},limit=3):boolean{
 if(lost())return false;meet(device,server.epoch);
 for(let round=0;round<200;round++){
  for(;;){if(lost())return false;const rows=server.since(device.last,limit);incoming(device,rows,tools);if(rows.length<limit)break;}
  const list=outgoing(device,tools,limit);if(!list.length)return true;
  const sent=structuredClone(list),when=lost();if(when==='before')return false;
  between();
  const results=server.apply(sent);between();if(when==='after')return false;
  answered(device,list,results);
 }
 throw Error('It never comes to rest');
}
export const never=()=>null;
export const shown=(device:Device)=>Object.fromEntries([...device.entries].filter(([,entry])=>entry.here!==null).map(([key,entry])=>[key,entry.here]).sort(([a],[b])=>(a as string)<(b as string)?-1:1));

// Many small worlds with chance: three devices, broken connections, a server that goes back in time.
export function world(seed:number,restores:boolean,devices=[newDevice(),newDevice(),newDevice()],turns=60){
 let state=seed*2654435761>>>0||1;const chance=()=>{state^=state<<13;state>>>=0;state^=state>>>17;state^=state<<5;state>>>=0;return state/4294967296;},pick=<T>(list:readonly T[])=>list[Math.floor(chance()*list.length)];
 const server=new Server(),written=new Map<string,string>(),dropped=new Set<string>();let word=0,saved={rows:[] as [string,Row][],last:0};
 const words=(value:unknown):string=>JSON.stringify(value);
 const act=(device:Device)=>{
  const keys=[...device.entries].filter(([key,entry])=>key.startsWith('memo:')&&entry.here!==null).map(([key])=>key),what=chance(),token=`w${++word}.`;
  if(!keys.length||what<.15){const key=`memo:m${word}`;write(device,key,memo({title:'New',body:token,items:[]}));written.set(token,key);return;}
  const key=pick(keys),now=structuredClone(device.entries.get(key)!.here) as Words;
  if(what<.5){const lines=now.body.split('\n');lines.splice(Math.floor(chance()*(lines.length+1)),0,token);now.body=lines.join('\n');written.set(token,key);}
  else if(what<.65){now.items.splice(Math.floor(chance()*(now.items.length+1)),0,{id:`i${word}`,text:token,done:false});written.set(token,key);}
  else if(what<.75){const i=Math.floor(chance()*now.body.split('\n').length),lines=now.body.split('\n');lines[i]+=token;now.body=lines.join('\n');written.set(token,key);}
  else if(what<.8)now.color=pick(['moss','rose','sky'] as const);
  else if(what<.85&&now.items.length)pick(now.items).done=true;
  else if(what<.9)now.status=pick(['active','archived','trashed'] as const);
  else if(what<.95)now.labels=pick([[],['A'],['A','B'],['B']]);
  else{for(const [token] of written)if(words(now).includes(token))dropped.add(token);write(device,key,null);return;}
  now.pinned&&=now.status==='active';write(device,key,now);
 };
 const lost=()=>chance()<.12?pick(['before','after'] as const):null;
 for(let turn=0;turn<turns;turn++){
  const device=pick(devices);
  if(chance()<.6)act(device);else talk(device,server,lost,()=>{if(chance()<.2)act(device);if(chance()<.15)talk(pick(devices.filter(one=>one!==device)),server,lost);},1+Math.floor(chance()*4));
  if(restores&&chance()<.03)saved={rows:structuredClone([...server.rows]),last:server.last};
  if(restores&&chance()<.02){server.rows=new Map(structuredClone(saved.rows));server.last=saved.last;server.epoch=`e${turn+2}`;}
 }
 for(let round=0;round<4;round++)for(const device of devices)talk(device,server,never);
 const [first,...others]=devices.map(shown);
 for(const other of others)assert.deepEqual(other,first,`world ${seed}: every device shows the same`);
 for(const device of devices)assert.equal([...device.entries.values()].filter(entry=>entry.waiting).length,0,`world ${seed}: nothing waits`);
 const all=words(first);for(const [token] of written)if(!dropped.has(token))assert.ok(all.includes(token),`world ${seed}: ${token} is gone`);
}

/** The server comes back from a backup. A device changes a memo and takes that back, before it could send anything. */
export function undoneAfterRestore([phone,laptop]:Device[]):Server{
 const server=new Server();write(phone,'memo:a',memo({title:'First'}));talk(phone,server,never);
 const rows=structuredClone([...server.rows]),last=server.last;
 write(phone,'memo:a',memo({title:'Second'}));talk(phone,server,never);
 server.rows=new Map(rows);server.last=last;server.epoch='e2';
 // It hears of the restore, and then the connection breaks.
 let step=0;talk(phone,server,()=>++step===2?'before':null);
 write(phone,'memo:a',memo({title:'Third'}));write(phone,'memo:a',memo({title:'Second'}));
 talk(phone,server,never);talk(laptop,server,never);return server;
}
