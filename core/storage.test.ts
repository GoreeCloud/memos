import 'fake-indexeddb/auto';
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createMemoStore} from '../apps/web/store.ts';
import {blank,create,exportJSON} from './model.ts';
const fresh=()=>createMemoStore('test-'+crypto.randomUUID());
test('transaction commits note and history together; reopen preserves data',async()=>{
 const name='test-'+crypto.randomUUID(),a=createMemoStore(name);
 await a.add({...blank(),title:'first'});const [m]=await a.all();
 await a.update(m,{body:'second'});await a.close();const b=createMemoStore(name);
 assert.equal((await b.all())[0].body,'second');assert.deepEqual((await b.history(m.id)).map(v=>v.revision),[2,1]);await b.close();
});
test('concurrent stale write is rejected and creates no spurious history',async()=>{
 const s=fresh();await s.add({...blank(),title:'one'});const [m]=await s.all();
 const outcomes=await Promise.allSettled([s.update(m,{body:'A'}),s.update(m,{body:'B'})]);
 assert.equal(outcomes.filter(o=>o.status==='fulfilled').length,1);assert.equal((await s.history(m.id)).length,2);await s.close();
});
test('a label changes on every memo and draft in one step, or on none',async()=>{
 const s=fresh(),named=async(title:string)=>(await s.all()).find(m=>m.title===title)!,labels=async()=>[(await named('one')).labels,(await named('two')).labels];
 await s.add({...blank(),title:'one',labels:['Home']});await s.add({...blank(),title:'two',labels:['Garden','Home']});const one=await named('one');
 const draft=await s.saveDraft({...one,body:'later'},{id:one.id,revision:1});
 const undo=await s.changeLabel('Home','Garden');assert.deepEqual(await labels(),[['Garden'],['Garden']]);assert.deepEqual((await s.all()).map(m=>m.revision),[2,2]);
 assert.deepEqual((await s.listDrafts()).map(d=>[d.id,d.draft.labels,d.target?.revision]),[[draft.id,['Garden'],2]]);assert.equal((await s.history(one.id)).length,2);
 await s.restoreLabels(undo);assert.deepEqual(await labels(),[['Home'],['Garden','Home']]);assert.deepEqual((await s.listDrafts()).map(d=>[d.draft.labels,d.target?.revision]),[[['Home'],3]]);
 const before=await s.all();await assert.rejects(s.changeLabel('Home','x'.repeat(81)));assert.deepEqual(await s.all(),before);assert.equal((await s.history(one.id)).length,3);await s.close();
});
test('restore old snapshot as a new revision',async()=>{
 const s=fresh();await s.add({...blank(),title:'old'});const [m]=await s.all();
 await s.update(m,{title:'new'});const [latest]=await s.all();await s.restoreRevision(latest,1);
 const [restored]=await s.all();assert.equal(restored.title,'old');assert.equal(restored.revision,3);assert.deepEqual((await s.history(m.id)).map(v=>v.revision),[3,2,1]);await s.close();
});
test('backup restore is atomic and refuses existing IDs',async()=>{
 const s=fresh();await s.add({...blank(),title:'existing'});const [m]=await s.all();
 const other=create({...blank(),title:'another'},'another','2026-12-15T08:00:00Z');
 await assert.rejects(s.restoreBackup(exportJSON([other,m])));assert.deepEqual(await s.all(),[m]);assert.deepEqual(await s.history(other.id),[]);
 await s.restoreBackup(exportJSON([other]));assert.equal((await s.all()).length,2);assert.deepEqual(await s.history(other.id),[other]);await s.close();
});
test('v1 migration preserves current revision and seeds history',async()=>{
 const name='v1-'+crypto.randomUUID(),m={...create({...blank(),title:'prior'},'prior','2026-12-15T08:00:00Z'),revision:4};
 await new Promise<void>((resolve,reject)=>{const r=indexedDB.open(name,1);r.onupgradeneeded=()=>{r.result.createObjectStore('memos',{keyPath:'id'}).add(m);};r.onsuccess=()=>{r.result.close();resolve();};r.onerror=()=>reject(r.error);});
 const s=createMemoStore(name);assert.deepEqual(await s.all(),[m]);assert.deepEqual(await s.history(m.id),[m]);await s.close();
});

