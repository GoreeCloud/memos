// Memos are linked by a fixed code, so a new title never breaks a link. People only see names:
// [[memo:3f2a…]] in storage is [[Packing]] in the editor. Both directions live here.
import {compareUTC,type Memo} from './model.ts';
import {memoReference} from './links.ts';
import {splitMatches} from './markdown.ts';

export const NOT_AVAILABLE='Memo not available';
const MAX_NAME=80,MAX_SHOWN=MAX_NAME+8;
const code=/\[\[memo:([A-Za-z0-9][A-Za-z0-9-]{0,79})\]\]/g;
const bracketed=new RegExp(`\\[\\[([^\\[\\]\\n]{1,${MAX_SHOWN}})\\]\\]`,'g');

// A title as it can stand between the brackets: one line, no brackets, never mistaken for a code.
export function linkName(title:string):string{
 return title.replace(/\[/g,'(').replace(/\]/g,')').replace(/\s+/g,' ').trim().replace(/^memo:/i,'memo ').slice(0,MAX_NAME).trim()||'Untitled memo';
}
// For places that only show text, such as a checklist item or copied text.
export function plainNames(text:string,titleOf:(id:string)=>string|null):string{
 return text.replace(code,(_,id:string)=>titleOf(id)??NOT_AVAILABLE);
}

export type LinkRange={from:number;to:number;id:string};
// One of these lives as long as an open editor. A name stands for the same memo the whole time,
// also when two memos share a title or a title changes in another tab.
export class LinkNames{
 readonly #ids=new Map<string,string>();readonly #names=new Map<string,string>();
 readonly #titleOf:(id:string)=>string|null;readonly #named:(name:string)=>readonly string[];
 constructor(titleOf:(id:string)=>string|null,named:(name:string)=>readonly string[]){this.#titleOf=titleOf;this.#named=named;}
 nameOf(id:string):string{
  const known=this.#names.get(id);if(known)return known;
  const title=this.#titleOf(id),base=title===null?NOT_AVAILABLE:linkName(title);
  let name=base;for(let n=2;this.#ids.has(name);n++)name=`${base} (${n})`;
  this.#ids.set(name,id);this.#names.set(id,name);return name;
 }
 toNames(stored:string):string{return stored.replace(code,(_,id:string)=>'[['+this.nameOf(id)+']]');}
 // A name typed by hand becomes a link only when exactly one memo has it. Anything else stays as typed.
 #idOf(name:string):string|null{
  const known=this.#ids.get(name);if(known)return known;
  const found=this.#named(name);
  return found.length===1&&this.nameOf(found[0])===name?found[0]:null;
 }
 toCodes(shown:string):string{return shown.replace(bracketed,(whole,name:string)=>{const id=this.#idOf(name);return id?memoReference(id):whole;});}
 links(shown:string):LinkRange[]{
  return Array.from(shown.matchAll(bracketed)).flatMap(match=>{const id=this.#idOf(match[1]);return id?[{from:match.index,to:match.index+match[0].length,id}]:[];});
 }
}

// The unfinished link the cursor is in, if any: "[[pa" gives {from, query:"pa"}.
export function openLink(shown:string,caret:number):{from:number;query:string}|null{
 const start=Math.max(0,caret-MAX_NAME-2),match=/\[\[([^\[\]\n]*)$/.exec(shown.slice(start,caret));
 if(!match||/^[^\[\]\n]*\]\]/.test(shown.slice(caret,caret+MAX_SHOWN+2)))return null;
 return {from:start+match.index,query:match[1]};
}

// Titles that start with the words come first, then titles with a word that does, then the middle of a word.
export function suggestMemos(memos:Iterable<Memo>,query:string,titleOf:(memo:Memo)=>string,limit=5):Memo[]{
 const words=query.trim().toLocaleLowerCase(),found:{memo:Memo;rank:number}[]=[];
 for(const memo of memos){
  const title=titleOf(memo).toLocaleLowerCase(),at=title.indexOf(words);
  if(at<0)continue;
  const rank=at===0?0:title.split(/[^\p{L}\p{N}]+/u).some(word=>word.startsWith(words.split(' ')[0]))?1:2;
  // One or two letters in the middle of a word would match nearly every memo.
  if(rank<2||words.length>2)found.push({memo,rank});
 }
 return found.sort((a,b)=>a.rank-b.rank||compareUTC(b.memo.updatedAt,a.memo.updatedAt)||a.memo.id.localeCompare(b.memo.id)).slice(0,limit).map(entry=>entry.memo);
}

export const MAX_FOUND=1000;
export type Found={from:number;to:number};
export function findIn(text:string,query:string,limit=MAX_FOUND):Found[]{
 const found:Found[]=[];let at=0;
 if(!query.trim())return found;
 for(const part of splitMatches(text,query)){if(part.match&&found.push({from:at,to:at+part.text.length})>=limit)break;at+=part.text.length;}
 return found;
}

// Cuts the text into runs that each look one way, for the painted copy behind the text box.
export type Run={text:string;link?:'start'|'middle'|'end';match?:number;typing?:boolean};
export function paintRuns(text:string,links:readonly LinkRange[],matches:readonly Found[],firstMatch=0,typing?:number):Run[]{
 const cuts=[...new Set([0,text.length,...(typing===undefined?[]:[typing,typing+2]),...links.flatMap(({from,to})=>[from,from+2,to-2,to]),...matches.flatMap(({from,to})=>[from,to])])].sort((a,b)=>a-b);
 const runs:Run[]=[];let link=0,match=0;
 for(let i=0;i<cuts.length-1;i++){
  const from=cuts[i],run:Run={text:text.slice(from,cuts[i+1])};
  while(link<links.length&&links[link].to<=from)link++;
  while(match<matches.length&&matches[match].to<=from)match++;
  const inLink=links[link],inMatch=matches[match];
  if(inLink&&inLink.from<=from)run.link=from<inLink.from+2?'start':from>=inLink.to-2?'end':'middle';
  if(inMatch&&inMatch.from<=from)run.match=firstMatch+match;
  if(from===typing)run.typing=true;
  runs.push(run);
 }
 return runs;
}
