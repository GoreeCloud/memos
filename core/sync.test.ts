import assert from 'node:assert/strict';
import {test} from 'node:test';
import {mergeEntries,mergeMemo,mergeText,type Words} from './merge.ts';
import {incoming,isKey,newDevice,outgoing,write,type Content} from './sync.ts';
import {memo,never,Server,shown,talk,tools,undoneAfterRestore,world} from './sync-world.ts';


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
 assert.equal(mergeMemo(memo(),gone,memo({status:'trashed',color:'rose'})).memo.status,'trashed','both put it in the trash');
});

test('settings and label colors are combined one by one',()=>{
 assert.deepEqual(mergeEntries({look:'light',row:true},{look:'dark',row:true},{look:'light',row:false,size:'wide'}),{look:'dark',row:false,size:'wide'});
 assert.deepEqual(mergeEntries({a:1,b:1},{b:1},{a:1,b:2}),{b:2},'a color that was taken away stays away');
 assert.deepEqual(mergeEntries(null,{look:'dark',own:1},{look:'light'}),{look:'light',own:1},'on the first meeting the account comes first');
});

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

test('after a restore, a change that was taken back does not hide that the server is behind',()=>{
 const devices=[newDevice(),newDevice()],server=undoneAfterRestore(devices);
 assert.equal((server.rows.get('memo:a')!.content.value as {title:string}).title,'Second');
 for(const device of devices)assert.deepEqual(shown(device),{'memo:a':memo({title:'Second'})});
});

test('what cannot be read is neither shown nor sent back',()=>{
 const device=newDevice(),trail=['x'];
 incoming(device,[{key:'memo:a',position:1,content:{value:{...memo(),color:'Berry!'},trail}},{key:'memo:b',position:2,content:{value:memo(),trail:[]} as Content},{key:'other:c',position:3,content:{value:{},trail}},{key:'memo:../d',position:4,content:{value:memo(),trail}},{key:'clash:e',position:5,content:{value:{memo:'a'},trail}},{key:'memo:f',position:6,content:{value:memo(),trail}}],tools);
 assert.deepEqual([...device.entries.keys()],['memo:f']);assert.equal(device.last,6);assert.deepEqual(outgoing(device,tools),[]);
 for(const key of ['memo:','memo','labels:x','constructor','memo:a b'])assert.equal(isKey(key),false,key);
});

test('three devices, broken connections and chance: they end the same, and no word is lost',()=>{for(let seed=1;seed<=1500;seed++)world(seed,false);});
test('the same with a server that comes back from backups',()=>{for(let seed=1;seed<=1500;seed++)world(seed,true);});

test('a device that only saw the deletion protects it after a restore',()=>{
 const server=new Server(),writer=newDevice(),reader=newDevice();
 write(writer,'memo:a',memo());talk(writer,server,never);
 const backup=structuredClone(server.rows);
 write(writer,'memo:a',null);talk(writer,server,never);
 talk(reader,server,never);
 assert.deepEqual(outgoing(reader,tools),[]);
 server.epoch='e2';server.rows=backup;server.last=1;
 assert.ok(talk(reader,server,never));
 assert.equal(server.rows.get('memo:a')!.content.value,null);
 assert.equal(reader.entries.get('memo:a')!.here,null);
 assert.deepEqual(outgoing(reader,tools),[]);
});

test('a deletion does not cover an unrelated edit after a restore',()=>{
 const reader=newDevice(),server=new Server();
 server.rows.set('memo:a',{key:'memo:a',position:2,content:{value:null,trail:['gone','old']}});
 server.last=2;talk(reader,server,never);
 server.epoch='e2';server.last=1;
 server.rows.set('memo:a',{key:'memo:a',position:1,content:{value:memo({title:'New words'}),trail:['edit','old']}});
 assert.ok(talk(reader,server,never));
 assert.deepEqual(shown(reader),{'memo:a':memo({title:'New words'})});
 assert.equal(server.last,1);
});
