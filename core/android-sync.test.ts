import assert from 'node:assert/strict';
import {readFileSync,writeFileSync} from 'node:fs';
import {test} from 'node:test';
import {mergeEntries,mergeMemo,mergeText,readWords,type Words} from './merge.ts';
import {newDevice} from './sync.ts';
import {diaries,memo,startIds,undoneAfterRestore,world,type Diary} from './sync-world.ts';

// The Android app has the same rules in Kotlin. Both answer these examples, so they cannot drift apart.
// After a change on purpose: UPDATE_EXAMPLES=1 node --test core/android-sync.test.ts
function examples(texts:number,memos:number,worlds:readonly number[],turns:number){
 let state=20261227;const chance=()=>{state^=state<<13;state>>>=0;state^=state>>>17;state^=state<<5;state>>>=0;return state/4294967296;},pick=<T>(list:readonly T[])=>list[Math.floor(chance()*list.length)];
 const change=(lines:readonly string[])=>{const out=[...lines];for(let i=Math.floor(chance()*3);i>0;i--){const at=Math.floor(chance()*(out.length+1));if(chance()<.5)out.splice(at,0,pick(['new','','one','é 🏕️']));else if(chance()<.5)out.splice(at,1);else if(at<out.length)out[at]+=pick(['!','?']);}return out;};
 const text=Array.from({length:texts},()=>{const base=Array.from({length:Math.floor(chance()*6)},()=>pick(['one','two','three','']));const [b,m,t]=[base,change(base),change(base)].map(lines=>lines.join('\n'));return [b,m,t,mergeText(b,m,t)];});
 const move=(from:Words):Words=>{
  const now=structuredClone(from);
  for(let i=1+Math.floor(chance()*3);i>0;i--){const what=chance(),items=now.items;
   if(what<.2)now.body=change(now.body.split('\n')).join('\n');else if(what<.3)now.title=pick(['Cabin','Cabin weekend','']);
   else if(what<.4)now.labels=pick([[],['Travel'],['Travel','Family'],['Été']]);else if(what<.5)now.color=pick(['neutral','iris','moss','sand','sky','rose'] as const);
   else if(what<.6)now.status=pick(['active','archived','trashed'] as const);else if(what<.65)now.pinned=!now.pinned;
   else if(what<.7)now.updatedAt=pick(['2026-12-21T08:00:00Z','2026-12-21T08:00:00.5Z','2026-12-19T23:59:59.999Z']);
   else if(what<.8)items.splice(Math.floor(chance()*(items.length+1)),0,{id:`i${Math.floor(chance()*1e6)}`,text:pick(['Map','Wood']),done:chance()<.5});
   else if(items.length){const at=Math.floor(chance()*items.length);if(what<.85)items[at].done=!items[at].done;else if(what<.9)items[at].text+='!';else if(what<.95)items.splice(at,1);else items.push(...items.splice(at,1));}
  }
  now.pinned&&=now.status==='active';return now;
 };
 const merge=Array.from({length:memos},()=>{const base=chance()<.2?move(memo()):memo(),known=chance()<.12?null:base,mine=move(base),theirs=chance()<.05?structuredClone(mine):move(base);return [known,mine,theirs,mergeMemo(known,mine,theirs)];});
 const few=()=>Object.fromEntries(['look','row','size','text'].filter(()=>chance()<.6).map(key=>[key,pick(['light','dark',true,false,null,{deep:[1,'a']}])]));
 const entries=Array.from({length:60},()=>{const [base,mine,theirs]=[chance()<.15?null:few(),few(),few()];return [base,mine,theirs,mergeEntries(base,mine,theirs)];});
 const read=([{},{title:' Cabin '},{color:'berry'},{color:'#e66b73'},{color:'a'.repeat(20)},{color:'a'.repeat(21)},{color:'Berry'},{color:'#E66B73'},{color:'#e66b7'},{color:'7berry'},{color:''},{color:1},{status:'gone'},{pinned:1},{pinned:true,status:'trashed'},{labels:['a','a',' ']},{labels:[1]},{items:[{id:'1',text:'x'}]},{items:[{id:'1',text:'x',done:false,extra:1}]},{items:[{id:'1',text:'x',done:false},{id:'1',text:'y',done:false}]},{updatedAt:'2026-02-30T08:00:00Z'},{updatedAt:'2026-12-20'},{updatedAt:1},{body:null},{title:'x'.repeat(241)},{title:'',body:' ',items:[]},{extra:1}] as object[]).map(patch=>{const value={...memo(),...patch};return [value,readWords(value)];});
 const devices=[0,...worlds].flatMap(seed=>{
  startIds();const group=seed?[newDevice(),newDevice(),newDevice()]:[newDevice(),newDevice()];for(const device of group)diaries.set(device,{calls:[],ids:[]});
  if(seed)world(seed,seed%2===1,group,turns);else undoneAfterRestore(group);
  return group.map(device=>{const {calls,ids}=diaries.get(device) as Diary;diaries.delete(device);return {ids,calls,end:{epoch:device.epoch,last:device.last,entries:[...device.entries].map(([key,{here,server,waiting}])=>({key,here,position:server?.position??null,trail:server?.content.trail??null,waiting}))}};});
 });
 return {text,merge,entries,read,devices};
}
const file=process.env.EXAMPLES_FILE??new URL('../android/app/src/test/resources/sync-examples.json',import.meta.url);

test('the examples for the Android app show what the web app does today',()=>{
 const many=process.env.EXAMPLES_FILE,now=many?examples(20_000,40_000,Array.from({length:1200},(_,i)=>i+1),60):examples(120,140,[51,139,180,219,287,311,342,377],34);
 if(many||process.env.UPDATE_EXAMPLES)writeFileSync(file,`{\n${Object.entries(now).map(([name,rows])=>`${JSON.stringify(name)}:[\n${rows.map(row=>JSON.stringify(row)).join(',\n')}\n]`).join(',\n')}\n}\n`);
 assert.deepEqual(JSON.parse(readFileSync(file,'utf8')),JSON.parse(JSON.stringify(now)));
 // They have to contain what matters: clashes, deletions, refusals and a server that went back in time.
 const all=JSON.stringify(now.devices);
 for(const part of ['"clash:','"value":null','"reason":"changed"','["meet","e1"]'])assert.ok(all.includes(part),part);
 assert.match(all,/\["meet","e(?!1")\d+"\]/);
 assert.ok(now.merge.some(row=>(row[3] as {clash:boolean}).clash)&&now.text.some(row=>row[3]===null));
});
