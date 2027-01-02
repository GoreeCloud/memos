import assert from 'node:assert/strict';
import {execFile} from 'node:child_process';
import {copyFileSync,mkdtempSync,rmSync,statSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join,resolve} from 'node:path';
import {DatabaseSync} from 'node:sqlite';
import {test,type TestContext} from 'node:test';
import {newDevice,write,type Device} from '../core/sync.ts';
import {syncRound,type Exchange} from '../core/sync-api.ts';
import {memo,shown,tools} from '../core/sync-world.ts';

const binary=resolve(process.env.MEMOS_FIXTURE??'./fixture');
const key='memo:a',state='/v1/sync/state',read='/v1/sync/read',send='/v1/sync/write';
const change=(key:string,value:unknown,expect:number|null=null,trail=['first'])=>({key,expect,content:{value,trail}});

// Every call starts a fresh process. Only the test adapter chooses a synthetic subject.
function store(t:TestContext){
 const directory=mkdtempSync(join(tmpdir(),'memos-sync-'));
 t.after(()=>rmSync(directory,{recursive:true,force:true}));
 const file=join(directory,'fixture.sqlite');
 function call(owner:string,path:string,body:unknown={}):Promise<any>{
  return new Promise((accept,reject)=>{
   const child=execFile(binary,[owner,path],{cwd:directory,env:{},timeout:15000,maxBuffer:4194304},(err,out,stderr)=>{
    if(err||stderr)return reject(Error('fixture process failed'));
    try{accept(JSON.parse(out));}catch{reject(Error('invalid fixture reply'));}
   });
   // A denied subject exits before reading stdin. The caller still asserts the 401 reply.
   child.stdin!.on('error',error=>{
    if(owner!=='unknown'||error.code!=='EPIPE')reject(error);
   });
   child.stdin!.end(typeof body==='string'?body:JSON.stringify(body));
  });
 }
 const as=(owner:string):Exchange=>async r=>{
  const reply=await call(owner,r.path,'body' in r?r.body:{});
  if(typeof reply==='number')throw Error('status '+reply);
  return reply;
 };
 const alpha=(path:string,body?:unknown)=>call('alpha',path,body);
 return {as,alpha,call,file};
}
async function drain(d:Device,exchange:Exchange){
 for(let i=0;i<10;i++)if(await syncRound(d,tools,exchange)==='caught-up')return;
 assert.fail('did not converge');
}

test('restart, two disconnected devices, a lost acknowledgement and a conflict',async t=>{
 const {as,file}=store(t),a=newDevice(),b=newDevice(),remote=as('alpha');
 write(a,key,memo());await drain(a,remote);await drain(b,remote);
 assert.equal(statSync(file).mode&0o077,0);
 write(a,key,memo({title:'Café'}));write(b,key,memo({title:'Rain'}));
 await assert.rejects(syncRound(a,tools,async request=>{
  const reply=await remote(request);
  if(request.path===send)throw Error('disconnected');
  return reply;
 }),/disconnected/);
 await drain(b,remote);await drain(a,remote);await drain(b,remote);
 assert.deepEqual(shown(a),shown(b));assert.equal(a.last,3);
 assert.equal(shown(a)[key].title,'Café');
 assert.equal(Object.entries(shown(a)).find(([k])=>k.startsWith('clash:'))?.[1].words.title,'Rain');
});

test('same key and position belong to different accounts, with no owner override',async t=>{
 const {call,alpha}=store(t),{epoch}=await alpha(state);
 const page={epoch,after:0,limit:10};
 assert.equal(await call('unknown',state),401);
 assert.equal(await call('unknown',read,page),401);
 assert.equal(await call('unknown',send,{epoch,changes:[change(key,memo())]}),401);
 assert.equal((await alpha(send,{epoch,changes:[change(key,memo())]})).results[0].position,1);
 assert.deepEqual((await call('beta',read,page)).rows,[]);
 assert.equal(await call('beta',read,{...page,owner:'alpha'}),400);
 assert.equal(await call('beta',send,{epoch,owner:'alpha',changes:[change(key,null,1)]}),400);
 assert.equal((await call('beta',send,{epoch,changes:[change(key,null,1)]})).results[0].reason,'changed');
 const other=memo({title:'Garden'});
 assert.equal((await call('beta',send,{epoch,changes:[change(key,other)]})).results[0].position,1);
 assert.deepEqual((await alpha(read,page)).rows[0].content.value,memo());
 assert.deepEqual((await call('beta',read,page)).rows[0].content.value,other);
});

