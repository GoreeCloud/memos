import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {blank,colors,create,type Memo} from './model.ts';
import {shadesOf} from './palette.ts';
import {fileName,markdownFiles,memosToPage,memoToMarkdown,pageColors} from './export.ts';
import {crc32,zip} from './zip.ts';
const note=(id:string,extra:Partial<Memo>={}):Memo=>({...create({...blank(),title:id,body:'x'},id,'2026-12-25T08:00:00Z'),...extra});
const name=(memo:Memo)=>memo.title||'Untitled memo';
const titles=(memos:Memo[])=>(id:string)=>{const found=memos.find(m=>m.id===id);return found?name(found):null;};
const text=(data:Uint8Array)=>new TextDecoder().decode(data);
// Reads the zip back by its own directory, the way other programs do.
export function unzip(bytes:Uint8Array):Map<string,string>{
 const view=new DataView(bytes.buffer,bytes.byteOffset),end=bytes.length-22;assert.equal(view.getUint32(end,true),0x06054b50);
 const files=new Map<string,string>();let at=view.getUint32(end+16,true);
 for(let i=0;i<view.getUint16(end+10,true);i++){
  assert.equal(view.getUint32(at,true),0x02014b50);const size=view.getUint32(at+24,true),length=view.getUint16(at+28,true),start=view.getUint32(at+42,true),path=text(bytes.subarray(at+46,at+46+length));
  assert.equal(view.getUint32(start,true),0x04034b50);const data=bytes.subarray(start+30+length,start+30+length+size);assert.equal(crc32(data),view.getUint32(at+16,true));
  assert.equal(view.getUint16(at+8,true)&0x0800,0x0800);files.set(path,text(data));at+=46+length;
 }
 assert.equal(at,end);return files;
}
test('file names are safe on every system',()=>{
 for(const [title,expected] of [['Soup: that/worked?','Soup that worked'],['../../etc/passwd','etc passwd'],['..','Untitled memo'],['CON','CON memo'],['nul.txt','nul.txt memo'],['trailing. ','trailing'],['a\u202egpj.exe','a gpj.exe'],['\u0000\n','Untitled memo'],['Crème brûlée 🍮','Crème brûlée 🍮']])assert.equal(fileName(title),expected,title);
 assert.equal(Array.from(fileName('🍮'.repeat(200))).length,80);
});
test('Markdown keeps the words, the ticks and what belongs to a memo',()=>{
 const memo=note('Trip',{body:'**Leave** early\n',labels:['Travel','A "b"'],pinned:true,color:'sky',items:[{id:'1',text:'Boots',done:true},{id:'2',text:'Rope',done:false}]});
 assert.equal(memoToMarkdown(memo,()=>null),'---\nupdated: 2026-12-25T08:00:00Z\nlabels: ["Travel","A \\"b\\""]\npinned: true\ncolor: sky\n---\n\n# Trip\n\n**Leave** early\n\n- [x] Boots\n- [ ] Rope\n');
 assert.equal(memoToMarkdown(note('x',{title:'',body:'Only words'}),()=>null),'---\nupdated: 2026-12-25T08:00:00Z\n---\n\nOnly words\n');
});
test('links between files work from every folder, and same titles get their own file',()=>{
 const memos=[note('a',{title:'Plan (draft) [1]',body:'[[memo:b]] [[memo:c]] [[memo:gone]]'}),note('b',{title:'soup',body:'[[memo:a]]',status:'archived'}),note('c',{title:'Soup'}),note('d',{title:'SOUP'})];
 const files=new Map(markdownFiles(memos,name,titles(memos)).map(file=>[file.name,text(file.data)]));
 assert.deepEqual([...files.keys()].sort(),['Archive/soup.md','Plan (draft) [1].md','SOUP (2).md','Soup.md']);
 assert.match(files.get('Plan (draft) [1].md')!,/\[soup\]\(Archive\/soup\.md\) \[Soup\]\(Soup\.md\) Memo not available/);
 assert.match(files.get('Archive/soup.md')!,/archived: true[\s\S]*\[Plan \(draft\) \\\[1\\\]\]\(\.\.\/Plan%20%28draft%29%20%5B1%5D\.md\)/);
});
test('the zip can be read back, with names in any language',()=>{
 const files=[{name:'Crème 🍮.md',data:new TextEncoder().encode('é\n'),date:new Date(2026,11,25,8,30,10)},{name:'Archive/empty.md',data:new Uint8Array(),date:new Date(1970,0,1)}];
 assert.deepEqual([...unzip(zip(files))],[['Crème 🍮.md','é\n'],['Archive/empty.md','']]);assert.equal(crc32(new TextEncoder().encode('123456789')),0xcbf43926);assert.equal(unzip(zip([])).size,0);
});
test('the page shows every memo and can never run anything from one',()=>{
 const bad='<img src=x onerror=alert(1)> </style><script>alert(1)</script> [x](javascript:alert(1)) https://a.example/"onmouseover="x';
 const memos=[note('a',{title:bad,body:bad+'\n\n> '+bad+'\n\n```\n'+bad+'\n```\n[[memo:b]] [[memo:gone]]',labels:['"><b>'],items:[{id:'1',text:bad+' [[memo:b]]',done:true}],pinned:true}),note('b',{title:'Tom & "Al"'}),note('c',{status:'archived'})];
 const page=memosToPage(memos,{heading:bad,titleOf:titles(memos),date:value=>value.slice(0,10),now:'2026-12-25T10:00:00Z'});
 const inside=page.replace(/<!doctype html>[\s\S]*?<\/head>/,'');
 assert.doesNotMatch(inside,/<(img|script|style|b)\b|href="javascript|\son\w+="/i);assert.equal(page.match(/<script|<\/style>/g)!.length,1);
 assert.match(page,/default-src 'none'/);assert.match(page,/<a class="memo" href="#memo-b">Tom &#38; &#34;Al&#34;<\/a>/);assert.match(page,/Memo not available/);
 assert.equal(page.match(/<article /g)!.length,3);assert.match(page,/3 memos, saved on 2026-12-25/);assert.match(page,/<h2>Archive <small>1<\/small><\/h2>/);
 assert.match(memosToPage([memos[1]],{heading:'One',titleOf:()=>null,date:v=>v,now:'n'}),/1 memo, saved on n/);
});
test('the page puts finished items where the reader has them',()=>{
 const memo=note('a',{items:[{id:'1',text:'Boots',done:true},{id:'2',text:'Rope',done:false}]}),order=(tickedLast:boolean)=>[...memosToPage([memo],{heading:'x',titleOf:()=>null,date:v=>v,now:'n',tickedLast}).matchAll(/<span>(Boots|Rope)/g)].map(m=>m[1]);
 assert.deepEqual([order(false),order(true)],[['Boots','Rope'],['Rope','Boots']]);
});
test('the page has the colors of the app',()=>{
 const css=readFileSync(new URL('../apps/web/style.css',import.meta.url),'utf8');
 for(const [theme,start] of [['light',':root{\n'],['dark',':root[data-gc-theme=dark]{\n']] as const){
  const from=css.indexOf(start),block=css.slice(from,css.indexOf('\n}',from)),names:Record<string,string>={canvas:'gc-canvas',text:'gc-text','text-soft':'gc-text-soft',ink:'mark-ink','on-ink':'on-mark-ink',edge:'edge',shade:'shade'};
  for(const [key,value] of Object.entries(pageColors[theme]))assert.ok(block.includes(`--${names[key]??'paper-'+key}:${value};`),`${theme} ${key}`);
 }
});

test('every color is on the page: a name as it is, an own one with its shades, an unknown one plain',()=>{
 const memos=[note('a',{title:'Trip',color:'future-1'}),note('b',{title:'Own',color:'#e66b73'}),note('c',{title:'Old',color:'moss'}),note('d',{title:'Red',color:'red'})];
 const page=memosToPage(memos,{heading:'x',titleOf:()=>null,date:v=>v,now:'n'});
 assert.deepEqual([...page.matchAll(/class="paper-([a-z]+)"/g)].map(match=>match[1]).sort(),['green','neutral','own','red']);assert.ok(!page.includes('future-1'));
 assert.ok(page.includes(`class="paper-own" style="--own:${shadesOf('#e66b73').paper};--own-dark:${shadesOf('#e66b73').paperDark}"`));
 for(const name of colors)assert.ok(page.includes(`.paper-${name}{--paper:var(--${name})}`),name);
 assert.ok(memoToMarkdown(memos[0]!,()=>null).includes('\ncolor: future-1\n'));
 assert.ok(memoToMarkdown(memos[1]!,()=>null).includes('\ncolor: "#e66b73"\n'),'a # without quotes begins a comment');
});
