import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,create,type Memo} from './model.ts';
import {makeCheckpoint} from './capture.ts';
import {changeLabels,cleanLabel,labelCounts,planLabel,relabel,undoLabels} from './labels.ts';
const at='2026-12-25T08:00:00Z',later='2026-12-25T09:00:00Z';
const note=(id:string,labels:string[],extra:Partial<Memo>={}):Memo=>({...create({...blank(),title:id,labels},id,at),...extra});
test('labels are cleaned and counted',()=>{
 assert.equal(cleanLabel('  ##Home, sweet   home '),'Home sweet home');assert.equal(cleanLabel(' # , '),'');assert.equal(cleanLabel('x'.repeat(99)).length,80);
 assert.deepEqual(labelCounts([note('a',['Home','Garden']),note('b',['Home'],{status:'trashed'})]),[{name:'Garden',count:1},{name:'Home',count:2}]);
});
test('a new name renames, a name that exists merges, in any letter case',()=>{
 const memos=[note('a',['Home']),note('b',['Home','Garden']),note('c',['Garden'],{status:'archived'}),note('d',['Travel'])];
 assert.deepEqual(planLabel(memos,'Home',' House '),{kind:'rename',to:'House',memos:2,aside:0});
 assert.deepEqual(planLabel(memos,'Home','Garden'),{kind:'merge',to:'Garden',memos:3,aside:1});
 assert.deepEqual(planLabel(memos,'Home','garden'),{kind:'merge',to:'Garden',memos:3,aside:1});
 assert.deepEqual(planLabel(memos,'Home','HOME'),{kind:'rename',to:'HOME',memos:2,aside:0});
 for(const typed of ['','  ','#','Home',' Home '])assert.deepEqual(planLabel(memos,'Home',typed),{kind:'none'});
});
test('a label changes in place and is never doubled',()=>{
 assert.deepEqual(relabel(['A','Home','B'],'Home','House'),['A','House','B']);
 assert.deepEqual(relabel(['Garden','Home','B'],'Home','Garden'),['Garden','B']);
 assert.deepEqual(relabel(['A','Home'],'Home',null),['A']);
});
test('memos keep their date, and taking back leaves later changes alone',()=>{
 const memos=[note('a',['Home']),note('b',['Garden','Home']),note('c',['Travel'])];
 const done=changeLabels(memos,[],(_,labels)=>relabel(labels,'Home','Garden'),later);
 assert.deepEqual(done.memos.map(m=>[m.id,m.labels,m.revision,m.updatedAt]),[['a',['Garden'],2,at],['b',['Garden'],2,at]]);
 const touched=[done.memos[0],{...done.memos[1],labels:['Garden','New'],revision:3},memos[2]];
 const back=changeLabels(touched,[],undoLabels(done.undo),later);
 assert.deepEqual(back.memos.map(m=>[m.id,m.labels,m.revision]),[['a',['Home'],3]]);
});
test('a kept draft follows its memo instead of bringing the old label back',()=>{
 const memo=note('a',['Home']),draft=makeCheckpoint({...blank(),body:'more',labels:['Home']},{id:'a',revision:1},'d1',at),stale=makeCheckpoint({...blank(),body:'old',labels:['Home']},{id:'a',revision:9},'d2',at),free=makeCheckpoint({...blank(),body:'new'},null,'d3',at);
 const done=changeLabels([memo],[draft,stale,free],(_,labels)=>relabel(labels,'Home','House'),later);
 assert.deepEqual(done.drafts.map(d=>[d.id,d.draft.labels,d.target]),[['d1',['House'],{id:'a',revision:2}],['d2',['House'],{id:'a',revision:9}]]);
 const back=changeLabels(done.memos,done.drafts,undoLabels(done.undo),later);
 assert.deepEqual(back.drafts.map(d=>[d.id,d.draft.labels,d.target]),[['d1',['Home'],{id:'a',revision:3}],['d2',['Home'],{id:'a',revision:9}]]);
});