test('a restored database rejects the old epoch and a new reader restores the deletion',async t=>{
 const {alpha,file,as}=store(t),remote=as('alpha'),a=newDevice(),b=newDevice();
 write(a,key,memo());await drain(a,remote);
 const backup=file+'.copy';copyFileSync(file,backup);
 const epoch=a.epoch;
 write(a,key,null);await drain(a,remote);await drain(b,remote);
 const deleted=(await alpha(read,{epoch,after:0,limit:1})).rows[0];
 assert.equal(deleted.content.value,null);assert.equal(deleted.content.trail.length,2);
 assert.equal((await alpha(send,{epoch,changes:[change(key,memo(),2)]})).results[0].reason,'refused');
 copyFileSync(backup,file);
 const db=new DatabaseSync(file);
 try{db.exec('UPDATE sync_state SET epoch=lower(hex(randomblob(16)))');}finally{db.close();}
 assert.equal(await alpha(read,{epoch,after:0,limit:1}),409);
 assert.equal(await alpha(send,{epoch,changes:[change(key,memo({title:'Stale'}),1)]}),409);
 await drain(b,remote);assert.deepEqual(shown(b),{});
 const restored=(await alpha(read,{epoch:b.epoch,after:0,limit:1})).rows[0];
 assert.equal(restored.position,2);assert.equal(restored.content.value,null);
 assert.ok(restored.content.trail.includes(deleted.content.trail[1]));
});

test('one concurrent writer wins and stale bases receive changed',async t=>{
 const {alpha}=store(t),{epoch}=await alpha(state);
 await alpha(send,{epoch,changes:[change(key,memo())]});
 const replies=await Promise.all(['One','Two'].map(title=>alpha(send,{epoch,changes:[change(key,memo({title}),1,[title,'first'])]})));
 const answers=replies.map(x=>x.results[0]);
 assert.equal(answers.filter(x=>x.ok&&x.position===2).length,1);
 assert.equal(answers.filter(x=>!x.ok&&x.reason==='changed').length,1);
});

test('bad requests are refused without committing the good prefix',async t=>{
 const {alpha}=store(t),{epoch}=await alpha(state),first=change(key,memo());
 const bad=change('memo:b',memo());
 for(const item of [first,{...bad,owner:'beta'},{...bad,key:'settings'},{...bad,expect:0},
  {...bad,key:'memo:../b'},change('memo:b',memo({updatedAt:'2026-02-30T00:00:00Z'})),
  change('memo:b',memo({title:'x'.repeat(241)})),change('memo:b',memo(),null,[]),
  change('memo:b',null,null,Array(25).fill('a')),change('memo:b',{})]){
  assert.equal(await alpha(send,{epoch,changes:[first,item]}),400);
 }
 assert.equal(await alpha(send,'{"epoch":"a","epoch":"b"}'),400);
 assert.equal(await alpha(send,{epoch,changes:Array(201).fill(first)}),400);
 assert.equal(await alpha(send,'x'.repeat(1048577)),413);
 assert.equal(await alpha(read,{epoch,after:0,limit:201}),400);
 assert.deepEqual((await alpha(read,{epoch,after:0,limit:1})).rows,[]);
});

test('bounded pages, per-item results and cursor order',async t=>{
 const {alpha}=store(t),{epoch}=await alpha(state);
 const changes=Array.from({length:200},(_,i)=>change('memo:'+i,memo()));
 const batch=await alpha(send,{epoch,changes});
 assert.deepEqual(batch.results.map(r=>r.position),changes.map((_,i)=>i+1));
 const more=await alpha(send,{epoch,changes:[changes[0],change('draft:new',{text:'in progress'})]});
 assert.deepEqual(more.results,[{key:'memo:0',ok:false,reason:'changed'},{key:'draft:new',ok:true,position:201}]);
 const page=await alpha(read,{epoch,after:0,limit:200});
 assert.equal(page.rows.length,200);assert.equal(page.more,true);
 const end=await alpha(read,{epoch,after:200,limit:200});
 assert.equal(end.rows.length,1);assert.equal(end.rows[0].position,201);assert.equal(end.more,false);
});

