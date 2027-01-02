// Memos for other apps and for people: Markdown files, or one web page. Memo text is data here:
// it can never become a path outside the zip, or markup and script in the page.
import {itemsToLines,orderItems} from './checklist.ts';
import {parseMarkdown,type Inline} from './markdown.ts';
import {compareUTC,type Memo,type Status} from './model.ts';
import {shadesOf,shownColor,sources} from './palette.ts';
import {NOT_AVAILABLE} from './names.ts';
import type {ZipFile} from './zip.ts';

const code=/\[\[memo:([A-Za-z0-9][A-Za-z0-9-]{0,79})\]\]/g;
type Naming=(memo:Memo)=>string;
const folders:Record<Status,string>={active:'',archived:'Archive/',trashed:'Trash/'};
const order=(memos:readonly Memo[])=>[...memos].sort((a,b)=>Number(b.pinned)-Number(a.pinned)||compareUTC(b.updatedAt,a.updatedAt)||a.id.localeCompare(b.id));

// A name that Windows, macOS, Linux and Android all accept.
export function fileName(title:string):string{
 const clean=Array.from(title.normalize('NFC').replace(/[\\/:*?"<>|\u0000-\u001f\u007f-\u009f\u200e\u200f\u202a-\u202e\u2066-\u2069]/g,' ').replace(/\s+/g,' ').trim()).slice(0,80).join('').replace(/^[. ]+|[. ]+$/g,'').trim();
 return !clean?'Untitled memo':/^(con|prn|aux|nul|com\d|lpt\d)(\..*)?$/i.test(clean)?clean+' memo':clean;
}
function paths(memos:readonly Memo[],nameOf:Naming):Map<string,string>{
 const taken=new Set<string>(),result=new Map<string,string>();
 for(const memo of memos){
  const base=folders[memo.status]+fileName(nameOf(memo));let path=base;
  // Some systems see Soup.md and soup.md as one file.
  for(let n=2;taken.has(path.toLocaleLowerCase());n++)path=`${base} (${n})`;
  taken.add(path.toLocaleLowerCase());result.set(memo.id,path+'.md');
 }
 return result;
}
const linkText=(name:string)=>name.replace(/[\\[\]]/g,'\\$&').replace(/\s+/g,' ');
export function memoToMarkdown(memo:Memo,titleOf:(id:string)=>string|null,pathOf:(id:string)=>string|undefined=()=>undefined):string{
 const up=folders[memo.status]?'../':'';
 const links=(text:string)=>text.replace(code,(_,id:string)=>{
  const name=titleOf(id),path=pathOf(id);
  return name===null?NOT_AVAILABLE:path?`[${linkText(name)}](${encodeURI(up+path).replace(/[()#?]/g,c=>'%'+c.charCodeAt(0).toString(16).toUpperCase())})`:name;
 });
 const about=['updated: '+memo.updatedAt,...(memo.labels.length?['labels: '+JSON.stringify(memo.labels)]:[]),...(memo.pinned?['pinned: true']:[]),...(memo.status!=='active'?[memo.status+': true']:[]),...(memo.color!=='neutral'?['color: '+(memo.color.startsWith('#')?JSON.stringify(memo.color):memo.color)]:[])];
 return ['---\n'+about.join('\n')+'\n---',memo.title&&'# '+memo.title,links(memo.body).trimEnd(),links(itemsToLines(memo.items))].filter(part=>part.trim()).join('\n\n')+'\n';
}
export function markdownFiles(memos:readonly Memo[],nameOf:Naming,titleOf:(id:string)=>string|null):ZipFile[]{
 const sorted=order(memos),path=paths(sorted,nameOf),encoder=new TextEncoder();
 return sorted.map(memo=>({name:path.get(memo.id)!,data:encoder.encode(memoToMarkdown(memo,titleOf,id=>path.get(id))),date:new Date(memo.updatedAt)}));
}

const escape=(text:string)=>text.replace(/[&<>"']/g,c=>`&#${c.charCodeAt(0)};`);
type Page={heading:string;titleOf:(id:string)=>string|null;date:(value:string)=>string;now:string;tickedLast?:boolean};
const papersOf=(shade:'paper'|'paperDark'):Record<string,string>=>Object.fromEntries(Object.keys(sources).map(name=>[name,shadesOf(name)[shade]]));
export const pageColors:Record<'light'|'dark',Record<string,string>>={
 light:{canvas:'#f7f5ef',text:'#23200f','text-soft':'#5d5847',ink:'#7d5700','on-ink':'#fff',edge:'rgba(35,32,15,.09)',shade:'rgba(35,32,15,.06)',neutral:'#fff',...papersOf('paper')},
 dark:{canvas:'#151410',text:'#f5f2e8','text-soft':'#c1bba8',ink:'#ffcf4d','on-ink':'#2a1e00',edge:'rgba(255,255,255,.09)',shade:'rgba(255,255,255,.08)',neutral:'#22211a',...papersOf('paperDark')},
};
const tokens=(colors:Record<string,string>)=>':root{'+Object.entries(colors).map(([name,value])=>`--${name}:${value}`).join(';')+'}';
const style=`${tokens(pageColors.light)}@media screen and (prefers-color-scheme:dark){${tokens(pageColors.dark)}}
*{box-sizing:border-box}html{color-scheme:light dark;-webkit-text-size-adjust:100%}body{max-width:1100px;margin:0 auto;padding:36px 24px 60px;background:var(--canvas);color:var(--text);font:400 15px/1.5 Inter,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
h1,h2,h3,p,ul,ol,pre,blockquote{margin:0;padding:0}h1{font-size:30px;line-height:1.15;letter-spacing:-.03em;overflow-wrap:anywhere}header p,footer,.soft{color:var(--text-soft)}
section{margin-top:30px}section>h2{margin-bottom:12px;font-size:14px;font-weight:650;color:var(--text-soft)}section>h2 small{margin-left:4px;font-weight:600}
.board{columns:3 290px;column-gap:16px}article{break-inside:avoid;margin-bottom:16px;padding:18px;border-radius:20px;background:var(--paper);box-shadow:0 0 0 1px var(--edge);line-height:22px;overflow-wrap:anywhere}article:target{outline:3px solid var(--ink)}article>*+*{margin-top:8px}
article h3{font-size:17px;line-height:1.35;letter-spacing:-.012em}.thought .text{font-size:21px;line-height:29px;font-weight:600;letter-spacing:-.018em}.text>*+*{margin-top:8px}.text .h1{font-size:1.2em}.text .h2{font-size:1.1em}.h1,.h2,.h3{font-weight:700}
.text ul{padding-left:20px}.text ol{padding-left:24px}.d1{margin-left:16px}.d2,.d3,.d4{margin-left:32px}blockquote{padding-left:12px;color:var(--text-soft);border-left:3px solid var(--edge)}hr{border:0;border-top:1px solid var(--edge)}code{font:13px/1.5 ui-monospace,Menlo,Consolas,monospace;padding:1px 5px;border-radius:6px;background:var(--shade)}pre{padding:10px 12px;border-radius:12px;background:var(--shade);white-space:pre-wrap}pre code{padding:0;background:none}
a{color:inherit;text-decoration-color:var(--ink);text-decoration-thickness:2px;text-underline-offset:3px}.memo{font-weight:600}.items{list-style:none}.items li{display:flex;gap:10px;padding:3px 0}.items i{flex:none;width:17px;height:17px;margin-top:3px;border-radius:4px;box-shadow:inset 0 0 0 1.5px var(--text-soft)}.items .done{color:var(--text-soft)}.items .done span{text-decoration:line-through}
.items .done i{background:var(--ink);box-shadow:none}.items .done i::after{content:"";display:block;width:4px;height:8px;margin:3px 0 0 6px;border:solid var(--on-ink);border-width:0 2px 2px 0;transform:rotate(45deg)}
.labels{display:flex;flex-wrap:wrap;gap:6px;list-style:none}.labels li{padding:2px 10px;border-radius:99px;background:var(--shade);font-size:12.5px;font-weight:550;line-height:1.55}.when{margin-top:12px;font-size:12.5px;color:var(--text-soft)}.when span{margin-left:8px}footer{margin-top:30px;font-size:13px}
@media print{body{max-width:none;padding:0}.board{columns:2}article{box-shadow:none;border:1px solid var(--edge)}article,.items i,.labels li{-webkit-print-color-adjust:exact;print-color-adjust:exact}}`;

function inline(nodes:readonly Inline[],link:(id:string)=>string):string{
 return nodes.map(node=>{
  switch(node.kind){
   case 'text':return escape(node.text);
   case 'code':return '<code>'+escape(node.text)+'</code>';
   case 'strong':return '<strong>'+inline(node.children,link)+'</strong>';
   case 'em':return '<em>'+inline(node.children,link)+'</em>';
   case 'strike':return '<s>'+inline(node.children,link)+'</s>';
   case 'link':return `<a href="${escape(node.href)}" target="_blank" rel="noopener noreferrer">${inline(node.children,link)}</a>`;
   case 'memo':return link(node.id);
  }
 }).join('');
}
function body(source:string,link:(id:string)=>string):string{
 const row=(nodes:readonly Inline[])=>inline(nodes,link),lines=(rows:readonly Inline[][])=>rows.map(row).join('<br>');
 return parseMarkdown(source).map(block=>{
  switch(block.kind){
   case 'heading':return `<p class="h${block.level}" role="heading" aria-level="${block.level+3}">${row(block.children)}</p>`;
   case 'paragraph':return '<p>'+lines(block.lines)+'</p>';
   case 'quote':return '<blockquote>'+lines(block.lines)+'</blockquote>';
   case 'code':return '<pre><code>'+escape(block.text)+'</code></pre>';
   case 'rule':return '<hr>';
   case 'list':{const items=block.items.map(item=>`<li${item.depth?` class="d${item.depth}"`:''}>${row(item.children)}</li>`).join('');return block.ordered?`<ol start="${block.start}">${items}</ol>`:'<ul>'+items+'</ul>';}
  }
 }).join('');
}
export function memosToPage(memos:readonly Memo[],{heading,titleOf,date,now,tickedLast=false}:Page):string{
 const sorted=order(memos),here=new Set(sorted.map(memo=>memo.id));
 const link=(id:string)=>{const name=titleOf(id);return name===null?`<em class="soft">${NOT_AVAILABLE}</em>`:here.has(id)?`<a class="memo" href="#memo-${id}">${escape(name)}</a>`:`<strong>${escape(name)}</strong>`;};
 const plain=(text:string)=>{let at=0,html='';for(const match of text.matchAll(code)){html+=escape(text.slice(at,match.index))+link(match[1]);at=match.index+match[0].length;}return html+escape(text.slice(at));};
 const article=(memo:Memo)=>{
  const thought=!memo.title&&!memo.items.length&&memo.body.length<=70&&!memo.body.includes('\n'),done=memo.items.filter(item=>item.done).length;
  return `<article id="memo-${memo.id}" class="paper-${shownColor(memo.color)}${thought?' thought':''}"${shownColor(memo.color)==='own'?` style="--own:${shadesOf(memo.color).paper};--own-dark:${shadesOf(memo.color).paperDark}"`:''}>`+(memo.title?`<h3>${escape(memo.title)}</h3>`:'')+(memo.body.trim()?`<div class="text">${body(memo.body,link)}</div>`:'')
  +(memo.items.length?`<ul class="items">${orderItems(memo.items,tickedLast).map(item=>`<li${item.done?' class="done"':''}><i role="img" aria-label="${item.done?'Done':'Not done'}"></i><span>${plain(item.text)}</span></li>`).join('')}</ul>`:'')
  +(memo.labels.length?`<ul class="labels" aria-label="Labels">${memo.labels.map(label=>`<li>${escape(label)}</li>`).join('')}</ul>`:'')
  +`<p class="when"><time datetime="${memo.updatedAt}">${escape(date(memo.updatedAt))}</time>${memo.items.length?`<span>${done} of ${memo.items.length} done</span>`:''}</p></article>`;
 };
 const pinned=sorted.filter(memo=>memo.status==='active'&&memo.pinned),rest=sorted.filter(memo=>memo.status==='active'&&!memo.pinned);
 const section=(title:string,rows:Memo[])=>rows.length?`<section${title?` aria-label="${title}"`:''}>${title?`<h2>${title}${title==='Everything else'?'':` <small>${rows.length}</small>`}</h2>`:''}<div class="board">${rows.map(article).join('\n')}</div></section>`:'';
 const papers=['neutral',...Object.keys(sources)].map(name=>`.paper-${name}{--paper:var(--${name})}`).join('')+'.paper-own{--paper:var(--own)}@media screen and (prefers-color-scheme:dark){.paper-own{--paper:var(--own-dark)}}';
 return `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="no-referrer"><title>${escape(heading)}</title><style>${style}
${papers}</style></head><body>
<header><h1>${escape(heading)}</h1><p>${memos.length} ${memos.length===1?'memo':'memos'}, saved on ${escape(date(now))}</p></header>
<main>${[section(pinned.length?'Pinned':'',pinned),section(pinned.length?'Everything else':'',rest),section('Archive',sorted.filter(memo=>memo.status==='archived')),section('Trash',sorted.filter(memo=>memo.status==='trashed'))].filter(Boolean).join('\n')}</main>
<footer>Saved with GoreeCloud Memos.</footer></body></html>
`;
}
