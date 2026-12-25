import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,create,revise} from './model.ts';
import {makeCheckpoint,checkpointTarget,nextAutomaticCheckpoint} from './capture.ts';
const now='2026-12-15T08:00:00Z';
test('checkpoint preserves unfinished whitespace, labels and empty checklist rows without aliasing',()=>{
 const draft={...blank(),title:'  unfinished ',labels:['',' home '],items:[{id:'a',text:'',done:false}]};
 const checkpoint=makeCheckpoint(draft,null,'checkpoint-1',now);
 assert.deepEqual(checkpoint.draft,draft);checkpoint.draft.items[0].done=true;assert.equal(draft.items[0].done,false);
 assert.deepEqual(checkpointTarget(checkpoint,[]),{kind:'new'});
});
test('checkpoint accepts a blank draft, but rejects oversized or malformed data',()=>{
 assert.doesNotThrow(()=>makeCheckpoint(blank(),null,'blank-1',now));
 assert.throws(()=>makeCheckpoint({...blank(),body:'x'.repeat(100001)},null,'a',now));
 assert.throws(()=>makeCheckpoint({...blank(),items:[{id:'a',text:'',done:false},{id:'a',text:'',done:false}]},null,'a',now));
 assert.throws(()=>makeCheckpoint(blank(),{id:'a',revision:0},'a',now));
});
test('resume requires exact target revision and never silently overwrites changed or trashed notes',()=>{
 const m=create({...blank(),title:'original'},'memo-1',now);
 const checkpoint=makeCheckpoint({...blank(),title:'edited'},{id:m.id,revision:m.revision},'draft-1',now);
 assert.deepEqual(checkpointTarget(checkpoint,[m]),{kind:'edit',memo:m});
 assert.deepEqual(checkpointTarget(checkpoint,[revise(m,1,{title:'other'},now)]),{kind:'conflict'});
 assert.deepEqual(checkpointTarget(checkpoint,[{...m,status:'trashed'}]),{kind:'conflict'});
 assert.deepEqual(checkpointTarget(checkpoint,[]),{kind:'conflict'});
});

test('automatic checkpoints require exact generations and retain the original target',()=>{
 const first=nextAutomaticCheckpoint(blank(),{id:'memo-1',revision:1},'auto-1',now,0);
 const second=nextAutomaticCheckpoint({...blank(),title:'next'},first.target,first.id,now,1,first);
 assert.equal(second.generation,2);assert.equal(second.automatic,true);assert.equal(first.draft.title,'');
 assert.throws(()=>nextAutomaticCheckpoint(blank(),first.target,first.id,now,0,first),/changed/);
 assert.throws(()=>nextAutomaticCheckpoint(blank(),first.target,first.id,now,1),/removed/);
 assert.throws(()=>nextAutomaticCheckpoint(blank(),{id:'memo-1',revision:2},first.id,now,1,first),/target/);
});

test('draft checkpoints reject noncanonical timestamps before saving',()=>{
 assert.throws(()=>makeCheckpoint(blank(),null,'draft-1','2026-02-30T08:00:00Z'),/identity/);
 assert.throws(()=>makeCheckpoint(blank(),null,'draft-1','2026-12-15'),/identity/);
});