test('an unrelated edit survives a restore outside the deletion trail',async t=>{
 const {alpha,as,file}=store(t),remote=as('alpha'),reader=newDevice();
 const {epoch}=await alpha(state);
 await alpha(send,{epoch,changes:[change(key,null,null,['gone','old'])]});await drain(reader,remote);
 const db=new DatabaseSync(file);
 try{
  db.exec('UPDATE sync_state SET epoch=lower(hex(randomblob(16)))');
  db.prepare('UPDATE items SET deleted=0,content=?').run(JSON.stringify({value:memo({title:'Other words'}),trail:['edit','old']}));
 }finally{db.close();}
 await drain(reader,remote);
 assert.equal(shown(reader)[key].title,'Other words');assert.equal(reader.last,1);
});

test('large content pages stop before the response byte cap',async t=>{
 const {alpha}=store(t),{epoch}=await alpha(state);
 for(let i=0;i<6;i++){
  const r=await alpha(send,{epoch,changes:[change('draft:'+i,{text:'x'.repeat(750000)})]});
  assert.equal(r.results[0].position,i+1);
 }
 const first=await alpha(read,{epoch,after:0,limit:200});
 assert.equal(first.more,true);assert.equal(first.rows.length,5);
 const next=await alpha(read,{epoch,after:5,limit:200});
 assert.equal(next.more,false);assert.equal(next.rows[0].position,6);
 assert.equal(await alpha(send,{epoch,changes:[change('draft:big',{text:'x'.repeat(900000)})]}),413);
});

test('the service refuses words that the client would reject or normalize',async t=>{
 const {alpha}=store(t),{epoch}=await alpha(state);
 for(const patch of [{title:'\u00a0Cabin'},{labels:['Rain\u3000']},{title:'',body:'\u2002',items:[]},
  {title:'😀'.repeat(121)},{color:''},{color:'Teal'},{color:'7teal'},{color:'-teal'},{color:'deep sea'},{color:'a'.repeat(21)},{color:'#E66B73'},{color:'#e66b7'},{color:'#e66b733'},{color:'#'},{color:'téal'},{updatedAt:'2025-02-29T00:00:00Z'},{updatedAt:'2026-00-01T00:00:00Z'}]){
  assert.equal(await alpha(send,{epoch,changes:[change(key,memo(patch))]}),400);
 }
 assert.deepEqual((await alpha(read,{epoch,after:0,limit:10})).rows,[]);
});

test('a retry keeps one version and parallel inserts get distinct contiguous positions',async t=>{
 const {alpha}=store(t),{epoch}=await alpha(state);
 const first={epoch,changes:[change(key,memo())]};
 const accepted=await alpha(send,first);
 assert.equal(accepted.results[0].position,1);
 assert.equal((await alpha(send,first)).results[0].reason,'changed');
 const sent=await Promise.all(Array.from({length:12},(_,i)=>
  alpha(send,{epoch,changes:[change('memo:k'+i,memo({title:'Page '+i}))]})));
 const positions=sent.map(reply=>reply.results[0].position).sort((a,b)=>a-b);
 assert.deepEqual(positions,Array.from({length:12},(_,i)=>i+2));
 const page=await alpha(read,{epoch,after:1,limit:200});
 assert.deepEqual(page.rows.map(row=>row.position),positions);
});

test('deletion contains the trail only and a later edit gets its own key',async t=>{
 const {as,alpha}=store(t),remote=as('alpha'),a=newDevice(),b=newDevice();
 write(a,key,memo());await drain(a,remote);await drain(b,remote);
 write(b,key,memo({title:'Keep this edit'}));
 write(a,key,null);await drain(a,remote);await drain(b,remote);await drain(a,remote);
 assert.deepEqual(shown(a),shown(b));assert.equal(Object.keys(shown(a)).length,1);
 assert.equal(Object.values(shown(a))[0].title,'Keep this edit');
 const {rows}=await alpha(read,{epoch:a.epoch,after:0,limit:200});
 assert.equal(rows[0].key,key);assert.equal(rows[0].content.value,null);
 assert.deepEqual(Object.keys(rows[0].content).sort(),['trail','value']);
 assert.notEqual(rows[1].key,key);
});