test('history-inclusive recovery roundtrip across two databases',async()=>{
 const a=fresh(),b=fresh();
 await a.add({...blank(),title:'original'});const [m]=await a.all();
 await a.update(m,{title:'second',pinned:true});const [second]=await a.all();
 await a.update(second,{status:'archived'});
 const bundle=await a.exportBackup();await b.restoreBackup(bundle);
 assert.deepEqual(await b.all(),await a.all());assert.deepEqual(await b.history(m.id),await a.history(m.id));
 await assert.rejects(b.restoreBackup(bundle));
 assert.deepEqual(await b.history(m.id),await a.history(m.id));
 await a.close();await b.close();
});
test('history-inclusive import collision rolls back new notes and history',async()=>{
 const a=fresh(),b=fresh();
 await a.add({...blank(),title:'shared identity'});const [m]=await a.all();
 await b.restoreBackup(exportJSON([m]));await a.update(m,{title:'newer'});await a.add({...blank(),title:'other'});
 const bundle=await a.exportBackup();
 await assert.rejects(b.restoreBackup(bundle));assert.deepEqual(await b.all(),[m]);assert.deepEqual(await b.history(m.id),[m]);
 const other=(await a.all()).find(n=>n.id!==m.id)!;assert.deepEqual(await b.history(other.id),[]);
 await a.close();await b.close();
});

test('bulk update creates history only for changed notes',async()=>{
 const s=fresh();await s.add({...blank(),title:'one',labels:['work']});await s.add({...blank(),title:'two'});
 const before=await s.all();assert.equal(await s.bulkUpdate(before.map(m=>({id:m.id,revision:m.revision})),{kind:'add-label',label:'work'}),1);
 const after=await s.all();for(const m of after){assert.deepEqual(m.labels,['work']);assert.equal((await s.history(m.id)).length,m.title==='one'?1:2);}
 await s.close();
});
test('bulk stale revision aborts all memo and history changes',async()=>{
 const s=fresh();await s.add({...blank(),title:'one'});await s.add({...blank(),title:'two'});const before=await s.all();
 await s.update(before[1],{title:'edited elsewhere'});const latest=await s.all();
 await assert.rejects(s.bulkUpdate(before.map(m=>({id:m.id,revision:m.revision})),{kind:'color',color:'iris'}),/changed/);
 assert.deepEqual(await s.all(),latest);assert.equal((await s.history(before[0].id)).length,1);
 await s.close();
});
test('bulk missing memo aborts whole transaction',async()=>{
 const s=fresh();await s.add({...blank(),title:'existing'});const [m]=await s.all();
 await assert.rejects(s.bulkUpdate([{id:m.id,revision:m.revision},{id:'absent',revision:1}],{kind:'archive'}),/no longer exists/);
 assert.deepEqual(await s.all(),[m]);assert.deepEqual(await s.history(m.id),[m]);await s.close();
});
test('bulk label limit failure leaves every note unchanged',async()=>{
 const s=fresh();await s.add({...blank(),title:'ordinary'});await s.add({...blank(),title:'full',labels:Array.from({length:32},(_,i)=>'label'+i)});
 const before=await s.all();await assert.rejects(s.bulkUpdate(before.map(m=>({id:m.id,revision:m.revision})),{kind:'add-label',label:'new'}),/limit/);
 assert.deepEqual(await s.all(),before);for(const m of before)assert.equal((await s.history(m.id)).length,1);await s.close();
});

