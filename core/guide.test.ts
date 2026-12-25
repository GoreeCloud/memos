import {test} from 'node:test';
import assert from 'node:assert/strict';
import {looksLikeList,placeTip} from './guide.ts';
const view={width:390,height:844},note={width:286,height:150};
test('a tip stands on the side with room and stays on the screen',()=>{
 const low=placeTip({left:200,top:760,width:44,height:44},note,view)!;assert.ok(low.top+note.height<760);assert.equal(low.endY,753);
 const high=placeTip({left:14,top:10,width:320,height:52},note,view)!;assert.equal(high.top,100);assert.equal(high.endY,69);
 for(const left of [0,40,180,330])for(const top of [60,300,700]){const place=placeTip({left,top,width:44,height:44},note,view)!;assert.ok(place.left>=12&&place.left+note.width<=378&&place.top>=12&&place.top+note.height<=832);assert.ok(place.pinX>place.left&&place.pinX<place.left+note.width);}
});
test('a tip never covers what is being written, and waits when nothing is free',()=>{
 const target={left:200,top:500,width:44,height:44},text={left:0,top:60,width:390,height:380};
 const place=placeTip(target,note,view,[text])!;assert.ok(place.top>=544);
 assert.equal(placeTip(target,note,view,[text,{left:250,top:600,width:120,height:60}]),null);
 assert.equal(placeTip(target,note,{width:390,height:560},[text]),null);
});
test('a tip stands outside of the memo its control belongs to, or close by when that is too far',()=>{
 const pin={left:140,top:200,width:34,height:34},memo=(height:number)=>({left:14,top:190,width:176,height});
 assert.equal(placeTip(pin,note,view,[],memo(160))!.top,388);assert.equal(placeTip(pin,note,view,[],memo(600))!.top,272);
});
test('a control that is hidden or partly off the screen gets no tip',()=>{
 for(const box of [{left:10,top:10,width:0,height:0},{left:-5,top:100,width:44,height:44},{left:370,top:100,width:44,height:44},{left:10,top:820,width:44,height:44},{left:10,top:-3,width:44,height:44}])assert.equal(placeTip(box,note,view),null);
});
test('short plain lines look like a list, sentences and Markdown do not',()=>{
 assert.ok(looksLikeList('Eggs\nLemons\n\nOlive oil'));assert.ok(looksLikeList('- Boots\n- Rope'));
 for(const text of ['Eggs','','Leave Friday by 4.\nKeys are in the box.','# Plan\nSoil','> quote\nmore','1. one\n2. two','x'.repeat(60)+'\ny'])assert.equal(looksLikeList(text),false,text);
});
