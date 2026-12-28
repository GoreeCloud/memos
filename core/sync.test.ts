import assert from 'node:assert/strict';
import {test} from 'node:test';
import {mergeEntries,mergeMemo,mergeText,type Words} from './merge.ts';
import {answered,incoming,isKey,meet,newDevice,outgoing,write,type Change,type Content,type Device,type Result,type Row} from './sync.ts';

const memo=(patch:Partial<Words>={}):Words=>({title:'Cabin',body:'Leave Friday by 2 pm.\nKeys are in the lockbox.',labels:['Travel'],items:[{id:'1',text:'Rain shell',done:false},{id:'2',text:'Boots',done:false}],color:'sky',pinned:false,status:'active',updatedAt:'2026-12-20T08:00:00.000Z',...patch});

test('changes to separate parts are combined',()=>{
 const base=memo(),{memo:both,clash}=mergeMemo(base,memo({color:'rose',labels:['Travel','Family'],items:[{id:'1',text:'Rain shell',done:true},{id:'2',text:'Boots',done:false}]}),memo({title:'Cabin weekend',labels:[],pinned:true,items:[{id:'2',text:'Boots',done:false},{id:'1',text:'Rain shell',done:false},{id:'3',text:'Map',done:false}]}));
 assert.equal(clash,false);
 assert.deepEqual(both,memo({title:'Cabin weekend',color:'rose',labels:['Family'],pinned:true,items:[{id:'2',text:'Boots',done:false},{id:'1',text:'Rain shell',done:true},{id:'3',text:'Map',done:false}]}));
});

test('different lines are combined, the same line is a clash',()=>{
 const base='one\ntwo\nthree';
 assert.equal(mergeText(base,'one!\ntwo\nthree','one\ntwo\nthree!'),'one!\ntwo\nthree!');
 assert.equal(mergeText(base,'one\ntwo\nthree\nmine','one\ntwo\nthree\ntheirs'),'one\ntwo\nthree\ntheirs\nmine','both new lines stay');
 assert.equal(mergeText('','mine','theirs'),'theirs\nmine');
 assert.equal(mergeText(base,'one\nthree','one\ntwo\nthree\nfour'),'one\nthree\nfour');
 assert.equal(mergeText(base,'one\nTWO\nthree','one\n2\nthree'),null);
 assert.equal(mergeText(base,'one\nthree','one\n2\nthree'),null,'removing a line that the other side rewrote');
 assert.equal(mergeText(base,base,'x'),'x');assert.equal(mergeText(base,'x',base),'x');
 const long=Array.from({length:3000},(_,i)=>`line ${i}`);
 assert.equal(mergeText(long.join('\n'),['first',...long].join('\n'),[...long,'last'].join('\n')),['first',...long,'last'].join('\n'));
});

test('after a clash the words of the server stay in the memo, and its arrangement is still combined',()=>{
 const mine=memo({body:'Leave Friday by 4 pm.\nKeys are in the lockbox.',color:'moss'}),theirs=memo({body:'Leave Friday by noon.\nKeys are in the lockbox.'});
 const {memo:kept,clash}=mergeMemo(memo(),mine,theirs);
 assert.equal(clash,true);assert.equal(kept.body,theirs.body);assert.equal(kept.color,'moss');
});

test('writing brings a memo back from the trash of another device, arranging does not',()=>{
 const gone=memo({status:'trashed'});
 assert.equal(mergeMemo(memo(),memo({body:'New words'}),gone).memo.status,'active');
 assert.equal(mergeMemo(memo(),memo({color:'rose'}),gone).memo.status,'trashed');
 assert.equal(mergeMemo(memo(),gone,memo({title:'New name'})).memo.status,'active');
});

test('settings and label colors are combined one by one',()=>{
 assert.deepEqual(mergeEntries({look:'light',row:true},{look:'dark',row:true},{look:'light',row:false,size:'wide'}),{look:'dark',row:false,size:'wide'});
 assert.deepEqual(mergeEntries({a:1,b:1},{b:1},{a:1,b:2}),{b:2},'a color that was taken away stays away');
 assert.deepEqual(mergeEntries(null,{look:'dark',own:1},{look:'light'}),{look:'light',own:1},'on the first meeting the account comes first');
});