test('draft checkpoint survives database reopen without creating a memo',async()=>{
 const name='draft-'+crypto.randomUUID(),a=createMemoStore(name);
 const draft={...blank(),title:' unfinished ',items:[{id:'item',text:'',done:false}]};
 const record=await a.saveDraft(draft,null);await a.close();const b=createMemoStore(name);
 assert.deepEqual(await b.listDrafts(),[record]);assert.deepEqual(await b.all(),[]);
 await b.removeDraft(record);assert.deepEqual(await b.listDrafts(),[]);await b.close();
});
test('draft checkpoints are independent and retain exact original revisions',async()=>{
 const s=fresh();await s.add({...blank(),title:'original'});const [m]=await s.all();
 const a=await s.saveDraft({...blank(),title:'edit one'},{id:m.id,revision:m.revision});
 const b=await s.saveDraft({...blank(),title:'edit two'},{id:m.id,revision:m.revision});
 await s.update(m,{title:'updated'});assert.notEqual(a.id,b.id);
 assert.deepEqual(new Set((await s.listDrafts()).map(x=>x.id)),new Set([a.id,b.id]));
 assert.deepEqual(a.target,{id:m.id,revision:1});assert.equal((await s.history(m.id)).length,2);await s.close();
});
test('v2 migration retains current notes and history while creating draft store',async()=>{
 const name='v2-'+crypto.randomUUID(),m=create({...blank(),title:'existing'},'existing','2026-12-15T08:00:00Z');
 await new Promise<void>((resolve,reject)=>{const req=indexedDB.open(name,2);req.onupgradeneeded=()=>{
  req.result.createObjectStore('memos',{keyPath:'id'}).add(m);
  const history=req.result.createObjectStore('history',{keyPath:['id','revision']});history.createIndex('memo','id');history.add(m);
 };req.onsuccess=()=>{req.result.close();resolve();};req.onerror=()=>reject(req.error);});
 const s=createMemoStore(name);assert.deepEqual(await s.all(),[m]);assert.deepEqual(await s.history(m.id),[m]);assert.deepEqual(await s.listDrafts(),[]);
 await s.saveDraft(blank(),null);assert.equal((await s.listDrafts()).length,1);await s.close();
});
test('draft limit holds across concurrent saves and never evicts earlier checkpoints',async()=>{
 const s=fresh();
 for(let i=0;i<49;i++)await s.saveDraft({...blank(),title:'draft '+i},null);
 const result=await Promise.allSettled([s.saveDraft(blank(),null),s.saveDraft(blank(),null)]);
 assert.equal(result.filter(r=>r.status==='fulfilled').length,1);assert.equal((await s.listDrafts()).length,50);
 assert.ok((await s.listDrafts()).some(d=>d.draft.title==='draft 0'));await s.close();
});

test('automatic draft updates one record and preserves manual checkpoints',async()=>{
 const s=fresh(),manual=await s.saveDraft({...blank(),title:'manual'},null);
 const first=await s.saveAutomaticDraft({...blank(),title:'first'},null,'auto-1',0);
 const second=await s.saveAutomaticDraft({...blank(),title:'latest'},null,'auto-1',first.generation!);
 assert.equal(second.generation,2);assert.equal((await s.listDrafts()).length,2);
 assert.deepEqual((await s.listDrafts()).find(x=>x.id===manual.id),manual);
 assert.equal((await s.listDrafts()).find(x=>x.id==='auto-1')?.draft.title,'latest');await s.close();
});
test('competing automatic writes reject stale generations and never recreate a removed checkpoint',async()=>{
 const s=fresh(),first=await s.saveAutomaticDraft(blank(),null,'auto-1',0);
 const results=await Promise.allSettled([s.saveAutomaticDraft({...blank(),title:'a'},null,first.id,1),s.saveAutomaticDraft({...blank(),title:'b'},null,first.id,1)]);
 assert.equal(results.filter(r=>r.status==='fulfilled').length,1);
 await s.removeDraft((await s.listDrafts())[0]);await assert.rejects(s.saveAutomaticDraft(blank(),null,first.id,2),/removed/);
 assert.deepEqual(await s.listDrafts(),[]);await s.close();
});
test('automatic draft can update at capacity without evicting another checkpoint',async()=>{
 const s=fresh(),first=await s.saveAutomaticDraft(blank(),null,'auto-1',0);
 for(let i=0;i<49;i++)await s.saveDraft({...blank(),title:'draft '+i},null);
 await assert.rejects(s.saveAutomaticDraft(blank(),null,'auto-2',0),/limit/);
 await s.saveAutomaticDraft({...blank(),title:'latest'},null,first.id,1);
 assert.equal((await s.listDrafts()).length,50);assert.ok((await s.listDrafts()).some(x=>x.draft.title==='draft 0'));await s.close();
});

