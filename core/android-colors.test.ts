import assert from 'node:assert/strict';
import {readFileSync,writeFileSync} from 'node:fs';
import {test} from 'node:test';
import {colors} from './model.ts';
import {colorName,fromHsv,nearby,readColor,remember,sameColor,shadesOf,shownColor,toHsv,ways,written} from './palette.ts';

// The Android app makes the same shades in Kotlin. Both answer these examples, so a memo looks alike everywhere.
// After a change on purpose: UPDATE_EXAMPLES=1 node --test core/android-colors.test.ts
function examples(){
 let state=20270102;const next=()=>{state^=state<<13;state>>>=0;state^=state>>>17;state^=state<<5;return state>>>=0;},hex=()=>'#'+(next()%16777216).toString(16).padStart(6,'0');
 const some=[...colors.slice(1).map(name=>name as string),'iris','moss','neutral','future-1','#000000','#ffffff','#808080','#ff0000','#00ff00','#0000ff','#ffff00','#00ffff','#ff00ff',...Array.from({length:500},hex)];
 const shades=some.map(color=>{const {paper,label,paperDark,labelDark}=shadesOf(color);return [color,paper,label,paperDark,labelDark];});
 const names=['neutral','iris','moss','sky','lavender','#e66b73'].map(color=>[color,sameColor(color),shownColor(color)==='own'?color:shownColor(color),colorName(color)]);
 const ways_=Array.from({length:200},hex).map(color=>[color,...ways.map(way=>written(color,way))]);
 const round=Array.from({length:200},hex).map(color=>{const {h,s,v}=toHsv(color);return [color,fromHsv({h:(h+40)%360,s:s/2,v})];});
 const texts=[' 3E8FB0 ','#abc','#AbC','3e8fb','#3e8fb0f','','#','62, 143, 176','rgb(62 143 176)','RGB(62,143,176)','256, 0, 0','1, 2','1, 2, 3, 4','-1, 2, 3','hsl(197, 48%, 47%)','197° 48% 47%','360, 100%, 50%','361, 0%, 0%','10, 101%, 0%','0, 0%, 0%','12, 0%, 100%','red','"><b>','1٫2, 3, 4'];
 const read=texts.flatMap(text=>ways.map(way=>[text,way,readColor(text,way)]));
 const recent=([[null,[]],['moss',[]],['red',['green','moss','#123456']],['future-1',['red']],['neutral',['red','blue','teal','pink','gray','lime']]] as [string|null,string[]][]).map(([value,list])=>[value,list,nearby(value,list),remember(value??'neutral',list)]);
 return {shades,names,written:ways_,round,read,recent};
}
const file=new URL('../android/app/src/test/resources/color-examples.json',import.meta.url);

test('the color examples for the Android app show what the web app does today',()=>{
 const now=examples();
 if(process.env.UPDATE_EXAMPLES)writeFileSync(file,`{\n${Object.entries(now).map(([name,rows])=>`${JSON.stringify(name)}:[\n${rows.map(row=>JSON.stringify(row)).join(',\n')}\n]`).join(',\n')}\n}\n`);
 assert.deepEqual(JSON.parse(readFileSync(file,'utf8')),JSON.parse(JSON.stringify(now)));
});
