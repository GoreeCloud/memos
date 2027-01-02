import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,create,revise,exportJSON} from './model.ts';
import {parseBackup,parseRecoveryBundle,encodeRecoveryBundle,recoveryPatch,MAX_BACKUP_BYTES} from './recovery.ts';
import {makeCheckpoint,nextAutomaticCheckpoint} from './capture.ts';
const m=create({...blank(),title:'Notes',body:'text',items:[{id:'1',text:'check',done:false}],labels:['a']},'abc-123','2026-12-15T08:00:00Z');
test('valid snapshot roundtrip',()=>assert.deepEqual(parseBackup(exportJSON([m])),[m]));
test('invalid version, duplicate identity, malformed dates and invalid state rejected',()=>{
 assert.throws(()=>parseBackup(JSON.stringify({format:'goreecloud-memos-local',version:2,memos:[m]})));
 assert.throws(()=>parseBackup(exportJSON([m,m])),/duplicate/);
 assert.throws(()=>parseBackup(exportJSON([{...m,updatedAt:'yesterday'}])),/timestamp/);
 assert.throws(()=>parseBackup(exportJSON([{...m,pinned:true,status:'trashed'}])),/state/);
 assert.throws(()=>parseBackup(exportJSON([{...m,revision:0}])),/revision/);
});
test('reject bad checklist structure and oversized backups',()=>{
 assert.throws(()=>parseBackup(JSON.stringify({format:'goreecloud-memos-local',version:1,memos:[{...m,items:[null]}]})));
 assert.throws(()=>parseBackup(' '.repeat(MAX_BACKUP_BYTES+1)),/limit/);
});
test('recovery patch excludes identity and revision and does not alias checklist',()=>{
 const patch=recoveryPatch(m); assert.equal('revision' in patch,false); assert.equal('id' in patch,false);
 patch.items[0].done=true;assert.equal(m.items[0].done,false);
});

test('history bundle preserves current memo and available revisions',()=>{
 const next=revise(m,1,{title:'changed'},'2026-12-15T09:00:00Z');
 const bundle={memos:[next],history:[m,next]};
 assert.deepEqual(parseRecoveryBundle(encodeRecoveryBundle(bundle)),bundle);
 assert.deepEqual(parseRecoveryBundle(exportJSON([m])),{memos:[m],history:[m]});
});
test('reject inconsistent, duplicate and orphan history records',()=>{
 const next=revise(m,1,{title:'changed'},'2026-12-15T09:00:00Z');
 assert.throws(()=>encodeRecoveryBundle({memos:[next],history:[m]}),/does not match/);
 assert.throws(()=>encodeRecoveryBundle({memos:[next],history:[m,next,next]}),/duplicate/);
 assert.throws(()=>encodeRecoveryBundle({memos:[m],history:[m,next]}),/Invalid/);
 assert.throws(()=>encodeRecoveryBundle({memos:[],history:[m]}),/Invalid/);
 assert.throws(()=>encodeRecoveryBundle({memos:[next],history:[m,{...next,title:'other'}]}),/does not match/);
});
test('calendar-invalid date rejected before writing',()=>{
 assert.throws(()=>parseBackup(exportJSON([{...m,updatedAt:'2026-02-30T08:00:00Z'}])),/timestamp/);
});

