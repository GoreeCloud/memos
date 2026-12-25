import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createPartitionWriter} from './partition.ts';
import {encodeRecoveryBundle,parseRecoveryBundle} from './recovery.ts';
import {blank,create} from './model.ts';
const group=(id:string)=>{const memo=create({...blank(),title:id,body:'x'.repeat(250)},id,'2026-12-15T08:00:00Z');return encodeRecoveryBundle({memos:[memo],history:[memo],drafts:[]});};
test('partitioning keeps each note with its history and obeys exact part limits',()=>{
 const a=group('a'),b=group('b'),max=new TextEncoder().encode(a).length;
 const writer=createPartitionWriter(max);
 writer.appendGroup(a);writer.appendGroup(b);
 const parts=writer.finish();assert.equal(parts.length,2);
 assert.deepEqual(parts.map(p=>parseRecoveryBundle(p.source).memos[0].id),['a','b']);
 assert.ok(parts.every(p=>p.memos===1&&p.revisions===1&&p.bytes<=max));
});
test('partition writer rejects oversized groups and aggregate budgets',()=>{
 const a=group('a'),b=group('b'),max=new TextEncoder().encode(a).length;
 assert.throws(()=>createPartitionWriter(max-1).appendGroup(a),/group exceeds/);
 const total=createPartitionWriter(max,max);
 total.appendGroup(a);assert.throws(()=>total.appendGroup(b),/total export limit/);
 const count=createPartitionWriter(max,128*1024*1024,1);
 count.appendGroup(a);assert.throws(()=>count.appendGroup(b),/total export limit/);
});
test('empty collection has a valid independently restorable empty bundle',()=>{
 const parts=createPartitionWriter().finish();assert.equal(parts.length,1);
 assert.deepEqual(parseRecoveryBundle(parts[0].source),{memos:[],history:[],drafts:[]});
});
