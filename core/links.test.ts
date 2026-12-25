import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,create,revise} from './model.ts';
import {memoReference,referenceIds,buildLinkIndex,connections,relatedMemos} from './links.ts';
const now='2026-12-15T08:00:00Z';
const note=(id:string,body='',labels:string[]=[])=>create({...blank(),title:id,body,labels},id,now);
test('reference syntax deduplicates and rejects invalid IDs',()=>{
 assert.equal(memoReference('a-1'),'[[memo:a-1]]');
 assert.deepEqual(referenceIds('[[memo:a-1]] [[memo:a-1]] [[memo:missing]] [[memo:bad id]]'),['a-1','missing']);
 assert.throws(()=>memoReference('bad id'));
});
test('outgoing links and backlinks resolve active and archived notes',()=>{
 const a=note('a','[[memo:b]] [[memo:b]] [[memo:a]] [[memo:missing]]'),b=revise(note('b'),1,{status:'archived'},now);
 const graph=buildLinkIndex([a,b]);
 assert.deepEqual(connections(graph,'a').outgoing.map(m=>m.id),['b']);
 assert.deepEqual(connections(graph,'b').incoming.map(m=>m.id),['a']);
 assert.equal(connections(graph,'a').unavailable,1);
});
test('trash excluded from outgoing links, incoming links and suggestions',()=>{
 const a=note('a','[[memo:b]]',['work']),b=revise(note('b','[[memo:a]]',['work']),1,{status:'trashed'},now);
 const graph=buildLinkIndex([a,b]);
 assert.equal(connections(graph,'a').unavailable,1);
 assert.deepEqual(connections(graph,'a').incoming,[]);
 assert.deepEqual(connections(graph,'b').outgoing,[]);
 assert.deepEqual(relatedMemos(graph,'a'),[]);
});
test('related memo ordering is deterministic and explains exact shared labels',()=>{
 const a=note('a','',['work','home']),b=note('b','',['work']),c=note('c','',['work','home']),d=note('d','[[memo:a]]',['work','home']);
 const graph=buildLinkIndex([b,d,c,a]);
 assert.deepEqual(relatedMemos(graph,'a').map(x=>[x.memo.id,x.sharedLabels]),[['c',['work','home']],['b',['work']]]);
 assert.equal(relatedMemos(graph,'a',1).length,1);
 assert.deepEqual(relatedMemos(graph,'a',0),[]);
});
test('link index follows edited content and restored notes',()=>{
 const a=note('a','[[memo:b]]'),b=note('b');
 assert.equal(connections(buildLinkIndex([a,b]),'a').outgoing.length,1);
 const updated=revise(a,1,{body:'changed'},now);
 assert.equal(connections(buildLinkIndex([updated,b]),'b').incoming.length,0);
 const trashed=revise(b,1,{status:'trashed'},now),restored=revise(trashed,2,{status:'active'},now);
 assert.equal(connections(buildLinkIndex([a,restored]),'a').outgoing.length,1);
});

test('related memo tie-breaking uses chronological time rather than timestamp spelling',()=>{
 const a=note('a','',['work']),b={...note('b','',['work']),updatedAt:'2026-12-15T08:00:00.1Z'},c=note('c','',['work']);
 assert.deepEqual(relatedMemos(buildLinkIndex([a,c,b]),'a').map(x=>x.memo.id),['b','c']);
});
