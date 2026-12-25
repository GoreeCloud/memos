import {test} from 'node:test';
import assert from 'node:assert/strict';
import {addDays,count,dayOf,fail,isDay,isExpired,never,readConsent,readDay,summarize,time,toTable,usedIn,type Day} from './analytics.ts';
import {create,revise,type Memo} from './model.ts';
const now='2026-12-25T12:00:00.000Z',today='2026-12-25',empty=(day=today):Day=>readDay(day,null);
const write=(id:string,patch:Partial<Memo>={})=>create({title:'t',body:'',labels:[],items:[],color:'neutral',...patch},id,now);
const items=(...marks:string[])=>marks.map((mark,i)=>({id:'i'+i,text:'x'+i,done:mark==='x'}));

test('only a clear yes counts as consent',()=>{
 for(const bad of [null,'','{','null','true','[]','{"on":true}','{"on":true,"since":"soon"}','{"on":true,"since":"2026-02-31"}'])assert.deepEqual(readConsent(bad),never,String(bad));
 for(const no of ['false','"true"','1','null'])assert.equal(readConsent(`{"on":${no},"since":"2026-12-01"}`).on,false,no);
 assert.deepEqual(readConsent('{"on":true,"since":"2026-12-01","until":"x"}'),{on:true,since:'2026-12-01',until:''});
});
test('days follow the calendar, also over a year and a change of the clocks',()=>{
 assert.equal(addDays('2026-12-31',1),'2027-01-01');assert.equal(addDays('2028-02-28',1),'2028-02-29');assert.equal(addDays('2026-03-07',2),'2026-03-09');assert.equal(addDays('2026-11-02',-2),'2026-10-31');
 assert.equal(dayOf(new Date(2026,0,5,23,59)),'2026-01-05');assert.ok(!isDay('2026-13-01')&&!isDay('2026-1-1')&&!isDay(5));
 assert.ok(!isExpired(addDays(today,-364),today)&&isExpired(addDays(today,-365),today));
});
test('unknown fields and impossible numbers never get in',()=>{
 const day=readDay(today,JSON.stringify({counts:{memos:3,title:'secret',ticked:-1,links:1.5,pinned:'4'},times:{saving:{12:2,999:1,a:3,3:-1},typing:{1:1}},problems:{saving:1,'my text':5},text:'secret'}));
 assert.deepEqual(day,{day:today,counts:{memos:3},times:{saving:{12:2}},problems:{saving:1}});assert.deepEqual(readDay(today,'{"counts":7,"times":[],"problems":null}'),empty());
});
test('a change is counted from what it did',()=>{
 const none=new Map<string,Memo>(),plain=write('a'),known=(...memos:Memo[])=>new Map(memos.map(memo=>[memo.id,memo]));
 const zero={memos:0,ticked:0,checklists:0,pinned:0,links:0};
 assert.deepEqual(usedIn([plain],none),{...zero,memos:1});
 assert.deepEqual(usedIn([write('b',{items:items('x','o')})],none),{...zero,memos:1,checklists:1,ticked:1});
 const list=write('c',{items:items('o','o','x')}),ticked=revise(list,1,{items:items('x','o','x')},now);
 assert.deepEqual(usedIn([ticked],known(list)),{...zero,ticked:1});
 assert.deepEqual(usedIn([revise(ticked,2,{items:items('o','o','x')},now)],known(ticked)),zero,'taking a tick back counts nothing');
 const pinned=revise(plain,1,{pinned:true},now);assert.deepEqual(usedIn([pinned],known(plain)),{...zero,pinned:1});assert.deepEqual(usedIn([revise(pinned,2,{pinned:false},now)],known(pinned)),zero);
 const linked=revise(plain,1,{body:'[[memo:b]] [[memo:b]] [[memo:c]] [[memo:a]]'},now);assert.deepEqual(usedIn([linked],known(plain)),{...zero,links:2});assert.deepEqual(usedIn([revise(linked,2,{title:'new'},now)],known(linked)),zero);
 // Two versions of one memo in the same change, and a memo from elsewhere that is not new.
 assert.deepEqual(usedIn([plain,pinned],none),{...zero,memos:1,pinned:1});assert.deepEqual(usedIn([linked],none),zero);
});
test('typical times are found again within a step',()=>{
 let day=empty();for(const ms of [10,20,38,400,9000])day=time(day,'saving',ms);
 const {saving,opening}=summarize([day],'week',today).typical;assert.ok(saving!==null&&Math.abs(saving-38)/38<.08,String(saving));assert.equal(opening,null);
 for(const bad of [NaN,-1,60_001,Infinity])assert.equal(time(day,'saving',bad),day);
 const twice=time(time(empty('2026-12-24'),'saving',1000),'saving',1000);assert.ok(summarize([day,twice],'week',today).typical.saving!>300,'days are weighed by how much happened on them');
});
test('each period holds its days and nothing older',()=>{
 const days=[0,6,7,27,28,363,364].map(ago=>fail(count(empty(addDays(today,-ago)),{memos:1,searches:2}),'files'));
 for(const [period,bars,memos] of [['week',7,2],['month',28,4],['year',52,6]] as const){
  const all=summarize(days,period,today);
  assert.equal(all.bars.length,bars);assert.equal(all.counts.memos,memos);assert.equal(all.bars.reduce((sum,bar)=>sum+bar.count,0),memos);assert.equal(all.counts.searches,memos*2);assert.equal(all.trouble,memos);assert.equal(all.bars.at(-1)!.to,today);assert.equal(all.bars[0].from,all.from);
 }
});
test('the saved table holds days and numbers only',()=>{
 const text=toTable([time(count(empty(),{memos:2,files:1}),'opening',100),empty('2026-12-24')]),[head,...rows]=text.trim().split('\r\n');
 assert.equal(head.split(',').length,15);assert.equal(rows.length,2);assert.match(rows[0],/^2026-12-24,0,0,0,0,0,0,0,,,,0,0,0,0$/);assert.match(rows[1],/^2026-12-25,2,0,0,0,0,0,1,\d+,,,0,0,0,0$/);
});