test('two independent phone libraries converge without replacing either one',async t=>{
 const {as,alpha}=store(t),remote=as('alpha'),first=newDevice(),second=newDevice();
 const left={
  'memo:packing':memo({title:'Packing',pinned:true,labels:['Travel']}),
  'memo:train':memo({title:'Rail tickets',color:'teal',status:'archived',labels:['Travel']}),
  'memo:old':memo({title:'Old list',status:'trashed'}),
  'draft:left':{text:'A draft to finish'}
 };
 const right={
  'memo:plants':memo({title:'Basil',labels:['Garden'],color:'moss'}),
  'memo:seeds':memo({title:'Planting dates',status:'archived',labels:['Garden']}),
  'memo:later':memo({title:'Old list',status:'trashed'}),
  'draft:right':{text:'A second draft'}
 };
 for(const [k,v] of Object.entries(left))write(first,k,v);
 for(const [k,v] of Object.entries(right))write(second,k,v);
 write(first,'labels',{Travel:'sky'});write(second,'labels',{Garden:'moss'});
 // Both first opens start while the other device is also uploading its own data.
 await Promise.all([drain(first,remote),drain(second,remote)]);
 await drain(first,remote);await drain(second,remote);
 const expected={...left,...right,labels:{Travel:'sky',Garden:'moss'}};
 assert.deepEqual(shown(first),expected);assert.deepEqual(shown(second),expected);
 const position=first.last;
 const third=newDevice();await drain(third,remote);assert.deepEqual(shown(third),expected);
 await drain(first,remote);await drain(second,remote);
 assert.deepEqual((await alpha(read,{epoch:first.epoch,after:position,limit:200})).rows,[]);
 for(const device of [first,second,third])assert.ok([...device.entries.values()].every(e=>!e.waiting));
});

test('two first-time imports with one identifier and different words keep both versions',async t=>{
 const remote=store(t).as('alpha'),a=newDevice(),b=newDevice();
 write(a,key,memo({title:'Beach'}));write(b,key,memo({title:'Forest',status:'archived'}));
 await drain(a,remote);await drain(b,remote);await drain(a,remote);
 assert.deepEqual(shown(a),shown(b));assert.equal(shown(a)[key].title,'Beach');
 const saved=Object.entries(shown(a)).find(([k])=>k.startsWith('clash:'))?.[1];
 assert.equal(saved.words.title,'Forest');assert.equal(saved.words.status,'archived');
});

test('a long memo in any script is stored when it fits the limit of the client, and never holds up the others',async t=>{
 const {as,alpha}=store(t),remote=as('alpha');
 // Three, two and four bytes for each character, and characters that JSON has to escape.
 for(const [name,sign,times] of [['cjk','界',1],['latin','é',1],['emoji','🏕',.5],['quotes','"',1],['control','\u0001',1]] as const){
  const a=newDevice(),b=newDevice(),fill=(n:number)=>sign.repeat(n*times);
  write(a,'memo:'+name,memo({body:fill(name==='control'?90_000:100_000),items:Array.from({length:name==='control'?20:180},(_,i)=>({id:'i'+i,text:fill(1000),done:false}))}));
  write(a,'memo:after-'+name,memo());
  await drain(a,remote);await drain(b,remote);
  assert.deepEqual(shown(b)['memo:'+name],shown(a)['memo:'+name],name);assert.ok(shown(b)['memo:after-'+name],name);
 }
 const {epoch}=await alpha(state);
 // One byte over the limit, as the client counts it.
 const room=900_000-Buffer.byteLength(JSON.stringify({value:{text:''},trail:['first']}));
 for(const [over,sign] of [[0,'界'],[1,'界'],[0,'é'],[1,'é'],[0,'x'],[1,'x']] as const){
  const size=Buffer.byteLength(sign),text=sign.repeat(Math.floor(room/size))+'x'.repeat(room%size+over);
  const answer=await alpha(send,{epoch,changes:[change('draft:edge'+over+Buffer.from(sign).toString('hex'),{text})]});
  if(over)assert.equal(answer,413,sign);else assert.equal(answer.results[0].ok,true,sign);
 }
});

test('a color that the service has never heard of is stored and read back',async t=>{
 const {as}=store(t),remote=as('alpha'),a=newDevice(),b=newDevice();
 for(const [k,color] of [['memo:a','future-1'],['memo:b','#e66b73'],['memo:c','deep-sea-2'],['memo:d','a'.repeat(20)]])write(a,k,memo({color}));
 await drain(a,remote);await drain(b,remote);
 assert.deepEqual(shown(b),shown(a));assert.equal(shown(b)['memo:b'].color,'#e66b73');
});
