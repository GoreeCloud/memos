import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readKeepFiles} from './keep-import.ts';
import {encodeRecoveryBundle,parseRecoveryBundle} from './recovery.ts';
const usec=Date.parse('2026-03-04T05:06:07.000Z')*1000;
const file=(name:string,note:object)=>({name,source:JSON.stringify({color:'DEFAULT',isTrashed:false,isPinned:false,isArchived:false,textContent:'',title:'',userEditedTimestampUsec:usec,createdTimestampUsec:usec-1e6,...note})});

test('text, checklist, labels, color, pin and dates are kept',()=>{
 const {memos,skipped}=readKeepFiles([file('a.json',{title:'Shop',color:'TEAL',isPinned:true,listContent:[{text:'Milk',isChecked:true},{text:'Bread',isChecked:false}],labels:[{name:'Home '},{name:'Home'}]})]);
 assert.deepEqual(skipped,[]);
 const [memo]=memos;
 assert.equal(memo.title,'Shop');assert.equal(memo.color,'moss');assert.equal(memo.pinned,true);assert.equal(memo.updatedAt,'2026-03-04T05:06:07.000Z');
 assert.deepEqual(memo.items.map(i=>[i.text,i.done]),[['Milk',true],['Bread',false]]);assert.deepEqual(memo.labels,['Home']);
});
test('archive and trash win over pins',()=>{
 const {memos}=readKeepFiles([file('a.json',{title:'a',isPinned:true,isArchived:true}),file('b.json',{title:'b',isTrashed:true,isArchived:true})]);
 assert.deepEqual(memos.map(m=>[m.status,m.pinned]),[['archived',false],['trashed',false]]);
});
test('importing the same export twice adds nothing',()=>{
 const files=[file('a.json',{title:'a'}),file('b.json',{title:'a'})],first=readKeepFiles(files);
 assert.equal(first.memos.length,2);
 const again=readKeepFiles(files,new Set(first.memos.map(m=>m.id)));
 assert.equal(again.memos.length,0);assert.equal(again.alreadyHere,2);
});
test('notes that cannot be kept whole are skipped with a reason',()=>{
 const report=readKeepFiles([{name:'bad.json',source:'{'},{name:'other.json',source:'{"x":1}'},{name:'null.json',source:'null'},file('empty.json',{}),file('photo.json',{attachments:[{filePath:'x.jpg'}]}),file('long.json',{textContent:'x'.repeat(100_001)}),file('date.json',{title:'a',userEditedTimestampUsec:'soon'})]);
 assert.equal(report.memos.length,0);assert.equal(report.skipped.length,7);assert.ok(report.skipped.every(s=>s.reason));
});
test('long titles, missing links and attachments are handled openly',()=>{
 const title='t'.repeat(300),{memos,withoutAttachments}=readKeepFiles([file('a.json',{title,textContent:'body',annotations:[{url:'https://example.com/'}],attachments:[{filePath:'x.jpg'}]})]);
 assert.equal(memos[0].title,'');assert.equal(memos[0].body,title+'\n\nbody\nhttps://example.com/');assert.equal(withoutAttachments,1);
});
test('imported notes pass the strict recovery format',()=>{
 const {memos}=readKeepFiles([file('a.json',{title:' padded ',textContent:'x'})]);
 assert.deepEqual(parseRecoveryBundle(encodeRecoveryBundle({memos,history:memos,drafts:[]})).memos,memos);
});