test('draft-inclusive recovery roundtrip preserves all three stores',async()=>{
 const a=fresh(),b=fresh();
 await a.add({...blank(),title:'memo'});const [m]=await a.all();
 await a.saveDraft({...blank(),title:'manual'},null);
 await a.saveAutomaticDraft({...blank(),title:'auto edit'},{id:m.id,revision:m.revision},'auto-1',0);
 await a.update(m,{title:'newer'});
 await b.restoreBackup(await a.exportBackup());
 assert.deepEqual(await b.all(),await a.all());assert.deepEqual(await b.history(m.id),await a.history(m.id));assert.deepEqual(await b.listDrafts(),await a.listDrafts());
 await a.close();await b.close();
});
test('draft ID collision rolls back imported notes and history',async()=>{
 const a=fresh(),b=fresh();
 await a.add({...blank(),title:'new note'});
 await a.saveAutomaticDraft({...blank(),title:'imported'},null,'auto-1',0);
 await b.saveAutomaticDraft({...blank(),title:'existing'},null,'auto-1',0);
 const before=await b.listDrafts();const [m]=await a.all();
 await assert.rejects(b.restoreBackup(await a.exportBackup()));
 assert.deepEqual(await b.all(),[]);assert.deepEqual(await b.history(m.id),[]);assert.deepEqual(await b.listDrafts(),before);
 await a.close();await b.close();
});
test('combined draft capacity rejection preserves every existing record',async()=>{
 const a=fresh(),b=fresh();
 await a.add({...blank(),title:'incoming'});
 await a.saveDraft({...blank(),title:'incoming draft'},null);
 for(let i=0;i<50;i++)await b.saveDraft({...blank(),title:'draft '+i},null);
 const before=await b.listDrafts();await assert.rejects(b.restoreBackup(await a.exportBackup()),/limit/);
 assert.deepEqual(await b.all(),[]);assert.deepEqual(await b.listDrafts(),before);
 await a.close();await b.close();
});

test('blocked database upgrade does not migrate after rejection; deliberate retry succeeds',{timeout:5000},async()=>{
 const name='blocked-'+crypto.randomUUID();
 const old=await new Promise<IDBDatabase>((resolve,reject)=>{
  const req=indexedDB.open(name,2);
  req.onupgradeneeded=()=>{req.result.createObjectStore('memos',{keyPath:'id'});const history=req.result.createObjectStore('history',{keyPath:['id','revision']});history.createIndex('memo','id');};
  req.onsuccess=()=>resolve(req.result);req.onerror=()=>reject(req.error);
 });
 const s=createMemoStore(name);
 try{await assert.rejects(s.all(),/blocked by another tab/);}finally{old.close();}
 const check=await new Promise<IDBDatabase>((resolve,reject)=>{
  const req=indexedDB.open(name,2);req.onsuccess=()=>resolve(req.result);req.onerror=()=>reject(req.error);
 });
 assert.equal(check.version,2);assert.equal(check.objectStoreNames.contains('drafts'),false);check.close();
 assert.deepEqual(await s.all(),[]);await s.saveDraft({...blank(),title:'retry'},null);
 assert.equal((await s.listDrafts()).length,1);await s.close();
});