// A server in memory, with the promises of the database: one number after the other, a named base, and repeats that do no harm.
class Server{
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
let ids=0;const tools={newId:()=>`n${++ids}`};
// `lost` decides at every step whether the connection breaks: before the server hears it, or before its answer arrives.
function talk(device:Device,server:Server,lost:()=>'before'|'after'|null,between:()=>void=()=>{},limit=3):boolean{
 if(lost())return false;meet(device,server.epoch);
 for(let round=0;round<200;round++){
  for(;;){if(lost())return false;const rows=server.since(device.last,limit);incoming(device,rows,tools);if(rows.length<limit)break;}
  const list=outgoing(device,tools,limit);if(!list.length)return true;
  const sent=structuredClone(list),when=lost();if(when==='before')return false;
  const results=server.apply(sent);between();if(when==='after')return false;
  answered(device,list,results);
 }
 throw Error('It never comes to rest');
}
const never=()=>null,shown=(device:Device)=>Object.fromEntries([...device.entries].filter(([,entry])=>entry.here!==null).map(([key,entry])=>[key,entry.here]).sort(([a],[b])=>(a as string)<(b as string)?-1:1));

test('two devices write without a connection, and both sentences are there afterwards',()=>{
 const server=new Server(),phone=newDevice(),laptop=newDevice();
 write(phone,'memo:a',memo());talk(phone,server,never);talk(laptop,server,never);
 write(phone,'memo:a',memo({body:'Leave Friday by 2 pm.\nKeys are in the lockbox.\nBring wood.'}));
 write(laptop,'memo:a',memo({body:'Call first.\nLeave Friday by 2 pm.\nKeys are in the lockbox.',color:'rose'}));
 talk(phone,server,never);talk(laptop,server,never);talk(phone,server,never);
 assert.deepEqual(shown(phone),{'memo:a':memo({body:'Call first.\nLeave Friday by 2 pm.\nKeys are in the lockbox.\nBring wood.',color:'rose'})});
 assert.deepEqual(shown(phone),shown(laptop));
});

test('the same words changed twice are kept twice, on every device',()=>{
 const server=new Server(),phone=newDevice(),laptop=newDevice();
 write(phone,'memo:a',memo());talk(phone,server,never);talk(laptop,server,never);
 write(phone,'memo:a',memo({title:'By 4'}));write(laptop,'memo:a',memo({title:'By noon'}));
 talk(phone,server,never);talk(laptop,server,never);talk(phone,server,never);
 const all=shown(phone);assert.deepEqual(all,shown(laptop));
 assert.equal((all['memo:a'] as Words).title,'By 4');
 const [key]=Object.keys(all).filter(key=>key.startsWith('clash:'));assert.deepEqual(all[key],{memo:'a',words:memo({title:'By noon'})});
 // Somebody decides on the phone, and the question is gone everywhere.
 write(phone,'memo:a',memo({title:'By noon'}));write(phone,key,null);talk(phone,server,never);talk(laptop,server,never);
 assert.deepEqual(shown(laptop),{'memo:a':memo({title:'By noon'})});
});

test('an answer that got lost is not mistaken for somebody else',()=>{
 const server=new Server(),phone=newDevice(),laptop=newDevice();
 write(phone,'memo:a',memo());talk(phone,server,never);
 write(phone,'memo:a',memo({title:'First'}));let step=0;
 assert.equal(talk(phone,server,()=>++step===3?'after':null),false);
 write(phone,'memo:a',memo({title:'First and more'}));
 // Another device goes on with what arrived.
 talk(laptop,server,never);write(laptop,'memo:a',memo({title:'First',color:'moss'}));talk(laptop,server,never);
 talk(phone,server,never);
 assert.deepEqual(shown(phone),{'memo:a':memo({title:'First and more',color:'moss'})});
});

test('deleted for good stays deleted, but words that somebody just wrote do not disappear',()=>{
 const server=new Server(),phone=newDevice(),laptop=newDevice();
 for(const id of ['a','b','c'])write(phone,`memo:${id}`,memo({title:id}));talk(phone,server,never);talk(laptop,server,never);
 write(phone,'memo:a',null);write(phone,'memo:b',null);write(phone,'memo:c',null);
 write(laptop,'memo:b',memo({title:'b, and more'}));write(laptop,'memo:c',memo({title:'c',color:'rose'}));
 talk(phone,server,never);talk(laptop,server,never);talk(phone,server,never);
 assert.deepEqual(Object.values(shown(phone)).map(value=>(value as Words).title),['b, and more']);assert.deepEqual(shown(phone),shown(laptop));
 // The other way round: the words arrive first.
 write(phone,'memo:d',memo({title:'d'}));talk(phone,server,never);talk(laptop,server,never);
 write(laptop,'memo:d',memo({title:'d2'}));talk(laptop,server,never);write(phone,'memo:d',null);talk(phone,server,never);
 assert.equal((shown(phone)['memo:d'] as Words).title,'d2');
});

test('after a restore the devices bring back what the backup did not have',()=>{
 const server=new Server(),phone=newDevice(),laptop=newDevice();
 for(const id of ['a','b'])write(phone,`memo:${id}`,memo({title:id}));talk(phone,server,never);talk(laptop,server,never);
 const backup=structuredClone([...server.rows]),last=server.last;
 write(phone,'memo:a',memo({title:'a, later'}));write(phone,'memo:b',null);write(phone,'memo:c',memo({title:'c'}));talk(phone,server,never);talk(laptop,server,never);
 const before=shown(phone);
 server.rows=new Map(backup);server.last=last;server.epoch='e2';
 // Another device was away the whole time and knows only the old state.
 talk(laptop,server,never);talk(phone,server,never);talk(laptop,server,never);
 assert.deepEqual(shown(phone),before);assert.deepEqual(shown(laptop),before);assert.equal(server.rows.get('memo:b')!.content.value,null);
});

test('what cannot be read is neither shown nor sent back',()=>{
 const device=newDevice(),trail=['x'];
 incoming(device,[{key:'memo:a',position:1,content:{value:{...memo(),color:'berry'},trail}},{key:'memo:b',position:2,content:{value:memo(),trail:[]} as Content},{key:'other:c',position:3,content:{value:{},trail}},{key:'memo:../d',position:4,content:{value:memo(),trail}},{key:'clash:e',position:5,content:{value:{memo:'a'},trail}},{key:'memo:f',position:6,content:{value:memo(),trail}}],tools);
 assert.deepEqual([...device.entries.keys()],['memo:f']);assert.equal(device.last,6);assert.deepEqual(outgoing(device,tools),[]);
 for(const key of ['memo:','memo','labels:x','constructor','memo:a b'])assert.equal(isKey(key),false,key);
});

// Many small worlds with chance: three devices, broken connections, a server that goes back in time.
function world(seed:number,restores:boolean){
 let state=seed*2654435761>>>0||1;const chance=()=>{state^=state<<13;state>>>=0;state^=state>>>17;state^=state<<5;state>>>=0;return state/4294967296;},pick=<T>(list:readonly T[])=>list[Math.floor(chance()*list.length)];
 const server=new Server(),devices=[newDevice(),newDevice(),newDevice()],written=new Map<string,string>(),dropped=new Set<string>();let word=0,saved={rows:[] as [string,Row][],last:0};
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
 for(let turn=0;turn<60;turn++){
  const device=pick(devices);
  if(chance()<.6)act(device);else talk(device,server,lost,()=>{if(chance()<.2)act(device);},1+Math.floor(chance()*4));
  if(restores&&chance()<.03)saved={rows:structuredClone([...server.rows]),last:server.last};
  if(restores&&chance()<.02){server.rows=new Map(structuredClone(saved.rows));server.last=saved.last;server.epoch=`e${turn+2}`;}
 }
 for(let round=0;round<4;round++)for(const device of devices)talk(device,server,never);
 const [first,...others]=devices.map(shown);
 for(const other of others)assert.deepEqual(other,first,`world ${seed}: every device shows the same`);
 for(const device of devices)assert.equal([...device.entries.values()].filter(entry=>entry.waiting).length,0,`world ${seed}: nothing waits`);
 const all=words(first);for(const [token] of written)if(!dropped.has(token))assert.ok(all.includes(token),`world ${seed}: ${token} is gone`);
}
test('three devices, broken connections and chance: they end the same, and no word is lost',()=>{for(let seed=1;seed<=1500;seed++)world(seed,false);});
test('the same with a server that comes back from backups',()=>{for(let seed=1;seed<=1500;seed++)world(seed,true);});
