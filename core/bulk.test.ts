import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,create,revise} from './model.ts';
import {applyBulk,validateSelection,MAX_BULK_MEMOS} from './bulk.ts';
const now='2026-12-15T08:00:00Z';
const memo=()=>create({...blank(),title:'Note',labels:['home']},'a',now);
test('bulk label operations normalize, deduplicate and preserve unchanged revisions',()=>{
 const m=memo();
 assert.equal(applyBulk(m,1,{kind:'add-label',label:' home '},now),m);
 const next=applyBulk(m,1,{kind:'add-label',label:' work '},now);
 assert.deepEqual(next.labels,['home','work']);assert.equal(next.revision,2);
 assert.deepEqual(applyBulk(next,2,{kind:'remove-label',label:'home'},now).labels,['work']);
 assert.throws(()=>applyBulk(m,1,{kind:'add-label',label:' '},now));
});
test('bulk archive, restore, pin and trash obey state rules',()=>{
 const m=applyBulk(memo(),1,{kind:'pin',pinned:true},now);
 const archived=applyBulk(m,2,{kind:'archive'},now);
 assert.equal(archived.status,'archived');assert.equal(archived.pinned,false);
 assert.throws(()=>applyBulk(archived,3,{kind:'pin',pinned:true},now));
 const trashed=applyBulk(archived,3,{kind:'trash'},now);
 assert.throws(()=>applyBulk(trashed,4,{kind:'color',color:'iris'},now));
 assert.equal(applyBulk(trashed,4,{kind:'restore'},now).status,'active');
});
test('bulk selection rejects duplicates, empty batches and oversized batches',()=>{
 assert.throws(()=>validateSelection([]));
 assert.throws(()=>validateSelection([{id:'a',revision:1},{id:'a',revision:2}]));
 assert.throws(()=>validateSelection(Array.from({length:MAX_BULK_MEMOS+1},(_,i)=>({id:'a'+i,revision:1}))));
 assert.doesNotThrow(()=>validateSelection([{id:'a',revision:1}]));
});
test('bulk edit refuses stale selections even when operation would be unchanged',()=>{
 const m=revise(memo(),1,{body:'later'},now);
 assert.throws(()=>applyBulk(m,1,{kind:'add-label',label:'home'},now),/changed/);
});
