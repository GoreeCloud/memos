import assert from 'node:assert/strict';
import {test} from 'node:test';
import {readFileSync} from 'node:fs';
import {newDevice,write,type Device} from './sync.ts';
import {syncRound,type Exchange} from './sync-api.ts';
import {memo,Server,shown,tools} from './sync-world.ts';

const spec=JSON.parse(readFileSync(new URL('../docs/sync.openapi.json',import.meta.url),'utf8'));
const schema=spec.components.schemas;
const key='memo:a';
const row={key,position:1,content:{value:memo(),trail:['first']}};
const fresh=()=>{const d=newDevice();write(d,key,memo());return d;};
const transport=(s:Server):Exchange=>async request=>{
 const op=spec.paths[request.path][request.path.endsWith('state')?'get':'post'];
 assert.ok(op.responses['200']);
 const epoch=s.epoch;
 if(request.path==='/v1/sync/state')return {epoch};
 assert.equal(request.body.epoch,epoch);
 if(request.path==='/v1/sync/read'){
  const rows=s.since(request.body.after,request.body.limit+1);
  return {epoch,rows:rows.slice(0,request.body.limit),more:rows.length>request.body.limit};
 }
 assert.ok(Buffer.byteLength(JSON.stringify(request.body))<=1048576);
 return {epoch,results:s.apply(request.body.changes)};
};
async function drain(d:Device,s:Server){
 for(let i=0;i<10;i++)if(await syncRound(d,tools,transport(s))==='caught-up')return;
 assert.fail('did not converge');
}

test('the contract scopes every route and lists only Memos keys',()=>{
 assert.equal(spec.openapi,'3.1.0');
 assert.deepEqual(spec.security,[{session:[]},{accessToken:[]}]);
 assert.equal(schema.Write.properties.changes.maxItems,200);
 assert.equal(schema.Content.properties.trail.maxItems,24);
 for(const path of Object.values(spec.paths))for(const op of Object.values(path)){
  assert.ok(!Object.hasOwn(op,'security'));
  for(const status of [401,403,429])assert.ok(op.responses[status]);
 }
 const pattern=new RegExp(schema.Key.pattern);
 for(const k of [key,'labels','draft:b','clash:c'])assert.ok(pattern.test(k));
 for(const k of ['settings','memo:','memo:a/b','memo:two words'])assert.ok(!pattern.test(k));
 JSON.parse(JSON.stringify(spec),(k,v)=>{
  if(k==='$ref')assert.ok(v.split('/').slice(1).reduce((x,p)=>x[p],spec));
  return v;
 });
});

test('two offline edits to the same words survive a lost answer',async()=>{
 const s=new Server(),a=fresh(),b=newDevice();
 await drain(a,s);await drain(b,s);
 write(a,key,memo({title:'Snow'}));write(b,key,memo({title:'Rain'}));
 await assert.rejects(syncRound(a,tools,async req=>{
  const reply=await transport(s)(req);
  if(req.path.endsWith('write'))throw Error('offline');
  return reply;
 }),/offline/);
 await drain(b,s);await drain(a,s);await drain(b,s);
 assert.deepEqual(shown(a),shown(b));
 assert.equal(s.last,3);
 const clash=Object.entries(shown(a)).find(([k])=>k.startsWith('clash:'));
 assert.equal(shown(a)[key].title,'Snow');assert.equal(clash?.[1].words.title,'Rain');
});

test('a restore after deletion is safe even with only the new reader left',async()=>{
 const s=new Server(),a=fresh(),b=newDevice();
 await drain(a,s);const backup=structuredClone(s.rows);
 write(a,key,null);await drain(a,s);await drain(b,s);
 s.rows=backup;s.last=1;s.epoch='e2';await drain(b,s);
 assert.deepEqual(shown(b),{});assert.equal(s.rows.get(key)?.content.value,null);
});

