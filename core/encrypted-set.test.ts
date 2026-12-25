import {test} from 'node:test';
import assert from 'node:assert/strict';
import {encryptRecoverySet,decryptRecoverySet} from './encrypted-set.ts';
import {encryptRecovery,decryptRecoveryManifest} from './encrypted-recovery.ts';
import {encodeRecoveryBundle} from './recovery.ts';
import {blank,create} from './model.ts';
const password='synthetic encrypted set passphrase';
const part=(id:string)=>{
 const memo=create({...blank(),title:id},id,'2026-12-15T08:00:00Z');
 const source=encodeRecoveryBundle({memos:[memo],history:[memo],drafts:[]});
 return {source,bytes:new TextEncoder().encode(source).length,memos:1,revisions:1,drafts:0};
};
test('encrypted multipart manifest and notes recover in any file order',async()=>{
 const files=await encryptRecoverySet('batch',[part('a'),part('b')],password);
 assert.equal(files.length,3);
 assert.ok(files[0].name.endsWith('.gcmset'));
 assert.deepEqual((await decryptRecoverySet([...files].reverse(),password)).memos.map(x=>x.id),['a','b']);
 await assert.rejects(decryptRecoverySet(files.slice(0,2),password),/Incomplete/);
 await assert.rejects(decryptRecoverySet([files[0],files[1],files[1]],password),/Duplicate/);
 await assert.rejects(decryptRecoverySet(files,'wrong synthetic password'),/authenticate/);
});
test('encrypted manifest binds exact part contents; cross-set substitutions fail',async()=>{
 const files=await encryptRecoverySet('batch',[part('a'),part('b')],password);
 const replacement=await encryptRecovery(part('c').source,password);
 await assert.rejects(decryptRecoverySet([files[0],files[1],{name:files[2].name,data:replacement}],password),/checksum/);
 const damaged=files[2].data.slice();damaged[damaged.length-1]^=1;
 await assert.rejects(decryptRecoverySet([files[0],files[1],{name:files[2].name,data:damaged}],password),/authenticate/);
 await assert.rejects(decryptRecoveryManifest(files[1].data,password),/format/);
});
test('encrypted set creation rejects duplicate memo identities',async()=>{
 await assert.rejects(encryptRecoverySet('batch',[part('a'),part('a')],password),/Duplicate memo/);
});
