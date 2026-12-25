import {test} from 'node:test';
import assert from 'node:assert/strict';
import {previewRecovery} from './recovery-preview.ts';
import {blank,create,revise} from './model.ts';
import {makeCheckpoint} from './capture.ts';
import {encodeRecoveryBundle} from './recovery.ts';
const now='2026-12-15T08:00:00Z';
test('recovery preview derives exact counts and preserves source for transactional import',()=>{
 const memo=create({...blank(),title:'original'},'memo',now),next=revise(memo,1,{body:'updated'},now);
 const source=encodeRecoveryBundle({memos:[next],history:[memo,next],drafts:[makeCheckpoint(blank(),null,'draft',now)]});
 assert.deepEqual(previewRecovery(source),{source,count:1,revisionCount:2,draftCount:1});
});
test('recovery preview refuses inconsistent history before presenting an import',()=>{
 const memo=create({...blank(),title:'original'},'memo',now);
 const source=JSON.stringify({format:'goreecloud-memos-history',version:2,memos:[memo],history:[],drafts:[]});
 assert.throws(()=>previewRecovery(source),/latest history/);
});
