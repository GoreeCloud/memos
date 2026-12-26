import {test} from 'node:test';
import assert from 'node:assert/strict';
import {firstIds,readFirstIds,FIRST_MEMOS,applyChanges,reconcile,sortMemos,Tally} from './collection.ts';
import {blank,compareMemos,create,revise,searchText,visible,type Memo} from './model.ts';
const at=(n:number)=>new Date(Date.UTC(2026,0,1)+n*60_000).toISOString();
const note=(n:number,extra:Partial<Memo>={}):Memo=>({...create({...blank(),title:'t'+n},'m-'+n,at(n%50)),...extra});
const sorted=(memos:readonly Memo[])=>memos.every((memo,i)=>!i||compareMemos(memos[i-1],memo)<=0);
test('applying changes gives the same order as sorting everything again',()=>{
 let seed=7;const random=(max:number)=>(seed=(seed*16807)%2147483647)%max;
 let board=sortMemos(Array.from({length:300},(_,n)=>note(n,{pinned:n%9===0})));
 for(let round=0;round<200;round++){
  const memos=Array.from({length:random(4)},()=>{const memo=board[random(board.length)];return random(2)?revise(memo,memo.revision,{pinned:!memo.pinned},at(900)):revise(memo,memo.revision,{title:'new '+round},at(1000+round));}).concat(random(3)?[]:[note(1000+round)]),removed=random(4)?[]:[board[random(board.length)].id];
  const before=board,changes={memos,removed},next=applyChanges(before,changes);
  assert.deepEqual(applyChanges(before,changes,new Map(before.map(memo=>[memo.id,memo]))),next);assert.deepEqual(applyChanges(before,changes,new Map(before.map(memo=>[memo.id,structuredClone(memo)]))),next);
  const expected=new Map(before.map(memo=>[memo.id,memo]));for(const memo of memos)expected.set(memo.id,memo);for(const id of removed)expected.delete(id);
  assert.deepEqual(next.map(m=>m.id+m.revision),sortMemos([...expected.values()]).map(m=>m.id+m.revision));assert.ok(sorted(before),'the old board was changed');board=next;
 }
 const many=board.map(memo=>revise(memo,memo.revision,{labels:['x']},at(1)));assert.deepEqual(applyChanges(board,{memos:many,removed:[]}).map(m=>m.id),sortMemos(many).map(m=>m.id));
});
test('the last version wins when a memo was changed twice, and a removed one is gone',()=>{
 const a=note(1),b=revise(a,1,{title:'b'},at(5)),c=revise(b,2,{title:'c'},at(6));
 assert.deepEqual(applyChanges([a],{memos:[b,c],removed:[]}),[c]);assert.deepEqual(applyChanges([a],{memos:[b],removed:[a.id]}),[]);
});
test('a full read keeps the objects that did not change',()=>{
 const a=note(1),b=note(2),changed=revise(b,1,{title:'other'},at(60)),read=[structuredClone(a),structuredClone(changed)],next=reconcile([b,a],read);
 assert.equal(next.find(m=>m.id===a.id),a);assert.equal(next.find(m=>m.id===b.id),read[1]);assert.ok(sorted(next));assert.equal(reconcile([a,b],[a]).length,1);
});
test('a sorted list is trusted, any other list is still put in order',()=>{
 const a=note(1),b=note(2),c=note(3,{pinned:true});
 assert.deepEqual(visible(sortMemos([a,b,c]),'','active').map(m=>m.id),['m-3','m-2','m-1']);assert.deepEqual(visible([a,b,c],'','active').map(m=>m.id),['m-3','m-2','m-1']);
 assert.deepEqual(visible(applyChanges(sortMemos([a,b]),{memos:[c],removed:[]}),'','active').map(m=>m.id),['m-3','m-2','m-1']);
});
test('counting along gives the same as counting everything',()=>{
 const memos=Array.from({length:60},(_,n)=>note(n,{labels:n%3?['a','l'+n%4]:[],status:n%5?'active':n%2?'archived':'trashed'})),tally=new Tally(memos);let now=memos;
 for(let n=0;n<60;n++){const old=now[n],next={...old,labels:n%2?['b']:[],status:n%4?'archived' as const:'active' as const};tally.count(old,-1);if(n%7){tally.count(next,1);now=now.map(memo=>memo===old?next:memo);}else now=now.map(memo=>memo===old?{...old,labels:[],status:'trashed' as const}:memo),tally.count({...old,labels:[],status:'trashed'},1);
  const fresh=new Tally(now);assert.deepEqual(tally.states,fresh.states);assert.deepEqual(tally.labels(),fresh.labels());for(const label of ['a','b','l1','none'])assert.equal(tally.has(label),fresh.has(label));}
});
test('search text is kept per version of a memo',()=>{
 const a=note(1,{body:'Red [[memo:m-2]]'}),b=revise(a,1,{body:'Blue'},at(60));
 assert.equal(searchText(a),searchText(a));assert.match(searchText(a),/red/);assert.doesNotMatch(searchText(a),/memo:/);assert.match(searchText(b),/blue/);
 assert.deepEqual(visible([a,b].map((m,i)=>({...m,id:'x'+i})),'blue','active').map(m=>m.id),['x1']);
});
test('the first screen is remembered as ids of active memos in the order of the board, and nothing else',()=>{
 const row=(id:string,status:'active'|'archived'='active',labels:string[]=[])=>({id,status,labels}) as never;
 assert.deepEqual(firstIds([row('a'),row('b','archived'),row('c'),row('d')],2),['a','c']);assert.deepEqual(firstIds([]),[]);
 assert.deepEqual(firstIds([row('a'),row('b'),row('c'),row('d','archived',['x']),row('e','active',['x']),row('f','active',['x'])],2),['a','b','e'],'the row of labels would come late');
 assert.deepEqual(firstIds([row('a','active',['x']),row('b'),row('c','active',['x'])],2),['a','b']);
 assert.deepEqual(readFirstIds('["a","c","a"]'),['a','c']);
 for(const bad of [null,'','{','{}','"a"','[1]','[""]','[null]',JSON.stringify(Array.from({length:FIRST_MEMOS+2},(_,i)=>'m'+i)),JSON.stringify(['x'.repeat(201)])])assert.deepEqual(readFirstIds(bad),[],String(bad).slice(0,20));
});
