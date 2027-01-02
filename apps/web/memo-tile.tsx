import {flushSync} from 'react-dom';
import {memo as remember,useLayoutEffect,useRef,useState,type MouseEvent} from 'react';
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
 /** Shows a long memo in full on the board, or shortens it again. */
 unfold:(memo:Memo)=>void;
};
type Props={memo:Memo;query:string;selected:boolean;selecting:boolean;lines:number|null;unfolded:boolean;tickedLast:boolean;actions:TileActions};
export const MAX_TILE_ITEMS=8;
// A button that only brings one or two lines more would be longer than what it hides.
export const SPARE=2;
const named=(memo:Pick<Memo,'title'|'body'|'items'>)=>memo.title||memo.body.replace(/\[\[memo:[^\]]*\]\]/g,'').replace(/[#*_~`>]/g,'').trim().split('\n')[0].slice(0,60)||memo.items.find(i=>i.text)?.text.replace(/\[\[memo:[^\]]*\]\]/g,'').trim().slice(0,60)||'Untitled memo';
const names=new WeakMap<object,string>();
export function nameOf(memo:Pick<Memo,'title'|'body'|'items'>):string{let name=names.get(memo);if(name===undefined)names.set(memo,name=named(memo));return name;}
// A link cut in half would show its code.
const beginning=(body:string,length:number)=>body.length<=length?body:body.slice(0,length).replace(/\[\[memo:[^\]]*\]?$/,'');
// A short thought on its own reads better large, and gives the board its rhythm.
export const isShortThought=(memo:Memo)=>!memo.title&&!memo.items.length&&memo.body.length<=70&&!memo.body.includes('\n');

export const MemoTile=remember(function MemoTile({memo,query,selected,selecting,lines:most,unfolded,tickedLast,actions}:Props){
 const lines=unfolded?null:most;
 const name=nameOf(memo),active=memo.status==='active',ordered=orderItems(memo.items,tickedLast);
 const few=lines===null?ordered.length:Math.max(MAX_TILE_ITEMS,lines-4),limit=ordered.length<=few+SPARE?ordered.length:few,hidden=ordered.length-limit,done=memo.items.filter(i=>i.done).length;
 const body=useRef<HTMLDivElement>(null),[cut,setCut]=useState(()=>lines!==null&&memo.body.length>lines*60);
 useLayoutEffect(()=>{
  const node=body.current;if(!node||lines===null)return;
  // Only what really does not fit is shortened. That depends on the width of the memo.
  const look=()=>setCut(!isShortThought(memo)&&(memo.body.length>lines*160||node.scrollHeight>(lines+SPARE)*parseFloat(getComputedStyle(node).lineHeight)+1));
  look();const sizes=new ResizeObserver(look);sizes.observe(node);return ()=>sizes.disconnect();
 },[memo,lines]);
 const short=lines!==null&&cut&&!!memo.body.trim(),folded=short||hidden>0;
 const fold=(event:MouseEvent)=>{
  const tile=(event.currentTarget as HTMLElement).closest('article')!;
  // Drawn at once. A frame later, the board may already have put away a memo that is far above.
  flushSync(()=>actions.unfold(memo));
  // A long memo that gets short again must not leave somebody further down the board.
  if(unfolded&&tile.getBoundingClientRect().top<80)tile.querySelector('.tile-open')!.scrollIntoView({block:'start'});
 };
 const context=(event:MouseEvent)=>{
  // Links and selected text keep the browser's own menu.
  if((event.target as HTMLElement).closest('a')||window.getSelection()?.toString())return;
  event.preventDefault();actions.menu(memo,{x:event.clientX,y:event.clientY},(event.currentTarget as HTMLElement).querySelector('.tile-open'));
 };
 return <article {...paper(memo.color,'tile'+(selected?' selected':'')+(isShortThought(memo)?' thought':''))} onContextMenu={context}>
  <button type="button" className="tile-open" data-memo={memo.id} aria-label={(selecting?(selected?'Deselect: ':'Select: '):'Open: ')+name} aria-pressed={selecting?selected:undefined} onClick={event=>selecting||event.ctrlKey||event.metaKey?actions.select(memo):actions.open(memo)}/>
  {memo.title&&<h3><Highlight text={memo.title} query={query}/></h3>}
  {memo.body.trim()&&<div ref={body} className={'tile-body'+(short?' cut':'')} style={short?{maxHeight:`calc(${lines} * var(--tile-line))`}:undefined}><RichText source={lines===null?memo.body:beginning(memo.body,lines*160)} query={query} memoTitle={actions.memoTitle} openMemo={actions.openById}/></div>}
  {ordered.length>0&&<ul className="tile-items">{ordered.slice(0,limit).map(item=><li key={item.id}><div className={item.done?'item done':'item'}><label><input type="checkbox" aria-label={plainNames(item.text,actions.memoTitle)||'Empty item'} checked={item.done} disabled={!active||selecting} onChange={()=>actions.tick(memo,item)}/></label><span aria-hidden="true"><Highlight text={plainNames(item.text,actions.memoTitle)} query={query}/></span></div></li>)}</ul>}
  {(folded||unfolded)&&<button type="button" className="tile-more" aria-expanded={unfolded} aria-label={(unfolded?'See less':short?'See more':`See ${hidden} more`)+': '+name} onClick={fold}>{unfolded?'See less':short?'See more':`See ${hidden} more`}<Icon name="chevronDown" size={16}/></button>}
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
