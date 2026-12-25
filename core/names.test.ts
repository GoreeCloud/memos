import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,create,visible,type Memo} from './model.ts';
import {buildLinkIndex,connections} from './links.ts';
import {findIn,linkName,LinkNames,MAX_FOUND,NOT_AVAILABLE,openLink,paintRuns,plainNames,suggestMemos} from './names.ts';
const note=(id:string,title:string,extra:Partial<Memo>={}):Memo=>({...create({...blank(),title,body:extra.body??'x'},id,'2026-12-25T08:00:00Z'),...extra});
const naming=(memos:Memo[])=>new LinkNames(id=>memos.find(m=>m.id===id)?.title??null,name=>memos.filter(m=>linkName(m.title)===name).map(m=>m.id));

test('codes become names and turn back into the same codes',()=>{
 const names=naming([note('a','Packing'),note('b','Soup that worked')]),stored='See [[memo:a]] and [[memo:b]], then [[memo:a]].';
 const shown=names.toNames(stored);
 assert.equal(shown,'See [[Packing]] and [[Soup that worked]], then [[Packing]].');
 assert.equal(names.toCodes(shown),stored);
});
test('memos with the same title, and memos that are gone, keep their own codes',()=>{
 const names=naming([note('a','List'),note('b','List')]),stored='[[memo:b]] [[memo:a]] [[memo:gone]] [[memo:lost]]';
 const shown=names.toNames(stored);
 assert.equal(shown,`[[List]] [[List (2)]] [[${NOT_AVAILABLE}]] [[${NOT_AVAILABLE} (2)]]`);
 assert.equal(names.toCodes(shown),stored);
});
test('a title that changes while the editor is open keeps the name it was shown with',()=>{
 const memos=[note('a','Before')],names=naming(memos),shown=names.toNames('[[memo:a]]');
 memos[0]={...memos[0],title:'After'};
 assert.equal(names.toNames('[[memo:a]]'),shown);assert.equal(names.toCodes(shown),'[[memo:a]]');
});
test('a typed name links only when exactly one memo has it',()=>{
 const names=naming([note('a','Packing'),note('b','Twice'),note('c','Twice')]);
 assert.equal(names.toCodes('[[Packing]]'),'[[memo:a]]');
 for(const typed of ['[[Twice]]','[[packing]]','[[Nobody]]','[[]]','[Packing]','[[Pack\ning]]'])assert.equal(names.toCodes(typed),typed);
});
test('awkward titles survive the way there and back',()=>{
 for(const title of ['a [b] c','[[x]]','memo:a','  two\n lines ','é'.repeat(240),'$& $1','](','<b>','List (2)']){
  const names=naming([note('a',title),note('b',title)]),stored='[[memo:a]] [[memo:b]]';
  const shown=names.toNames(stored);assert.doesNotMatch(shown,/memo:/);assert.equal(names.toCodes(shown),stored,title);assert.equal(names.links(shown).length,2);
 }
});
test('names can stand in plain text',()=>{
 assert.equal(plainNames('Buy [[memo:a]] and [[memo:z]]',id=>id==='a'?'$& soup':null),`Buy $& soup and ${NOT_AVAILABLE}`);
});
test('the unfinished link at the cursor is found, a finished one is left alone',()=>{
 assert.deepEqual(openLink('Bring [[pa',10),{from:6,query:'pa'});
 assert.deepEqual(openLink('Bring [[',8),{from:6,query:''});
 assert.deepEqual(openLink('[[a]] [[b',9),{from:6,query:'b'});
 assert.equal(openLink('[[Packing]]',6),null);assert.equal(openLink('[[Packing]]',11),null);
 assert.equal(openLink('[[one\ntwo',9),null);assert.equal(openLink('[pa',3),null);assert.equal(openLink('[['+'x'.repeat(200),202),null);
});
test('suggestions put the closest title first, then the newest',()=>{
 const memos=[note('1','Soup'),note('2','Learning piano'),note('3','Packing',{updatedAt:'2026-12-20T08:00:00Z'}),note('4','Podcast idea',{updatedAt:'2026-12-22T08:00:00Z'}),note('5','Shopping')];
 const titles=(query:string,limit?:number)=>suggestMemos(memos,query,m=>m.title,limit).map(m=>m.title);
 assert.deepEqual(titles('p'),['Podcast idea','Packing','Learning piano']);assert.deepEqual(titles('oup'),['Soup']);
 assert.deepEqual(titles('PACK'),['Packing']);assert.deepEqual(titles('zzz'),[]);assert.equal(titles('',2).length,2);
});
test('find counts every match and stops at a limit',()=>{
 assert.deepEqual(findIn('Raised beds, bed two',' BED '),[{from:7,to:10},{from:13,to:16}]);
 assert.deepEqual(findIn('text','  '),[]);assert.deepEqual(findIn('','a'),[]);
 assert.equal(findIn('a'.repeat(5000),'a').length,MAX_FOUND);
});
test('painted runs always add up to the text, also when a match crosses a link',()=>{
 const names=naming([note('a','Packing list')]),text='In [[Packing list]] and packing';
 const runs=paintRuns(text,names.links(text),findIn(text,'packing'),5);
 assert.equal(runs.map(run=>run.text).join(''),text);
 assert.deepEqual(runs.filter(run=>run.link).map(run=>[run.text,run.link]),[['[[','start'],['Packing','middle'],[' list','middle'],[']]','end']]);
 assert.deepEqual(runs.filter(run=>run.match!==undefined).map(run=>[run.text,run.match]),[['Packing',5],['packing',6]]);
 const crossing=paintRuns(text,names.links(text),findIn(text,'in [[pack'));
 assert.equal(crossing.map(run=>run.text).join(''),text);assert.ok(crossing.filter(run=>run.match===0).length>1);
 assert.deepEqual(paintRuns('a [[b',[],[],0,2),[{text:'a '},{text:'[[',typing:true},{text:'b'}]);
 assert.deepEqual(paintRuns('',[],[]),[]);
});
test('links in a checklist count, and a hidden code never answers a search',()=>{
 const a=note('a','A',{body:'',items:[{id:'i',text:'Read [[memo:b]]',done:false}]}),b=note('b','B');
 assert.deepEqual(connections(buildLinkIndex([a,b]),'b').incoming.map(m=>m.id),['a']);
 assert.deepEqual(visible([a,b],'memo:','active'),[]);assert.deepEqual(visible([a,b],'read','active').map(m=>m.id),['a']);
});
