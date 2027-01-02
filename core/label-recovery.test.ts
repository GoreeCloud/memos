import 'fake-indexeddb/auto';
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {createMemoStore} from '../apps/web/store.ts';
import {createRecoveryWriter,encodeRecoveryBundle,parseRecoveryBundle} from './recovery.ts';
import {createRecoveryManifest,parseManifest,verifyRecoverySet} from './recovery-set.ts';
import {createPartitionWriter} from './partition.ts';
import {encryptRecoverySet} from './encrypted-set.ts';

const phone=JSON.parse(readFileSync(new URL('../android/app/src/test/resources/phone-backup.json',import.meta.url),'utf8'));
const travel={name:'Travel',color:'sky',updatedAt:'2026-12-27T07:00:00.000Z'};
const extra={...travel,name:'Other',color:'#302011'};
const source=JSON.stringify({...phone,labels:[travel,extra]});
const only=(labels:unknown)=>JSON.stringify({...phone,memos:[],history:[],drafts:[],labels});
const fresh=()=>createMemoStore(crypto.randomUUID());

test('Android appearances survive encoding and exact UTF-8 byte limits',()=>{
 const row={...travel,name:'Été'};
 const bundle=parseRecoveryBundle(only([row]));
 assert.deepEqual(parseRecoveryBundle(encodeRecoveryBundle(bundle)),bundle);
 const writer=createRecoveryWriter();writer.append('labels',row);
 assert.equal(Buffer.byteLength(writer.finish()),writer.size());
 const small=createRecoveryWriter(writer.size()-1);
 const before=small.finish();
 assert.equal(small.tryAppendBundle(bundle),false);
 assert.throws(()=>small.append('labels',row));
 assert.equal(small.finish(),before);
 const exact=createRecoveryWriter(writer.size());
 assert.ok(exact.tryAppendBundle(bundle));assert.equal(exact.finish(),writer.finish());
});

test('invalid appearances fail before writing',async()=>{
 const s=fresh();
 try{
  for(const labels of [null,{},[travel,travel],[{...travel,name:' '}],[{...travel,color:'!'}],
   [{...travel,updatedAt:'yesterday'}],Array(10001).fill(travel)]){
   await assert.rejects(s.restoreBackup(JSON.stringify({...phone,labels})));
  }
  assert.deepEqual(await s.all(),[]);
 }finally{await s.close();}
});

test('full export keeps local colors and a selection never leaks unrelated names',async()=>{
 const s=fresh();
 try{
  const local={...travel,color:'moss'};
  await s.restoreBackup(only([local]));await s.restoreBackup(source);await s.close();
  const full=parseRecoveryBundle(await s.exportBackup());
  assert.deepEqual(full.labels,[extra,local]);
  const selected=await s.exportSelectedBackup([full.memos.find(m=>m.id==='cabin-1')!]);
  assert.deepEqual(parseRecoveryBundle(selected).labels,[local]);
  assert.ok(!JSON.stringify(parseRecoveryBundle(await s.exportDraftBackup()).labels??[]).includes('Other'));
 }finally{await s.close();}
});

test('late draft conflict and repeat import leave all stores unchanged',async()=>{
 const s=fresh();
 try{
  await s.restoreBackup(JSON.stringify({...phone,memos:[],history:[]}));
  const before=await s.exportBackup();
  await assert.rejects(s.restoreBackup(source));
  assert.equal(await s.exportBackup(),before);
  const notes=JSON.stringify({...phone,drafts:[],labels:[travel]});
  await s.restoreBackup(notes);
  const saved=await s.exportBackup();
  await assert.rejects(s.restoreBackup(notes));assert.equal(await s.exportBackup(),saved);
 }finally{await s.close();}
});

test('multipart and encrypted recovery retain appearances, rejecting duplicate names across parts',async()=>{
 const a=fresh(),b=fresh();
 try{
  await a.restoreBackup(source);
  const parts=await a.exportPartitionedBackup();
  const pass=crypto.randomUUID();
  await b.restoreEncryptedSet(await encryptRecoverySet('roundtrip',parts,pass),pass);
  assert.equal(await b.exportBackup(),await a.exportBackup());
  const writer=createPartitionWriter(220);
  writer.appendGroup(only([travel]));writer.appendGroup(only([travel]));
  const split=writer.finish();assert.equal(split.length,2);
  const manifest=await createRecoveryManifest('duplicate',split);
  const files=parseManifest(manifest).parts.map((p,i)=>({name:p.name,source:split[i].source}));
  await assert.rejects(verifyRecoverySet(manifest,files),/Duplicate/);
 }finally{await a.close();await b.close();}
});

test('upgrade from version 3 preserves notes, history and drafts before accepting colors',async()=>{
 const name=crypto.randomUUID();
 await new Promise<void>((resolve,reject)=>{
  const req=indexedDB.open(name,3);
  req.onupgradeneeded=()=>{
   const db=req.result;
   const memos=db.createObjectStore('memos',{keyPath:'id'});
   const history=db.createObjectStore('history',{keyPath:['id','revision']});
   history.createIndex('memo','id');
   const drafts=db.createObjectStore('drafts',{keyPath:'id'});
   for(const row of phone.memos)memos.add(row);
   for(const row of phone.history)history.add(row);
   for(const row of phone.drafts)drafts.add(row);
  };
  req.onsuccess=()=>{req.result.close();resolve();};req.onerror=()=>reject(req.error);
 });
 const s=createMemoStore(name);
 try{
  await s.restoreBackup(only([travel]));
  const bundle=parseRecoveryBundle(await s.exportBackup());
  assert.deepEqual(bundle.labels,[travel]);
  // IndexedDB returns key order. Compare every field without relying on JSON property order.
  const byKey=(a:{id:string;revision?:number},b:{id:string;revision?:number})=>
   a.id.localeCompare(b.id)||(a.revision??0)-(b.revision??0);
  for(const key of ['memos','history','drafts'] as const)
   assert.deepEqual(bundle[key]?.slice().sort(byKey),phone[key].slice().sort(byKey));
 }finally{await s.close();}
});
