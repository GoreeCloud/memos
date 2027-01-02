import {same} from './merge.ts';
import {answered,incoming,isKey,LIST,meet,outgoing,readContent,type Change,type Device,type Result,type Row,type Tools} from './sync.ts';

// One authenticated account per device store. No URL, token, timer or network access here.
// The adapter must bound bytes before decoding, discard non-200 replies and cancel on sign-out.
export type Request =
 | {path:'/v1/sync/state'}
 | {path:'/v1/sync/read';body:{epoch:string;after:number;limit:number}}
 | {path:'/v1/sync/write';body:{epoch:string;changes:Change[]}};
export type Exchange=(request:Request)=>Promise<unknown>;
const running=new WeakSet<Device>();
const bytes=(value:unknown)=>new TextEncoder().encode(JSON.stringify(value)).length;
const position=(n:unknown):n is number=>typeof n==='number'&&Number.isSafeInteger(n)&&n>0;
function check(ok:unknown):asserts ok{if(!ok)throw Error('Invalid sync response');}
function fields(value:unknown,...names:string[]):asserts value is Record<string,unknown>{
 check(value&&typeof value==='object'&&!Array.isArray(value)&&Object.keys(value).length===names.length&&names.every(k=>Object.hasOwn(value,k)));
}

function valid(key:string,content:Row['content']){
 const read=readContent(key,content);
 return key!=='settings'&&read!==null&&same(read,content);
}

function page(value:unknown,epoch:string,after:number):{rows:Row[];more:boolean}{
 fields(value,'epoch','rows','more');
 check(value.epoch===epoch&&Array.isArray(value.rows)&&value.rows.length<=LIST&&typeof value.more==='boolean');
 check(!value.more||value.rows.length>0);
 const seen=new Set<string>();
 for(const row of value.rows){
  fields(row,'key','position','content');
  check(isKey(row.key)&&!seen.has(row.key)&&position(row.position)&&row.position>after);
  fields(row.content,'value','trail');
  check(bytes(row.content)<=900_000&&valid(row.key,row.content as Row['content']));
  after=row.position;seen.add(row.key);
 }
 return {rows:value.rows,more:value.more};
}

function results(value:unknown,epoch:string,list:Change[],last:number):Result[]{
 fields(value,'epoch','results');
 check(value.epoch===epoch&&Array.isArray(value.results)&&value.results.length===list.length);
 for(const [i,result] of value.results.entries()){
  check(result?.key===list[i].key);
  if(result.ok===true){
   fields(result,'key','ok','position');
   check(position(result.position)&&result.position>last);
   last=result.position;
  }else{
   fields(result,'key','ok','reason');
   check(result.ok===false&&(result.reason==='changed'||result.reason==='refused'));
  }
 }
 return value.results;
}

/** Read one page and, only when caught up, send one bounded batch. Repeat on 'more'.
 * Use a fresh round after a disconnect or epoch conflict. Pause on a refusal: what still waits then cannot be sent as it is. */
export async function syncRound(device:Device,tools:Tools,exchange:Exchange,signal?:AbortSignal):Promise<'more'|'caught-up'|'refused'>{
 if(running.has(device))throw Error('Sync already running');
 running.add(device);
 try{
  signal?.throwIfAborted();
  const state=await exchange({path:'/v1/sync/state'});
  signal?.throwIfAborted();
  fields(state,'epoch');
  const epoch=state.epoch;
  check(typeof epoch==='string'&&/^[A-Za-z0-9_-]{1,128}$/.test(epoch));
  const after=device.epoch===epoch?device.last:0;
  const reply=await exchange({path:'/v1/sync/read',body:{epoch,after,limit:LIST}});
  signal?.throwIfAborted();
  check(bytes(reply)<=4_194_304);
  const {rows,more}=page(reply,epoch,after);
  meet(device,epoch);
  incoming(device,rows,tools);
  if(more)return 'more';

  let size=bytes({epoch,changes:[]}),stuck=false;
  const changes=outgoing(device,tools,LIST,(change,index)=>{
   // It stays on this device and does not hold up the others.
   if(bytes(change.content)>900_000||!isKey(change.key)||!valid(change.key,change.content)){stuck=true;return 'skip';}
   const next=size+bytes(change)+(index?1:0);
   if(next>1_048_576)return 'stop';
   size=next;return 'take';
  });
  if(!changes.length)return stuck?'refused':'caught-up';
  const response=await exchange({path:'/v1/sync/write',body:{epoch,changes:structuredClone(changes)}});
  signal?.throwIfAborted();
  const answers=results(response,epoch,changes,device.last);
  answered(device,changes,answers);
  return answers.some(a=>!a.ok&&a.reason==='refused')?'refused':'more';
 }finally{running.delete(device);}
}