test('stale checkpoint removal cannot delete a newer automatic draft',async()=>{
 const name='draft-cas-'+crypto.randomUUID(),a=createMemoStore(name),b=createMemoStore(name);
 const first=await a.saveAutomaticDraft({...blank(),title:'old'},null,'auto-1',0);
 const newer=await b.saveAutomaticDraft({...blank(),title:'new'},null,first.id,1);
 await assert.rejects(a.removeDraft(first),/changed/);
 assert.deepEqual(await a.listDrafts(),[newer]);
 await a.removeDraft(newer);assert.deepEqual(await b.listDrafts(),[]);
 await assert.rejects(b.removeDraft(newer),/removed/);await a.close();await b.close();
});
test('memo update uses the patch and target captured when operation starts',async()=>{
 const s=fresh();await s.add({...blank(),title:'original'});const [m]=await s.all();
 const patch={labels:['saved']};const pending=s.update(m,patch);patch.labels[0]='modified';m.id='changed';m.revision=50;
 await pending;assert.deepEqual((await s.all())[0].labels,['saved']);await s.close();
});

test('oversized recovery export fails without changing stored notes or revisions',{timeout:15000},async()=>{
 const s=fresh();
 try{
  const body='x'.repeat(100000);
  for(let i=0;i<170;i++)await s.add({...blank(),title:'note '+i,body});
  await assert.rejects(s.exportBackup(),/byte limit/);
  const notes=await s.all();assert.equal(notes.length,170);
  assert.equal((await s.history(notes[0].id))[0].body,body);
 }finally{await s.close();}
});

import {parseRecoveryBundle} from './recovery.ts';

test('selected recovery includes only chosen notes and all their available revisions',async()=>{
 const a=fresh(),b=fresh();
 try{
  await a.add({...blank(),title:'selected'});await a.add({...blank(),title:'excluded'});
  const selected=(await a.all()).find(m=>m.title==='selected')!;
  await a.update(selected,{body:'revised'});await a.saveDraft({...blank(),title:'unfinished'},null);
  const latest=(await a.all()).find(m=>m.id===selected.id)!;
  const source=await a.exportSelectedBackup([{id:latest.id,revision:latest.revision}]);
  const bundle=parseRecoveryBundle(source);
  assert.deepEqual(bundle.memos,[latest]);assert.deepEqual(bundle.history, (await a.history(latest.id)).reverse());
  assert.deepEqual(bundle.drafts,[]);
  await b.restoreBackup(source);assert.deepEqual(await b.all(),[latest]);assert.deepEqual(await b.history(latest.id),await a.history(latest.id));
 }finally{await a.close();await b.close();}
});
test('selected recovery rejects stale, missing and duplicate targets without modifying data',async()=>{
 const s=fresh();try{
  await s.add({...blank(),title:'original'});const [m]=await s.all();
  await s.update(m,{title:'updated'});const before=await s.all();
  await assert.rejects(s.exportSelectedBackup([{id:m.id,revision:m.revision}]),/changed or is unavailable/);
  await assert.rejects(s.exportSelectedBackup([{id:'absent',revision:1}]),/changed or is unavailable/);
  await assert.rejects(s.exportSelectedBackup([before[0],before[0]]),/duplicate/);
  await assert.rejects(s.exportSelectedBackup([]),/Select/);
  assert.deepEqual(await s.all(),before);
 }finally{await s.close();}
});
test('draft-only recovery preserves original draft targets without importing their notes',async()=>{
 const a=fresh(),b=fresh();try{
  await a.add({...blank(),title:'original'});const [m]=await a.all();
  const saved=await a.saveDraft({...blank(),title:'unfinished edit'},{id:m.id,revision:m.revision});
  const source=await a.exportDraftBackup();const bundle=parseRecoveryBundle(source);
  assert.deepEqual(bundle,{memos:[],history:[],drafts:[saved]});
  await b.restoreBackup(source);assert.deepEqual(await b.all(),[]);assert.deepEqual(await b.listDrafts(),[saved]);
 }finally{await a.close();await b.close();}
});
test('large collection can be recovered through disjoint selected bundles',{timeout:15000},async()=>{
 const a=fresh(),b=fresh();try{
  const body='x'.repeat(100000);
  for(let i=0;i<170;i++)await a.add({...blank(),title:'note '+i,body});
  const notes=await a.all();await assert.rejects(a.exportBackup(),/byte limit/);
  for(const group of [notes.slice(0,85),notes.slice(85)]){
   const source=await a.exportSelectedBackup(group);
   await b.restoreBackup(source);
  }
  assert.deepEqual(await b.all(),notes);
  assert.deepEqual(await b.history(notes[0].id),await a.history(notes[0].id));
 }finally{await a.close();await b.close();}
});