test('bad pages never advance the cursor or replace local data',async()=>{
 const a=fresh(),before=structuredClone(a);
 const good={epoch:'e1',more:false,rows:[row]};
 for(const patch of [{epoch:'old'},{more:true,rows:[]},{rows:[row,row]},
  {rows:[row,{...row,position:2}]},{rows:[row,{...row,key:'memo:b',content:{value:{},trail:[]},position:2}]},
  {rows:[{...row,position:2**53}]},{rows:[{...row,key:'settings'}]},{owner:'someone'}]){
  await assert.rejects(syncRound(a,tools,async r=>r.path.endsWith('state')?{epoch:'e1'}:{...good,...patch}),/Invalid sync response/);
  assert.deepEqual(a,before);
 }
});

test('a malformed, mismatched or partial answer settles nothing',async()=>{
 const ok={key,ok:true,position:1};
 for(const results of [[],[ok],[ok,ok],[ok,{key:'memo:b',ok:true,position:1}],[ok,{key:'memo:b',ok:false,reason:'other'}]]){
  const a=fresh(),s=new Server();write(a,'memo:b',memo());
  await assert.rejects(syncRound(a,tools,async r=>r.path.endsWith('write')?{epoch:s.epoch,results}:transport(s)(r)));
  for(const e of a.entries.values()){assert.ok(e.waiting);assert.equal(e.server,null);}
 }
});

test('a delayed answer from before a restore cannot settle the new round',async()=>{
 const a=fresh(),s=new Server();
 await assert.rejects(syncRound(a,tools,async r=>r.path.endsWith('write')?
  {epoch:'stale',results:[{key,ok:true,position:100}]}:transport(s)(r)));
 assert.ok(a.entries.get(key)?.waiting);
 await drain(a,s);assert.equal(s.last,1);
});

test('overlapping rounds are refused and an edit during a write stays queued',async()=>{
 const s=new Server(),a=fresh();
 await syncRound(a,tools,async req=>{
  if(req.path.endsWith('write')){
   await assert.rejects(syncRound(a,tools,transport(s)),/already running/);
   write(a,key,memo({body:'Later'}));
  }
  return transport(s)(req);
 });
 assert.ok(a.entries.get(key)?.waiting);await drain(a,s);
 assert.deepEqual(s.rows.get(key)?.content.value,memo({body:'Later'}));
});

test('200 changes per page, and no write until the last page',async()=>{
 const a=newDevice(),b=newDevice(),s=new Server();
 for(let i=0;i<201;i++)write(a,'memo:'+i,memo());
 await syncRound(a,tools,transport(s));assert.equal(s.last,200);
 await drain(a,s);write(b,'memo:b',memo());
 await syncRound(b,tools,transport(s));assert.equal(b.last,200);assert.equal(s.last,201);
 await drain(b,s);assert.equal(s.last,202);
});

test('UTF-8 limits split batches without marking unsent changes as sent',async()=>{
 const a=newDevice(),s=new Server();
 for(const k of ['draft:a','draft:b'])write(a,k,{text:'界'.repeat(180000)});
 await syncRound(a,tools,transport(s));
 assert.equal(s.last,1);assert.deepEqual(a.entries.get('draft:b')?.sent,[]);
 await drain(a,s);assert.equal(s.last,2);
 write(a,'draft:c',{text:'界'.repeat(300000)});
 assert.equal(await syncRound(a,tools,transport(s)),'refused');
 assert.equal(s.last,2);assert.ok(a.entries.get('draft:c')?.waiting);assert.deepEqual(a.entries.get('draft:c')?.sent,[]);
});

test('a refusal pauses further attempts without dropping the local memo',async()=>{
 const s=new Server(),a=fresh();
 assert.equal(await syncRound(a,tools,async r=>r.path.endsWith('write')?
  {epoch:s.epoch,results:[{key,ok:false,reason:'refused'}]}:transport(s)(r)),'refused');
 assert.equal(a.entries.get(key)?.waiting,true);assert.deepEqual(shown(a)[key],memo());
});

test('sign-out cancels a late page or acknowledgement',async()=>{
 for(const stage of ['state','read','write']){
  const a=fresh(),s=new Server(),controller=new AbortController();
  await assert.rejects(syncRound(a,tools,async req=>{
   const reply=await transport(s)(req);
   if(req.path.endsWith(stage))controller.abort();
   return reply;
  },controller.signal),{name:'AbortError'});
  assert.ok(a.entries.get(key)?.waiting);assert.equal(a.entries.get(key)?.server,null);
  assert.equal(s.last,stage==='write'?1:0);
 }
});

