import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';

// Reads the colors from the style sheet itself, so a later change of color cannot make marks or text hard to see.
const css=readFileSync(new URL('../apps/web/style.css',import.meta.url),'utf8');
const block=(start:string)=>{const from=css.indexOf(start);assert.ok(from>=0,start);return css.slice(from,css.indexOf('\n}',from));};
const tokens=(text:string)=>new Map([...text.matchAll(/(--[a-z-]+):(#[0-9a-f]{3,6})\b/g)].map(m=>[m[1]!,m[2]!.length===4?'#'+[...m[2]!.slice(1)].map(c=>c+c).join(''):m[2]!]));
const channel=(value:number)=>value<=.04045?value/12.92:((value+.055)/1.055)**2.4;
const light=(hex:string)=>.2126*channel(parseInt(hex.slice(1,3),16)/255)+.7152*channel(parseInt(hex.slice(3,5),16)/255)+.0722*channel(parseInt(hex.slice(5,7),16)/255);
const contrast=(a:string,b:string)=>{const [low,high]=[light(a),light(b)].sort((x,y)=>x-y) as [number,number];return (high+.05)/(low+.05);};
import {colors} from './model.ts';
import {shadesOf} from './palette.ts';
const papers=colors.map(name=>'--paper-'+name);
const surfaces=['--gc-canvas','--gc-surface','--gc-surface-tonal'];

for(const [theme,start] of [['light',':root{\n'],['dark',':root[data-gc-theme=dark]{\n']] as const)test(`text and marks can be seen on every background, ${theme}`,()=>{
 const color=tokens(block(start)),get=(name:string)=>{const value=color.get(name);assert.ok(value,`${theme} has no ${name}`);return value;};
 const pairs:[string,string][]=[['--gc-on-brand','--gc-brand'],['--gc-on-brand-container','--gc-brand-container'],['--on-mark-ink','--mark-ink'],['--toast-action','--gc-text'],['--gc-text','--mark'],['--mark-ink','--gc-brand-container'],
  ['--field-text','--field'],['--field-soft','--field'],['--field-bar','--field'],['--on-field-choice','--field-choice'],
  ...[...papers,...surfaces].flatMap(back=>[['--gc-text',back],['--mark-ink',back],['--gc-text-soft',back]] as [string,string][]),...surfaces.map(back=>['--gc-focus-ring',back] as [string,string])];
 for(const [front,back] of pairs){const value=contrast(get(front),get(back));assert.ok(value>=4.5,`${front} on ${back} is ${value.toFixed(2)}, and 4.5 is needed`);}
});

test('the style sheet has the shades of the palette, and each color has its class',()=>{
 for(const name of colors){
  for(const [start,key] of [[':root{\n','paper'],[':root[data-gc-theme=dark]{\n','paperDark']] as const)assert.equal(tokens(block(start)).get('--paper-'+name),shadesOf(name)[key],name+' '+key);
  assert.ok(css.includes(`.paper-${name}{--paper:var(--paper-${name})}`),name);
 }
});

test('yellow is only a fill, never a mark or a letter',()=>{
 const rules=css.slice(css.indexOf('*{box-sizing'));
 assert.deepEqual(rules.match(/(?<![-\w])(?:color|stroke|border-color|accent-color|text-decoration-color|box-shadow|outline):[^;}]*var\(--gc-brand\)/g),null);
 assert.doesNotMatch(rules,/#[0-9a-f]{6}\b/i,'colors belong in the tokens at the top');
});
test('a finger never leaves a mouse effect behind: every hover style needs a device that can hover',()=>{
 let rest=css;
 for(let from;(from=rest.indexOf('@media(hover:hover){'))>=0;){let depth=0,to=rest.indexOf('{',from);do{if(rest[to]==='{')depth++;if(rest[to]==='}')depth--;to++;}while(depth);rest=rest.slice(0,from)+rest.slice(to);}
 assert.deepEqual(rest.match(/[^{}]*:hover[^{}]*/g),null);assert.ok(css.length>rest.length);
});
