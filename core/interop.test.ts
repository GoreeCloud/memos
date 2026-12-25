import {test} from 'node:test';
import assert from 'node:assert/strict';
import {assessImportMetadata,type ImportMetadata} from './interop.ts';
const base:ImportMetadata={uid:'memo-1',state:'NORMAL',visibility:'PRIVATE',pinned:false};
const ids=new Set(['memo-1','memo-2']);
const assess=(patch:Partial<ImportMetadata>={},local=new Set<string>())=>assessImportMetadata({...base,...patch},ids,local);
test('plain private memo assessment retains explicit provenance review',()=>{
 const findings=assess();
 assert.deepEqual(findings.map(x=>x.code),['provenance']);
 assert.equal(findings[0].severity,'review');
});
test('identity collision and unsupported visibility block conversion',()=>{
 const findings=assess({visibility:'PUBLIC'},new Set(['memo-1']));
 assert.ok(findings.some(x=>x.code==='identity-collision'&&x.severity==='blocking'));
 assert.ok(findings.some(x=>x.code==='visibility'&&x.severity==='blocking'));
});
test('unsupported fields are individually reported, not silently discarded',()=>{
 const codes=assess({attachments:[{}],space:{},parent:'memo-2',location:{},reactions:[{}],tags:['work']}).map(x=>x.code);
 for(const code of ['attachments','space','parent','location','reactions','tags'])assert.ok(codes.includes(code));
});
test('state and archive pin incompatibilities block conversion',()=>{
 assert.ok(assess({state:'UNKNOWN'}).some(x=>x.code==='state'&&x.severity==='blocking'));
 assert.ok(assess({state:'ARCHIVED',pinned:true}).some(x=>x.code==='archive-pin'&&x.severity==='blocking'));
 assert.ok(assess({uid:'bad id'}).some(x=>x.code==='invalid-id'));
});
test('reference assessment never resolves against unrelated local records',()=>{
 const findings=assess({relations:[{type:'REFERENCE',memo:'memo-2'},{type:'REFERENCE',memo:'external'},{type:'OTHER',memo:'memo-2'},{type:'REFERENCE',memo:'memo-1'}]},new Set(['external']));
 assert.equal(findings.filter(x=>x.code==='relation').length,1);
 assert.equal(findings.filter(x=>x.code==='relation-target').length,2);
 assert.equal(findings.filter(x=>x.code==='relation-type').length,1);
});