test('automatic multipart recovery uses one snapshot and restores every note, revision and draft',{timeout:15000},async()=>{
 const a=fresh(),b=fresh();try{
  const body='x'.repeat(100000);
  for(let i=0;i<170;i++)await a.add({...blank(),title:'memo '+i,body});
  const notes=await a.all();await a.update(notes[0],{title:'revised'});
  const saved=await a.saveDraft({...blank(),title:'unfinished'},null);
  const parts=await a.exportPartitionedBackup();
  assert.ok(parts.length>1);
  assert.equal(parts.reduce((n,p)=>n+p.memos,0),170);
  assert.equal(parts.reduce((n,p)=>n+p.revisions,0),171);
  assert.equal(parts.reduce((n,p)=>n+p.drafts,0),1);
  for(const part of parts){assert.equal(new TextEncoder().encode(part.source).length,part.bytes);assert.ok(part.bytes<=32*1024*1024);await b.restoreBackup(part.source);}
  assert.deepEqual(await b.all(),await a.all());assert.deepEqual(await b.listDrafts(),[saved]);
  for(const memo of notes)assert.deepEqual(await b.history(memo.id),await a.history(memo.id));
 }finally{await a.close();await b.close();}
});

test('multipart recovery rejects orphan history rather than silently excluding it',async()=>{
 const name='orphan-'+crypto.randomUUID(),s=createMemoStore(name);
 try{
  await s.add({...blank(),title:'valid'});await s.close();
  const db=await new Promise<IDBDatabase>((resolve,reject)=>{const req=indexedDB.open(name,3);req.onsuccess=()=>resolve(req.result);req.onerror=()=>reject(req.error);});
  try{
   await new Promise<void>((resolve,reject)=>{
    const tx=db.transaction('history','readwrite');tx.objectStore('history').add(create({...blank(),title:'orphan'},'orphan','2026-12-15T08:00:00Z'));tx.oncomplete=()=>resolve();tx.onabort=()=>reject(tx.error);
   });
  }finally{db.close();}
  await assert.rejects(s.exportPartitionedBackup(),/orphaned history/);
  assert.equal((await s.all()).length,1);assert.equal((await s.history('orphan')).length,1);
 }finally{await s.close();}
});

import {createRecoveryManifest,parseManifest} from './recovery-set.ts';
async function makeSet(groups:string[]){
 const parts=groups.map(source=>({source,bytes:new TextEncoder().encode(source).length,memos:0,revisions:0,drafts:0}));
 const manifest=await createRecoveryManifest('test-batch',parts);
 const files=parseManifest(manifest).parts.map((p,i)=>({name:p.name,source:groups[i]}));
 return {manifest,files};
}
test('verified multipart restore commits notes and drafts together',async()=>{
 const a=fresh(),b=fresh();try{
  await a.add({...blank(),title:'one'});await a.add({...blank(),title:'two'});
  const [m,n]=await a.all();await a.update(m,{body:'revision'});
  const notes=await a.all();await a.saveDraft({...blank(),title:'draft'},null);
  const {manifest,files}=await makeSet([await a.exportSelectedBackup([notes.find(x=>x.id===m.id)!]),await a.exportSelectedBackup([n]),await a.exportDraftBackup()]);
  await b.restoreRecoverySet(manifest,files.reverse());
  assert.deepEqual(await b.all(),notes);assert.deepEqual(await b.history(m.id),await a.history(m.id));assert.deepEqual(await b.listDrafts(),await a.listDrafts());
 }finally{await a.close();await b.close();}
});
test('collision in later verified part rolls back earlier notes and revisions',async()=>{
 const a=fresh(),b=fresh();try{
  await a.add({...blank(),title:'one'});await a.add({...blank(),title:'two'});
  const [m,n]=await a.all(),first=await a.exportSelectedBackup([m]),second=await a.exportSelectedBackup([n]);
  await b.restoreBackup(second);
  const {manifest,files}=await makeSet([first,second]);
  await assert.rejects(b.restoreRecoverySet(manifest,files));
  assert.deepEqual(await b.all(),[n]);assert.deepEqual(await b.history(m.id),[]);assert.deepEqual(await b.history(n.id),await a.history(n.id));
 }finally{await a.close();await b.close();}
});

