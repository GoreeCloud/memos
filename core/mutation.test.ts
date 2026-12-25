import {test} from 'node:test';
import assert from 'node:assert/strict';
import {runMutation} from './mutation.ts';
test('committed mutation with refresh failure is not a failed write',async()=>{
 let writes=0;const error=new Error('read failed');
 const result=await runMutation(async()=>++writes,async()=>{throw error});
 assert.deepEqual(result,{committed:true,value:1,refresh:'failed',error});
 assert.equal(writes,1);
});
test('failed write never refreshes and returns failure',async()=>{
 let reads=0;const error=new Error('write failed');
 assert.deepEqual(await runMutation(async()=>{throw error},async()=>{reads++}),{committed:false,error});
 assert.equal(reads,0);
});
test('successful mutation retains returned value',async()=>{
 assert.deepEqual(await runMutation(async()=>3,async()=>{}),{committed:true,value:3,refresh:'ok'});
});