test('v2 recovery preserves raw manual and automatic drafts and their original revisions',()=>{
 const time='2026-12-15T08:00:00Z',draft={...blank(),title:' unfinished ',labels:['',' home '],items:[{id:'a',text:'',done:false}]};
 const manual=makeCheckpoint(draft,null,'draft-1',time);
 const automatic=nextAutomaticCheckpoint(draft,{id:m.id,revision:1},'auto-1',time,0);
 const bundle={memos:[m],history:[m],drafts:[manual,automatic]};
 assert.deepEqual(parseRecoveryBundle(encodeRecoveryBundle(bundle)),bundle);
});
test('draft recovery rejects duplicate IDs, malformed metadata and invalid dates',()=>{
 const d=makeCheckpoint(blank(),null,'draft-1','2026-12-15T08:00:00Z');
 for(const drafts of [[d,d],[{...d,automatic:true,generation:0}],[{...d,generation:1}],[{...d,createdAt:'2026-02-30T08:00:00Z'}],[{...d,target:{id:'memo',revision:0}}]]){
  assert.throws(()=>encodeRecoveryBundle({memos:[],history:[],drafts} as Parameters<typeof encodeRecoveryBundle>[0]));
 }
});
test('legacy recovery remains readable and rejects mislabeled draft collections',()=>{
 const old=encodeRecoveryBundle({memos:[m],history:[m]});
 assert.deepEqual(parseRecoveryBundle(old),{memos:[m],history:[m]});
 assert.throws(()=>parseRecoveryBundle(JSON.stringify({...JSON.parse(old),drafts:[]})),/version 2/);
});

test('recovery rejects notes requiring silent title or label normalization',()=>{
 for(const change of [{title:' Notes '},{labels:['a','a']},{labels:[' a ']},{labels:['']}])
  assert.throws(()=>parseBackup(exportJSON([{...m,...change}])),/normalization/);
});

import {createRecoveryWriter} from './recovery.ts';

test('bounded writer preserves v2 snapshots and accounts for multibyte UTF-8 framing',()=>{
 const note={...m,body:'Unicode 🌱 café 漢字'};
 const full=createRecoveryWriter();full.append('memos',note);full.append('history',note);
 const source=full.finish(),size=new TextEncoder().encode(source).length;
 const exact=createRecoveryWriter(size);exact.append('memos',note);exact.append('history',note);
 assert.equal(exact.finish(),source);
 assert.deepEqual(parseRecoveryBundle(source),{memos:[note],history:[note],drafts:[]});
 const small=createRecoveryWriter(size-1);small.append('memos',note);
 assert.throws(()=>small.append('history',note),/byte limit/);
});
test('bounded writer rejects excess draft records before serialization',()=>{
 const w=createRecoveryWriter();
 for(let i=0;i<50;i++)w.append('drafts',makeCheckpoint(blank(),null,'d-'+i,'2026-12-15T08:00:00Z'));
 assert.throws(()=>w.append('drafts',makeCheckpoint(blank(),null,'extra','2026-12-15T08:00:00Z')),/record limit/);
 assert.equal(parseRecoveryBundle(w.finish()).drafts?.length,50);
});
test('bounded writer still rejects an inconsistent snapshot',()=>{
 const w=createRecoveryWriter();w.append('memos',m);
 assert.throws(()=>w.finish(),/latest history/);
});

import {decodeRecoveryFile} from './recovery.ts';
test('recovery file decoding rejects malformed UTF-8 and oversized bytes',()=>{
 assert.equal(decodeRecoveryFile(new TextEncoder().encode('Unicode 🌱')),'Unicode 🌱');
 assert.throws(()=>decodeRecoveryFile(new Uint8Array([0xc3,0x28])));
 assert.throws(()=>decodeRecoveryFile(new Uint8Array(3),2),/byte limit/);
});

test('a backup keeps colors that this version does not know, and refuses what is no color',()=>{
 const memo=create({...blank(),title:'Trip',color:'future-1'},'a','2026-12-25T08:00:00Z'),draft=makeCheckpoint({...blank(),body:'Later',color:'#e66b73'},null,'d','2026-12-25T08:00:00Z');
 const source=encodeRecoveryBundle({memos:[memo],history:[memo],drafts:[draft]}),back=parseRecoveryBundle(source);
 assert.deepEqual(back.memos,[memo]);assert.deepEqual(back.drafts,[draft]);
 for(const [from,to] of [['"future-1"','"Future!"'],['"#e66b73"','"#nothex"']]){assert.ok(source.includes(from));assert.throws(()=>parseRecoveryBundle(source.replaceAll(from,to)),from);}
});
