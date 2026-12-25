import {test} from 'node:test';
import assert from 'node:assert/strict';
import {columnCount,placeTiles as place,tilesInView,tileWidth} from './masonry.ts';
// Every tile of a board, for looking at all of them.
const placeTiles=(...input:Parameters<typeof place>)=>{const board=place(...input);return {...board,tiles:tilesInView(board,-Infinity,Infinity)};};
const guess=()=>100;
const heights=(entries:Record<string,number>)=>new Map(Object.entries(entries));

test('column count follows the available width and stays within limits',()=>{
 assert.equal(columnCount(320,240,16),1);
 assert.equal(columnCount(496,240,16),2);
 assert.equal(columnCount(495,240,16),1);
 assert.equal(columnCount(10_000,240,16),8);
 for(const width of [0,-5,NaN,Infinity])assert.equal(columnCount(width,240,16),1);
 assert.equal(tileWidth(496,2,16),240);
});
test('tiles fill the shortest column and equal columns keep reading order',()=>{
 const board=placeTiles(['a','b','c','d','e'],heights({a:300,b:100,c:100,d:50,e:50}),guess,3,10);
 assert.deepEqual(board.tiles.map(t=>t.column),[0,1,2,1,2]);
 assert.deepEqual(board.tiles.map(t=>t.top),[0,0,0,110,110]);
 assert.equal(board.height,300);
});
test('tiles in a column never overlap and keep the gap',()=>{
 const ids=Array.from({length:200},(_,i)=>'m'+i),sizes=new Map(ids.map((id,i)=>[id,40+(i*37)%260]));
 const board=placeTiles(ids,sizes,guess,5,12);
 for(let column=0;column<5;column++){
  const stack=board.tiles.filter(t=>t.column===column);
  stack.slice(1).forEach((tile,i)=>assert.equal(tile.top,stack[i].top+stack[i].height+12));
 }
});
test('a height change keeps every memo in its column',()=>{
 const ids=['a','b','c','d'],first=placeTiles(ids,heights({a:100,b:120,c:80,d:60}),guess,2,10);
 const next=placeTiles(ids,heights({a:400,b:120,c:80,d:60}),guess,2,10,first.columns);
 assert.deepEqual(next.tiles.map(t=>t.column),first.tiles.map(t=>t.column));
 assert.equal(next.tiles[0].height,400);
});
test('placements after an unmeasured tile are provisional',()=>{
 const board=placeTiles(['a','b','c'],heights({a:100,c:100}),guess,2,10);
 assert.deepEqual([...board.columns.keys()],['a']);
});
test('remembered columns that no longer exist are placed again',()=>{
 const board=placeTiles(['a','b'],heights({a:10,b:10}),guess,1,10,new Map([['a',3],['b',2]]));
 assert.deepEqual(board.tiles.map(t=>t.column),[0,0]);
});
test('only tiles near the viewport are returned, in reading order',()=>{
 const ids=Array.from({length:1000},(_,i)=>'m'+i),board=placeTiles(ids,new Map(ids.map(id=>[id,100])),guess,4,0);
 const shown=tilesInView(board,1000,1400);
 assert.equal(shown.length,16);assert.ok(shown.every(tile=>ids[tile.index]===tile.id));
 assert.deepEqual(shown.map(t=>t.id),[...shown.map(t=>t.id)].sort((a,b)=>Number(a.slice(1))-Number(b.slice(1))));
});
test('an empty board has no height and invalid columns are refused',()=>{
 assert.equal(placeTiles([],new Map(),guess,3,10).height,0);
 assert.throws(()=>placeTiles(['a'],new Map(),guess,0,10));
});
