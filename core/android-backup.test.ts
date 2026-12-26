import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {parseRecoveryBundle} from './recovery.ts';

// The Android app writes this file in its own tests, byte for byte. If it stops matching there, it has to be made again.
test('a backup written by the Android app opens in the web app, with everything in it',()=>{
 const read=(name:string)=>parseRecoveryBundle(readFileSync(new URL('../android/app/src/test/resources/'+name,import.meta.url),'utf8'));
 const phone=read('phone-backup.json');
 assert.deepEqual(phone,read('web-backup.json'));
 assert.equal(phone.memos.length,3);assert.equal(phone.history.length,5);assert.equal(phone.drafts?.length,2);
});
