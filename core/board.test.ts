import {test} from 'node:test';
import assert from 'node:assert/strict';
import {boardGroups,selectVisible,toggleMemoSelection,resolveVisibleSelection} from './board.ts';
import {blank,create,revise} from './model.ts';
const now='2026-12-15T08:00:00Z';
const note=(id:string)=>create({...blank(),title:id},id,now);
test('board separates pinned and regular notes and excludes collapsed pinned notes from selection',()=>{
 const a=revise(note('a'),1,{pinned:true},now),b=note('b');
 const open=boardGroups([a,b],'active',false),closed=boardGroups([a,b],'active',true);
 assert.deepEqual(open.pinned,[a]);assert.deepEqual(open.regular,[b]);assert.deepEqual(open.visible,[a,b]);
 assert.deepEqual(selectVisible(closed.visible),[{id:b.id,revision:b.revision}]);
 assert.deepEqual(boardGroups([a,b],'archived',true).visible,[a,b]);
});
test('select visible retains exact revision and caps selection at 200',()=>{
 const notes=Array.from({length:210},(_,i)=>note('note-'+i)),selected=selectVisible(notes);
 assert.equal(selected.length,200);assert.equal(selected[199].id,'note-199');
 assert.deepEqual(toggleMemoSelection(selected,notes[209]),selected);
 assert.equal(toggleMemoSelection(selected,notes[0]).length,199);
});
test('bulk selection rejects stale revisions, invisible notes and duplicate IDs without changing input',()=>{
 const a=note('a'),b=note('b'),targets=selectVisible([a,b]);
 assert.deepEqual(resolveVisibleSelection(targets,[a,b]),targets);
 assert.notEqual(resolveVisibleSelection(targets,[a,b])[0],targets[0]);
 assert.throws(()=>resolveVisibleSelection(targets,[revise(a,1,{body:'changed'},now),b]),/Selection changed/);
 assert.throws(()=>resolveVisibleSelection(targets,[a]),/Selection changed/);
 assert.throws(()=>resolveVisibleSelection([targets[0],targets[0]],[a,b]),/duplicate/);
});