import {encryptRecovery,decryptRecovery} from './encrypted-recovery.ts';
test('encrypted recovery roundtrip restores exact notes, revisions and drafts without writing on authentication failure',async()=>{
 const a=fresh(),b=fresh(),password='synthetic backup test passphrase';try{
  await a.add({...blank(),title:'private',body:'Unicode café'});const [memo]=await a.all();
  await a.update(memo,{body:'revised'});await a.saveDraft({...blank(),body:'unfinished'},null);
  const encrypted=await encryptRecovery(await a.exportBackup(),password);
  await assert.rejects(async()=>b.restoreBackup(await decryptRecovery(encrypted,'wrong test passphrase')),/authenticate/);
  assert.deepEqual(await b.all(),[]);assert.deepEqual(await b.listDrafts(),[]);
  await b.restoreBackup(await decryptRecovery(encrypted,password));
  assert.deepEqual(await b.all(),await a.all());assert.deepEqual(await b.history(memo.id),await a.history(memo.id));assert.deepEqual(await b.listDrafts(),await a.listDrafts());
 }finally{await a.close();await b.close();}
});

import {encryptRecoverySet} from './encrypted-set.ts';
test('encrypted multipart restoration authenticates every file before any write and rolls back late conflicts',async()=>{
 const a=fresh(),b=fresh(),c=fresh(),password='synthetic recovery set passphrase';
 try{
  await a.add({...blank(),title:'one'});await a.add({...blank(),title:'two'});
  const [m,n]=await a.all();await a.update(m,{body:'changed'});await a.saveDraft({...blank(),title:'saved draft'},null);
  const latest=(await a.all()).find(x=>x.id===m.id)!;
  const groups=[await a.exportSelectedBackup([latest]),await a.exportSelectedBackup([n]),await a.exportDraftBackup()];
  const files=await encryptRecoverySet('batch',groups.map(source=>({source,bytes:new TextEncoder().encode(source).length,memos:0,revisions:0,drafts:0})),password);
  const corrupt=files[files.length-1].data.slice();corrupt[corrupt.length-1]^=1;
  await assert.rejects(b.restoreEncryptedSet([...files.slice(0,-1),{name:files[files.length-1].name,data:corrupt}],password),/authenticate/);
  assert.deepEqual(await b.all(),[]);assert.deepEqual(await b.listDrafts(),[]);
  await c.restoreBackup(groups[1]);
  await assert.rejects(c.restoreEncryptedSet(files,password));
  assert.deepEqual(await c.all(),[n]);assert.deepEqual(await c.history(m.id),[]);assert.deepEqual(await c.listDrafts(),[]);
  await b.restoreEncryptedSet(files,password);
  assert.deepEqual(await b.all(),await a.all());assert.deepEqual(await b.history(m.id),await a.history(m.id));assert.deepEqual(await b.listDrafts(),await a.listDrafts());
 }finally{await a.close();await b.close();await c.close();}
});

