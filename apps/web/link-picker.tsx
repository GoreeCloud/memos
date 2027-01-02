import {forwardRef} from 'react';
import type {Memo} from '../../core/model.ts';
import {paper} from './colors.tsx';
import {splitMatches} from '../../core/markdown.ts';
import {nameOf} from './memo-tile.tsx';

export const PICKER='link-picker',optionId=(index:number)=>PICKER+'-'+index;
export const LinkPicker=forwardRef<HTMLDivElement,{found:readonly Memo[];query:string;current:number;choose:(memo:Memo)=>void}>(function LinkPicker({found,query,current,choose},ref){
 // Pressing a row must not take the cursor out of the text.
 return <div ref={ref} className="picker" onPointerDown={event=>event.preventDefault()} onMouseDown={event=>event.preventDefault()}>
  {found.length>0?<><ul id={PICKER} role="listbox" aria-label="Memos to link">{found.map((memo,index)=>{
   let marked=false;
   return <li key={memo.id} id={optionId(index)} role="option" aria-selected={index===current} onClick={()=>choose(memo)}><i {...paper(memo.color,'dot')}/><span>{splitMatches(nameOf(memo),query).map((part,i)=>{const first=part.match&&!marked;marked||=part.match;return first?<b key={i}>{part.text}</b>:part.text;})}</span>{memo.labels[0]&&<small>{memo.labels[0]}</small>}</li>;
  })}</ul><p className="picker-tip">Enter to link, Esc to close</p></>:<p className="picker-none">No memo has “{query.trim()}” in its name.</p>}
 </div>;
});