test('an intervening writer forces a new read before retry',async()=>{
 const a=fresh(),b=fresh(),s=new Server();
 write(b,key,memo({title:'New title'}));
 await syncRound(a,tools,async r=>{
  if(r.path.endsWith('write'))await drain(b,s);
  return transport(s)(r);
 });
 assert.equal(s.last,1);assert.ok(a.entries.get(key)?.waiting);
 await drain(a,s);await drain(b,s);assert.deepEqual(shown(a),shown(b));
 assert.equal(Object.keys(shown(a)).length,2);
});

test('an invalid local memo or setting never reaches the transport',async()=>{
 for(const k of [key,'settings','bad']){
  const a=newDevice(),s=new Server();write(a,k,{unexpected:true});
  assert.equal(await syncRound(a,tools,transport(s)),'refused');
  assert.equal(s.last,0);assert.deepEqual(a.entries.get(k)?.sent,[]);assert.ok(a.entries.get(k)?.waiting);
 }
});

test('a memo that is too large to send does not hold up the others, and goes once it is shorter',async()=>{
 const a=newDevice(),b=newDevice(),s=new Server(),line='界'.repeat(1000);
 const large=memo({body:'界'.repeat(100_000),items:Array.from({length:300},(_,i)=>({id:'i'+i,text:line,done:false}))});
 write(a,'memo:large',large);for(let i=0;i<250;i++)write(a,'memo:'+i,memo());
 const said:string[]=[];for(let i=0;i<4;i++)said.push(await syncRound(a,tools,transport(s)));
 assert.deepEqual(said,['more','more','refused','refused']);
 assert.equal(s.rows.size,250);assert.ok(!s.rows.has('memo:large'));
 assert.deepEqual([...a.entries].filter(([,entry])=>entry.waiting).map(([k])=>k),['memo:large']);
 assert.deepEqual(shown(a)['memo:large'],large);
 write(a,'memo:large',memo({title:'Shorter'}));await drain(a,s);await drain(b,s);
 assert.deepEqual(shown(b),shown(a));assert.equal(Object.keys(shown(b)).length,251);
});

test('an accepted write cannot skip another key written just before it',async()=>{
 const a=fresh(),s=new Server();
 await syncRound(a,tools,async r=>{
  if(r.path.endsWith('write'))s.apply([{key:'memo:b',expect:null,content:{value:memo({title:'Earlier'}),trail:['other']}}]);
  return transport(s)(r);
 });
 assert.equal(s.last,2);assert.equal(a.last,0);
 await drain(a,s);assert.equal(shown(a)['memo:b'].title,'Earlier');assert.equal(a.last,2);
});

test('a failed session check stops the round before any memo is offered',async()=>{
 const a=fresh(),before=structuredClone(a);
 for(const code of [401,403,429,503]){
  const paths:string[]=[];
  await assert.rejects(syncRound(a,tools,async r=>{paths.push(r.path);throw Error(String(code));}),new RegExp(String(code)));
  assert.deepEqual(paths,['/v1/sync/state']);assert.deepEqual(a,before);
 }
});

test('a new color does not stop an older device, and comes back from it unharmed',async()=>{
 const s=new Server(),newer=newDevice(),older=newDevice();
 write(newer,key,memo({color:'future-1'}));write(newer,'memo:b',memo({color:'#e66b73'}));write(newer,'memo:c',memo());
 await drain(newer,s);await drain(older,s);
 assert.deepEqual(shown(older),shown(newer));assert.equal(Object.keys(shown(older)).length,3);
 // The older one writes in the memo while the newer one picks another color.
 write(older,key,memo({color:'future-1',title:'Cabin weekend'}));write(newer,key,memo({color:'future-2'}));
 await drain(older,s);await drain(newer,s);await drain(older,s);
 for(const device of [older,newer])assert.deepEqual(shown(device)[key],memo({color:'future-2',title:'Cabin weekend'}));
 write(older,key,memo({color:'moss',title:'Cabin weekend'}));await drain(older,s);await drain(newer,s);
 assert.equal(shown(newer)[key].color,'moss');
});