test('capture commit retires only its automatic checkpoint and preserves manual drafts',async()=>{
 const s=fresh();try{
  const original={...blank(),title:'unfinished'};
  const manual=await s.saveDraft(original,null);
  const auto=await s.saveAutomaticDraft(original,null,'auto-capture',0);
  const result=await s.commitCapture({...original,title:'final'},null,auto);
  assert.equal(result.retiredDraftId,auto.id);
  assert.equal(result.memo.title,'final');
  assert.deepEqual(await s.all(),[result.memo]);
  assert.deepEqual(await s.history(result.memo.id),[result.memo]);
  assert.deepEqual(await s.listDrafts(),[manual]);
 }finally{await s.close();}
});
test('capture commit keeps newer automatic checkpoints and never consumes a manual checkpoint',async()=>{
 const s=fresh();try{
  const draft={...blank(),title:'old'};
  const old=await s.saveAutomaticDraft(draft,null,'auto-newer',0);
  const newer=await s.saveAutomaticDraft({...draft,title:'newer'},null,old.id,1);
  const manual=await s.saveDraft(draft,null);
  assert.equal((await s.commitCapture(draft,null,old)).retiredDraftId,undefined);
  assert.equal((await s.commitCapture(draft,null,manual)).retiredDraftId,undefined);
  assert.deepEqual(new Set((await s.listDrafts()).map(x=>x.id)),new Set([newer.id,manual.id]));
 }finally{await s.close();}
});
test('stale edit failure preserves the automatic checkpoint and existing revision history',async()=>{
 const s=fresh();try{
  await s.add({...blank(),title:'original'});const [memo]=await s.all();
  const target={id:memo.id,revision:memo.revision},draft={...blank(),title:'editing'};
  const auto=await s.saveAutomaticDraft(draft,target,'auto-edit',0);
  await s.update(memo,{title:'changed elsewhere'});
  const before=await s.all(),history=await s.history(memo.id);
  await assert.rejects(s.commitCapture(draft,target,auto),/changed elsewhere/);
  assert.deepEqual(await s.all(),before);assert.deepEqual(await s.history(memo.id),history);assert.deepEqual(await s.listDrafts(),[auto]);
 }finally{await s.close();}
});
test('successful edit retires its exact checkpoint while retaining earlier memo revisions',async()=>{
 const s=fresh();try{
  await s.add({...blank(),title:'original'});const [memo]=await s.all();
  const target={id:memo.id,revision:memo.revision},draft={...blank(),title:'edited'};
  const auto=await s.saveAutomaticDraft(draft,target,'auto-edit',0);
  const result=await s.commitCapture(draft,target,auto);
  assert.equal(result.memo.revision,2);assert.equal(result.retiredDraftId,auto.id);
  assert.deepEqual(await s.history(memo.id),[result.memo,memo]);assert.deepEqual(await s.listDrafts(),[]);
 }finally{await s.close();}
});

test('permanent deletion removes a trashed memo with its whole history',async()=>{
 const s=fresh();await s.add({...blank(),title:'gone'});await s.add({...blank(),title:'stays'});
 const gone=(await s.all()).find(m=>m.title==='gone')!;await s.update(gone,{status:'trashed'});
 const trashed=(await s.all()).find(m=>m.id===gone.id)!;
 assert.equal(await s.purge([{id:trashed.id,revision:trashed.revision}]),1);
 assert.deepEqual((await s.all()).map(m=>m.title),['stays']);assert.deepEqual(await s.history(gone.id),[]);
 assert.equal((await s.history((await s.all())[0].id)).length,1);await s.close();
});
test('permanent deletion refuses active or changed memos and then removes nothing',async()=>{
 const s=fresh();await s.add({...blank(),title:'a'});await s.add({...blank(),title:'b'});
 const [first,second]=await s.all();await s.update(first,{status:'trashed'});
 const trashed=(await s.all()).find(m=>m.id===first.id)!;
 await assert.rejects(s.purge([{id:trashed.id,revision:trashed.revision},{id:second.id,revision:second.revision}]),/Only memos in the trash/);
 await assert.rejects(s.purge([{id:trashed.id,revision:1}]),/changed/);
 assert.equal((await s.all()).length,2);assert.equal((await s.history(first.id)).length,2);await s.close();
});
