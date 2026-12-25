// A small Markdown reader for memos. It returns plain data, never HTML, so memo text
// cannot inject markup. Anything it does not recognise stays visible as typed text.
export type Inline=
 |{kind:'text';text:string}
 |{kind:'strong'|'em'|'strike';children:Inline[]}
 |{kind:'code';text:string}
 |{kind:'link';href:string;children:Inline[]}
 |{kind:'memo';id:string};
export type Block=
 |{kind:'heading';level:1|2|3;children:Inline[]}
 |{kind:'paragraph'|'quote';lines:Inline[][]}
 |{kind:'list';ordered:boolean;start:number;items:{depth:number;children:Inline[]}[]}
 |{kind:'code';text:string}
 |{kind:'rule'};

const MAX_NESTING=6;
const token=/\[\[memo:([A-Za-z0-9][A-Za-z0-9-]{0,79})\]\]|`([^`\n]+)`|\*\*(?=\S)([^\n]+?)(?<=\S)\*\*(?!\*)|~~(?=\S)([^\n]+?)(?<=\S)~~|(?<![\w*])\*(?=[^\s*])([^\n*]+?)(?<=[^\s*])\*(?!\w)|(?<!\w)_(?=[^\s_])([^\n_]+?)(?<=[^\s_])_(?!\w)|\[([^\]\n]{1,500})\]\(([^()\s]{1,2000})\)|https?:\/\/[^\s<>"']{1,2000}/g;

// Only ordinary web, mail and phone links become clickable.
export function safeHref(value:string):string|null{
 try{
  const url=new URL(value);
  return ['http:','https:','mailto:','tel:'].includes(url.protocol)&&!url.username&&!url.password?url.href:null;
 }catch{return null;}
}

export function parseInline(source:string,depth=0):Inline[]{
 const result:Inline[]=[];let index=0;
 const text=(value:string)=>{
  if(!value)return;
  const last=result.at(-1);
  if(last?.kind==='text')last.text+=value;else result.push({kind:'text',text:value});
 };
 if(depth>=MAX_NESTING)return source?[{kind:'text',text:source}]:[];
 for(const match of source.matchAll(token)){
  text(source.slice(index,match.index));
  let whole=match[0];
  const [,memo,code,strong,strike,star,underscore,label,target]=match;
  if(memo)result.push({kind:'memo',id:memo});
  else if(code)result.push({kind:'code',text:code});
  else if(strong)result.push({kind:'strong',children:parseInline(strong,depth+1)});
  else if(strike)result.push({kind:'strike',children:parseInline(strike,depth+1)});
  else if(star||underscore)result.push({kind:'em',children:parseInline(star||underscore,depth+1)});
  else if(label&&target){
   const href=safeHref(target);
   if(href)result.push({kind:'link',href,children:[{kind:'text',text:label}]});else text(whole);
  }else{
   // Sentence punctuation after a bare address is not part of it.
   whole=whole.replace(/[.,;:!?)\]]+$/,'');
   const href=safeHref(whole);
   if(href)result.push({kind:'link',href,children:[{kind:'text',text:whole}]});else text(whole);
  }
  index=match.index+whole.length;
 }
 text(source.slice(index));
 return result;
}

export function parseMarkdown(source:string):Block[]{
 const blocks:Block[]=[],lines=source.replace(/\r\n?/g,'\n').split('\n');
 for(let i=0;i<lines.length;i++){
  const line=lines[i];
  if(!line.trim())continue;
  if(/^```/.test(line)){
   const close=lines.findIndex((other,j)=>j>i&&/^```\s*$/.test(other));
   if(close>0){blocks.push({kind:'code',text:lines.slice(i+1,close).join('\n')});i=close;continue;}
  }
  const heading=/^(#{1,3})\s+(.+)$/.exec(line);
  if(heading){blocks.push({kind:'heading',level:heading[1].length as 1|2|3,children:parseInline(heading[2].trim())});continue;}
  if(/^\s*(?:-{3,}|\*{3,}|_{3,})\s*$/.test(line)){blocks.push({kind:'rule'});continue;}
  const item=listItem(line),previous=blocks.at(-1),adjacent=i>0&&!!lines[i-1].trim();
  if(item){
   if(previous?.kind==='list'&&previous.ordered===item.ordered&&adjacent)previous.items.push({depth:item.depth,children:item.children});
   else blocks.push({kind:'list',ordered:item.ordered,start:item.start,items:[{depth:item.depth,children:item.children}]});
   continue;
  }
  const quote=/^>\s?(.*)$/.exec(line),kind=quote?'quote':'paragraph',content=parseInline(quote?quote[1]:line);
  if(previous?.kind===kind&&adjacent)previous.lines.push(content);
  else blocks.push({kind,lines:[content]});
 }
 return blocks;
}

function listItem(line:string){
 const match=/^(\s*)(?:([-*+•])|(\d{1,9})[.)])\s+(.+)$/.exec(line);
 if(!match)return null;
 return {ordered:!match[2],start:match[3]?Number(match[3]):1,depth:Math.min(4,Math.floor(match[1].replace(/\t/g,'  ').length/2)),children:parseInline(match[4])};
}

// Finds every case-insensitive match so search results can be highlighted in place.
export function splitMatches(text:string,query:string):{text:string;match:boolean}[]{
 const needle=query.trim().toLocaleLowerCase(),haystack=text.toLocaleLowerCase();
 // Some letters change length when lowercased; highlighting would then be misplaced.
 if(!needle||haystack.length!==text.length)return [{text,match:false}];
 const parts:{text:string;match:boolean}[]=[];let index=0;
 for(let at=haystack.indexOf(needle);at>=0;at=haystack.indexOf(needle,index)){
  if(at>index)parts.push({text:text.slice(index,at),match:false});
  parts.push({text:text.slice(at,at+needle.length),match:true});
  index=at+needle.length;
 }
 if(index<text.length||!parts.length)parts.push({text:text.slice(index),match:false});
 return parts;
}
