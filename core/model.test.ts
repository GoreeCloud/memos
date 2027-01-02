import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,colors,create,isColor,revise,shownColor,visible,exportJSON} from './model.ts';
const now='2026-12-15T00:00:00Z';
const fixture=()=>create({...blank(),title:'Shopping',labels:['family','family'],items:[{id:'1',text:'Coffee',done:false}]},'a',now);
test('create normalizes labels and initializes private local state',()=>{const m=fixture();assert.deepEqual(m.labels,['family']);assert.equal(m.revision,1);assert.equal(m.status,'active');});
test('reject empty, oversized and duplicate checklist items',()=>{assert.throws(()=>create(blank(),'x',now));assert.throws(()=>create({...blank(),title:'x'.repeat(241)},'x',now));assert.throws(()=>create({...blank(),title:'x',items:[{id:'d',text:'a',done:false},{id:'d',text:'b',done:false}]},'x',now));});
test('reject stale revision without changing input',()=>{const m=fixture();assert.throws(()=>revise(m,0,{title:'new'},now),/changed elsewhere/);assert.equal(m.title,'Shopping');});
test('archive unpins and trash restore retains content',()=>{const m=revise(fixture(),1,{pinned:true},now);const a=revise(m,2,{status:'archived'},now);assert.equal(a.pinned,false);const t=revise(a,3,{status:'trashed'},now);const r=revise(t,4,{status:'active'},now);assert.equal(r.items[0].text,'Coffee');assert.equal(r.revision,5);});
test('checklist search, labels and status filters',()=>{const m=fixture();assert.equal(visible([m],'coffee','active','family').length,1);assert.equal(visible([m],'coffee','archived').length,0);assert.equal(visible([m],'coffee','active','work').length,0);});
test('export preserves note contents and schema version',()=>{const m=fixture();const data=JSON.parse(exportJSON([m]));assert.equal(data.version,1);assert.deepEqual(data.memos,[m]);});
test('pinned first and deterministic ordering',()=>{const a=fixture();const b=create({...blank(),title:'B'},'b','2026-12-16T00:00:00Z');assert.deepEqual(visible([a,b],'','active').map(m=>m.id),['b','a']);assert.deepEqual(visible([b,revise(a,1,{pinned:true},now)],'','active').map(m=>m.id),['a','b']);});
test('revision cannot overflow safe integer',()=>{const m={...fixture(),revision:Number.MAX_SAFE_INTEGER};assert.throws(()=>revise(m,m.revision,{title:'new'},now),/exhausted/);});

test('memo creation and updates reject identities or dates incompatible with portable recovery',()=>{
 assert.throws(()=>create({...blank(),title:'note'},'invalid id',now),/ID/);
 assert.throws(()=>create({...blank(),title:'note'},'a','2026-02-30T00:00:00Z'),/timestamp/);
 assert.throws(()=>revise(fixture(),1,{title:'changed'},'yesterday'),/timestamp/);
 assert.throws(()=>create({...blank(),title:'note',items:[{id:'x'.repeat(81),text:'task',done:false}]},'a',now),/checklist/);
});

test('chronological order handles UTC fractions and equivalent timestamps',()=>{
 const a=create({...blank(),title:'A'},'a','2026-12-15T08:00:00Z');
 const b=create({...blank(),title:'B'},'b','2026-12-15T08:00:00.1Z');
 const c=create({...blank(),title:'C'},'c','2026-12-15T08:00:00.100Z');
 assert.deepEqual(visible([c,a,b],'','active').map(m=>m.id),['b','c','a']);
});
test('arranging a memo keeps its date, and rewriting it does not',()=>{
 const first='2026-12-01T08:00:00Z',later='2026-12-02T08:00:00Z',memo=create({...blank(),title:'a',items:[{id:'1',text:'x',done:false}]},'m',first);
 for(const patch of [{pinned:true},{color:'moss' as const},{labels:['Home']},{status:'archived' as const},{items:[{id:'1',text:'x',done:true}]}]){
  const next=revise(memo,1,patch,later);assert.equal(next.updatedAt,first);assert.equal(next.revision,2);
 }
 for(const patch of [{title:'b'},{body:'b'},{items:[]},{items:[{id:'1',text:'y',done:false}]}])assert.equal(revise(memo,1,patch,later).updatedAt,later);
});

test('a color that only a newer app knows is kept and shown plain, and what is no color is refused',()=>{
 for(const color of ['future-1','deep-sea-2','#e66b73','a'.repeat(20)]){
  assert.ok(isColor(color),color);assert.equal(shownColor(color),'neutral',color);
  const memo=create({...blank(),title:'Trip',color},'a','2026-12-25T08:00:00Z');
  assert.equal(revise(memo,1,{title:'Long trip'},'2026-12-26T08:00:00Z').color,color);
  assert.equal(revise(memo,1,{color:'moss'},'2026-12-26T08:00:00Z').color,'moss');
 }
 for(const color of colors)assert.equal(shownColor(color),color);
 for(const color of ['','Teal','7teal','-teal','deep sea','a'.repeat(21),'#E66B73','#e66b7','#e66b733','#','teal\n','"><b>','paper;x',null,1,['future-1']])
  assert.throws(()=>create({...blank(),title:'Trip',color:color as string},'a','2026-12-25T08:00:00Z'),/Invalid labels or color/,String(color));
});
