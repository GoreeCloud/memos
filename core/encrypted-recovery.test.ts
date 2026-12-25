import {test} from 'node:test';
import assert from 'node:assert/strict';
import {encryptRecovery,decryptRecovery,MAX_ENCRYPTED_BACKUP_BYTES} from './encrypted-recovery.ts';
import {encodeRecoveryBundle} from './recovery.ts';
import {makeCheckpoint} from './capture.ts';
import {blank,create,revise} from './model.ts';
const now='2026-12-15T08:00:00Z',password='synthetic test passphrase only';
const original=create({...blank(),title:'Private memo',body:'Unicode 🌱 漢字'},'sample',now);
const next=revise(original,1,{body:'updated café'},now);
const source=encodeRecoveryBundle({memos:[next],history:[original,next],drafts:[makeCheckpoint({...blank(),body:'unfinished'},null,'draft',now)]});
test('encrypted recovery preserves exact UTF-8 source and uses random salt and nonce',async()=>{
 const a=await encryptRecovery(source,password),b=await encryptRecovery(source,password);
 assert.equal(a.length,new TextEncoder().encode(source).length+52);
 assert.notDeepEqual(a,b);
 assert.ok(!new TextDecoder().decode(a).includes('Private memo'));
 assert.equal(await decryptRecovery(a,password),source);
 assert.equal(await decryptRecovery(b,password),source);
});
test('wrong passphrase and damaged ciphertext are rejected',async()=>{
 const data=await encryptRecovery(source,password);
 await assert.rejects(decryptRecovery(data,'incorrect test passphrase'),/authenticate/);
 data[data.length-1]^=1;
 await assert.rejects(decryptRecovery(data,password),/authenticate/);
});
test('header modifications, truncation and unknown versions are rejected',async()=>{
 const data=await encryptRecovery(source,password),changed=data.slice();
 changed[8]^=1;await assert.rejects(decryptRecovery(changed,password),/authenticate/);
 changed.set(data);changed[7]=50;await assert.rejects(decryptRecovery(changed,password),/format/);
 await assert.rejects(decryptRecovery(data.slice(0,10),password),/size/);
 await assert.rejects(decryptRecovery(new Uint8Array(MAX_ENCRYPTED_BACKUP_BYTES+1),password),/size/);
});
test('invalid recovery source and insufficient passphrases fail before encryption',async()=>{
 await assert.rejects(encryptRecovery('{"memos":[]}',password),/Unsupported/);
 await assert.rejects(encryptRecovery(source,'short'),/passphrase/);
});
