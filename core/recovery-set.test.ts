import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createRecoveryManifest,parseManifest,verifyRecoverySet} from './recovery-set.ts';
import {encodeRecoveryBundle} from './recovery.ts';
import {blank,create} from './model.ts';
const part=(id:string)=>{
 const m=create({...blank(),title:id},id,'2026-12-15T08:00:00Z');
 const source=encodeRecoveryBundle({memos:[m],history:[m],drafts:[]});
 return {source,bytes:new TextEncoder().encode(source).length,memos:1,revisions:1,drafts:0};
};
async function fixture(parts=[part('a'),part('b')]){
 const manifest=await createRecoveryManifest('batch',parts);
 const files=parseManifest(manifest).parts.map((entry,i)=>({name:entry.name,source:parts[i].source}));
 return {manifest,files};
}
test('manifest verifies a complete set in any input order',async()=>{
 const {manifest,files}=await fixture();
 assert.deepEqual((await verifyRecoverySet(manifest,files.reverse())).memos.map(m=>m.id),['a','b']);
});
test('manifest rejects missing, duplicate and unexpected part names',async()=>{
 const {manifest,files}=await fixture();
 await assert.rejects(verifyRecoverySet(manifest,files.slice(0,1)),/Incomplete/);
 await assert.rejects(verifyRecoverySet(manifest,[files[0],files[0]]),/Duplicate/);
 await assert.rejects(verifyRecoverySet(manifest,[files[0],{...files[1],name:'other.json'}]),/Missing/);
});
test('manifest detects same-length content corruption and incorrect metadata',async()=>{
 const {manifest,files}=await fixture();
 await assert.rejects(verifyRecoverySet(manifest,[files[0],{...files[1],source:files[1].source.replace('"title":"b"','"title":"z"')}]),/checksum/);
 const changed=parseManifest(manifest);changed.parts[0].memos=2;
 await assert.rejects(verifyRecoverySet(JSON.stringify(changed),files),/count mismatch/);
});
test('manifest rejects repeated note identity across individually valid files',async()=>{
 const {manifest,files}=await fixture([part('a'),part('a')]);
 await assert.rejects(verifyRecoverySet(manifest,files),/Duplicate memo/);
});
