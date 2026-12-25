import {test} from 'node:test';
import assert from 'node:assert/strict';
import {itemsToLines,linesToItems,orderItems} from './checklist.ts';
const ids=()=>{let n=0;return ()=>'i'+(++n);};
test('text and checklist convert both ways and keep ticks',()=>{
 const items=linesToItems('Milk\n\n- [x] Eggs\n* Bread\n[ ] Tea',ids());
 assert.deepEqual(items.map(i=>[i.text,i.done]),[['Milk',false],['Eggs',true],['Bread',false],['Tea',false]]);
 assert.deepEqual(linesToItems(itemsToLines(items),ids()),items);
});
test('conversion refuses text that would be cut',()=>{
 assert.throws(()=>linesToItems('a\n'.repeat(301),ids()),/300/);assert.throws(()=>linesToItems('a'.repeat(1001),ids()),/1,000/);
});
test('ticked items can move last without changing their order',()=>{
 const items=[['a',true],['b',false],['c',true],['d',false]].map(([id,done])=>({id:id as string,text:'',done:done as boolean}));
 assert.deepEqual(orderItems(items,true).map(i=>i.id),['b','d','a','c']);assert.deepEqual(orderItems(items,false),items);
});
