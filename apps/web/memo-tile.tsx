import {memo as remember,type MouseEvent} from 'react';
import type {Item,Memo} from '../../core/model.ts';
import {paper} from './colors.tsx';
import {orderItems} from '../../core/checklist.ts';
import {plainNames} from '../../core/names.ts';
import {Highlight,RichText} from './rich-text.tsx';
import {Icon} from './icons.tsx';
import {shortDate,fullDate} from './dates.ts';

export type TileActions={
 open:(memo:Memo)=>void;select:(memo:Memo)=>void;pin:(memo:Memo)=>void;archive:(memo:Memo)=>void;restore:(memo:Memo)=>void;
 tick:(memo:Memo,item:Item)=>void;menu:(memo:Memo,at:{x:number;y:number},from:HTMLElement|null)=>void;
 memoTitle:(id:string)=>string|null;openById:(id:string)=>void;
};
type Props={memo:Memo;query:string;selected:boolean;selecting:boolean;lines:number|null;tickedLast:boolean;actions:TileActions};
export const MAX_TILE_ITEMS=8;
const named=(memo:Pick<Memo,'title'|'body'|'items'>)=>memo.title||memo.body.replace(/\[\[memo:[^\]]*\]\]/g,'').replace(/[#*_~`>]/g,'').trim().split('\n')[0].slice(0,60)||memo.items.find(i=>i.text)?.text.replace(/\[\[memo:[^\]]*\]\]/g,'').trim().slice(0,60)||'Untitled memo';
const names=new WeakMap<object,string>();
export function nameOf(memo:Pick<Memo,'title'|'body'|'items'>):string{let name=names.get(memo);if(name===undefined)names.set(memo,name=named(memo));return name;}
// A link cut in half would show its code.
const beginning=(body:string,length:number)=>body.length<=length?body:body.slice(0,length).replace(/\[\[memo:[^\]]*\]?$/,'');
// A short thought on its own reads better large, and gives the board its rhythm.
export const isShortThought=(memo:Memo)=>!memo.title&&!memo.items.length&&memo.body.length<=70&&!memo.body.includes('\n');

export const MemoTile=remember(function MemoTile({memo,query,selected,selecting,lines,tickedLast,actions}:Props){
 const name=nameOf(memo),active=memo.status==='active',ordered=orderItems(memo.items,tickedLast);
 const limit=lines===null?ordered.length:Math.max(MAX_TILE_ITEMS,lines-4),hidden=ordered.length-limit,done=memo.items.filter(i=>i.done).length;
 const context=(event:MouseEvent)=>{
  // Links and selected text keep the browser's own menu.
  if((event.target as HTMLElement).closest('a')||window.getSelection()?.toString())return;
  event.preventDefault();actions.menu(memo,{x:event.clientX,y:event.clientY},(event.currentTarget as HTMLElement).querySelector('.tile-open'));
 };
 return <article {...paper(memo.color,'tile'+(selected?' selected':'')+(isShortThought(memo)?' thought':''))} onContextMenu={context}>
  <button type="button" className="tile-open" data-memo={memo.id} aria-label={(selecting?(selected?'Deselect: ':'Select: '):'Open: ')+name} aria-pressed={selecting?selected:undefined} onClick={event=>selecting||event.ctrlKey||event.metaKey?actions.select(memo):actions.open(memo)}/>
  {memo.title&&<h3><Highlight text={memo.title} query={query}/></h3>}
  {memo.body.trim()&&<div className="tile-body" style={lines===null?undefined:{maxHeight:`calc(${lines} * var(--tile-line))`}}><RichText source={lines===null?memo.body:beginning(memo.body,lines*160)} query={query} memoTitle={actions.memoTitle} openMemo={actions.openById}/></div>}
  {ordered.length>0&&<ul className="tile-items">{ordered.slice(0,limit).map(item=><li key={item.id}><div className={item.done?'item done':'item'}><label><input type="checkbox" aria-label={plainNames(item.text,actions.memoTitle)||'Empty item'} checked={item.done} disabled={!active||selecting} onChange={()=>actions.tick(memo,item)}/></label><span aria-hidden="true"><Highlight text={plainNames(item.text,actions.memoTitle)} query={query}/></span></div></li>)}{hidden>0&&<li className="more-items">{hidden} more</li>}</ul>}
  {memo.labels.length>0&&<ul className="tile-labels" aria-label="Labels">{memo.labels.map(label=><li key={label}><Highlight text={label} query={query}/></li>)}</ul>}
  <footer><span className="tile-meta"><time dateTime={memo.updatedAt} title={fullDate(memo.updatedAt)}>{shortDate(memo.updatedAt)}</time>{memo.items.length>0&&<span>{done} of {memo.items.length} done</span>}</span>
   <span className="tile-actions">
    {active?<button type="button" className="quick" aria-label={'Archive: '+name} title="Archive" onClick={()=>actions.archive(memo)}><Icon name="archive" size={18}/></button>:
     <button type="button" aria-label={'Restore: '+name} title="Restore" onClick={()=>actions.restore(memo)}><Icon name="restore" size={18}/></button>}
    <button type="button" aria-haspopup="menu" aria-label={'More actions: '+name} title="More actions" onClick={event=>{const box=event.currentTarget.getBoundingClientRect();actions.menu(memo,{x:box.left,y:box.bottom+6},event.currentTarget);}}><Icon name="more" size={18}/></button>
   </span></footer>
  {active&&<button type="button" className="tile-pin" aria-label={(memo.pinned?'Unpin: ':'Pin: ')+name} title={memo.pinned?'Unpin':'Pin'} aria-pressed={memo.pinned} onClick={()=>actions.pin(memo)}><Icon name={memo.pinned?'pinned':'pin'} size={18}/></button>}
  {selected&&<span className="tile-check"><Icon name="check" size={16}/></span>}
 </article>;
});
