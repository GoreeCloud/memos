import {test} from 'node:test';
import assert from 'node:assert/strict';
import {sampleMemos,addSample,changeSample,LIMIT} from '../demo/model.ts';
import {visible} from './model.ts';
const now='2027-01-01T00:00:00Z';
test('demo fixtures are independent; reset restores fictional data',()=>{
 const a=sampleMemos(),b=sampleMemos();
 const changed=changeSample(a,a[0].id,1,{title:'Different'},now);
 assert.notEqual(changed[0].title,b[0].title);
 assert.deepEqual(sampleMemos(),b);
});
test('demo uses real model validation, revision, pin, search and archive',()=>{
 const rows=sampleMemos(),a=rows[0];
 assert.throws(()=>changeSample(rows,a.id,9,{title:'Bad'},now),/changed/);
 assert.throws(()=>changeSample(rows,'missing',1,{title:'Bad'},now),/exists/);
 assert.throws(()=>addSample(rows,'','', 'new',now),/Enter/);
 assert.throws(()=>addSample(rows,'x','',a.id,now),/Duplicate/);
 const pinned=changeSample(rows,a.id,1,{pinned:true},now);
 assert.equal(visible(pinned,'garden','active')[0].pinned,true);
 const archived=changeSample(pinned,a.id,2,{status:'archived'},now);
 assert.equal(visible(archived,'garden','active').length,0);
 assert.equal(visible(archived,'garden','archived').length,1);
});
test('demo bounds memory and rejects malformed data',()=>{
 let rows=sampleMemos();
 for(let i=rows.length;i<LIMIT;i++)rows=addSample(rows,'Sample','', 'new-'+i,now);
 assert.throws(()=>addSample(rows,'Sample','','overflow',now),/24/);
 assert.throws(()=>addSample([],'x'.repeat(241),'','long',now),/limits/);
 assert.throws(()=>addSample([],'x','','bad id',now),/ID/);
});
