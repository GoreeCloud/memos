import {test} from 'node:test';
import assert from 'node:assert/strict';
import {colors,isColor} from './model.ts';
import {colorName,contrast,fromHsv,nearby,readColor,remember,sameColor,shade,shadesOf,shownColor,sources,toHsv,ways,written} from './palette.ts';

const some=(count:number)=>{let state=20270102;return Array.from({length:count},()=>{state^=state<<13;state>>>=0;state^=state>>>17;state^=state<<5;state>>>=0;return '#'+(state%16777216).toString(16).padStart(6,'0');});};
const words={paper:['#23200f','#5d5847','#7d5700'],label:['#23200f'],paperDark:['#f5f2e8','#c1bba8','#ffcf4d'],labelDark:['#f5f2e8']} as const;

test('twenty colors and plain, each with a name and its approved shades',()=>{
 assert.equal(colors.length,21);assert.deepEqual(Object.keys(sources),colors.slice(1));
 assert.deepEqual(shadesOf('green'),{paper:'#c9ecd0',label:'#93d7a3',paperDark:'#1c4327',labelDark:'#287441'});
 assert.deepEqual(shadesOf('amber'),{paper:'#fae6b5',label:'#ebc562',paperDark:'#4e3801',labelDark:'#825f04'});
 assert.deepEqual(['neutral','lavender','#e66b73'].map(colorName),['Plain','Lavender','#E66B73']);
 const all=colors.map(shadesOf);for(const key of ['paper','label','paperDark','labelDark'] as const)assert.equal(new Set(all.map(one=>one[key])).size,21,key);
});
test('words can be read on every shade of any color, also of the worst ones',()=>{
 for(const source of [...Object.values(sources),'#000000','#ffffff','#00ff00','#ffff00','#0000ff','#ff0000','#00ffff',...some(4000)]){
  const made=shade(source);for(const key of ['paper','label','paperDark','labelDark'] as const)for(const word of words[key])assert.ok(contrast(word,made[key])>=4.5,`${source} ${key} ${made[key]} ${word}`);
 }
});
test('the names of the first version are shown as the nearest color, and an unknown name is plain',()=>{
 assert.equal(shownColor('iris'),'lavender');assert.equal(shownColor('moss'),'green');assert.equal(sameColor('moss'),'green');
 for(const name of ['sky','sand','rose','neutral'])assert.equal(shownColor(name),name);
 assert.equal(shownColor('future-1'),'neutral');assert.equal(shownColor('#e66b73'),'own');assert.deepEqual(shadesOf('future-1'),shadesOf('neutral'));
});
test('the circles show the color of the memo, then the last ones, without repeating any',()=>{
 assert.deepEqual(nearby('moss',[]),['green','neutral','coral','sky','lavender']);assert.deepEqual(nearby('red',['green','moss','#123456']),['red','green','#123456','neutral','coral']);assert.equal(nearby(null,[]).length,5);
 assert.deepEqual(remember('teal',['red','teal','blue']),['teal','red','blue']);assert.equal(remember('teal',some(20)).length,8);
});
test('a color can be written in three ways and comes back the same',()=>{
 for(const hex of some(3000)){assert.equal(fromHsv(toHsv(hex)),hex);for(const way of ['HEX','RGB'] as const)assert.equal(readColor(written(hex,way),way),hex);
  const near=readColor(written(hex,'HSL'),'HSL')!,far=[1,3,5].map(i=>Math.abs(parseInt(hex.slice(i,i+2),16)-parseInt(near.slice(i,i+2),16)));assert.ok(Math.max(...far)<=5,hex+' '+near);}
 assert.equal(readColor(' 3E8FB0 ','HEX'),'#3e8fb0');assert.equal(readColor('#abc','HEX'),'#aabbcc');assert.equal(readColor('rgb(62 143 176)','RGB'),'#3e8fb0');assert.equal(readColor('hsl(0, 100%, 50%)','HSL'),'#ff0000');
 for(const way of ways)for(const bad of ['','#','#12','#12345g','300, 0','1, 2','red','-1, 2, 3','"><b>','1, 2, 3, 4'])assert.equal(readColor(bad,way),null,way+' '+bad);
 assert.equal(readColor('256, 0, 0','RGB'),null);assert.equal(readColor('361, 0%, 0%','HSL'),null);assert.equal(readColor('10, 101%, 0%','HSL'),null);
 for(const hex of some(200))assert.ok(isColor(hex));
});
