import {useCallback,useEffect,useLayoutEffect,useMemo,useRef,useState,type ReactNode} from 'react';
import {columnCount,placeTiles,tilesInView,tileWidth} from '../../core/masonry.ts';
import type {Memo} from '../../core/model.ts';

const OVERSCAN=900,SCROLL_STEP=240;
type Props={memos:readonly Memo[];label:string;minTile:(width:number)=>number;layoutKey:string;estimate:(memo:Memo,width:number)=>number;render:(memo:Memo)=>ReactNode};

export function MasonryBoard({memos,label,minTile,layoutKey,estimate,render}:Props){
 const board=useRef<HTMLDivElement>(null);
 const heights=useRef(new Map<string,number>()),remembered=useRef({key:'',columns:new Map<string,number>()});
 const [width,setWidth]=useState(0),[range,setRange]=useState({from:-OVERSCAN,to:2_000}),[measured,measuredAgain]=useState(0),[settled,setSettled]=useState(false);
 const GAP=width<560?10:16,columns=columnCount(width,minTile(width),GAP),tile=tileWidth(width,columns,GAP);
 const measureKey=layoutKey+'|'+Math.round(tile),lastMeasureKey=useRef(measureKey);
 if(lastMeasureKey.current!==measureKey){lastMeasureKey.current=measureKey;heights.current=new Map();}

 // Guesses are kept per memo. Only a memo that changed is looked at again.
 const guesses=useRef({key:'',heights:new WeakMap<Memo,number>()}),order=useRef({memos,ids:[] as string[],version:0});
 if(guesses.current.key!==measureKey)guesses.current={key:measureKey,heights:new WeakMap()};
 if(order.current.memos!==memos||!order.current.version){
  const before=order.current.ids,ids=memos.map(memo=>memo.id),same=before.length===ids.length&&ids.every((id,i)=>id===before[i]);
  order.current={memos,ids:same?before:ids,version:order.current.version+(same&&order.current.version?0:1)};
 }
 const orderKey=measureKey+'|'+columns+'|'+order.current.version;
 const guessed=useMemo(()=>{
  const known=guesses.current.heights,all=new Float64Array(memos.length);
  for(let i=0;i<memos.length;i++){let height=known.get(memos[i]);if(height===undefined)known.set(memos[i],height=estimate(memos[i],tile));all[i]=height;}
  return all;
 },[memos,measureKey]);
 const layout=useMemo(()=>{
  if(remembered.current.key!==orderKey)remembered.current={key:orderKey,columns:new Map()};
  const placed=placeTiles(order.current.ids,heights.current,(_,index)=>guessed[index],columns,GAP,remembered.current.columns);
  remembered.current.columns=placed.columns;return placed;
 },[guessed,orderKey,tile,GAP,measured]);
 const shown=width?tilesInView(layout,range.from,range.to):[];

 const measure=useCallback((nodes:Iterable<HTMLElement>)=>{
  let changed=false;
  for(const node of nodes){
   const id=node.dataset.tile!,height=node.offsetHeight;
   if(height&&heights.current.get(id)!==height){heights.current.set(id,height);changed=true;}
  }
  if(changed)measuredAgain(n=>n+1);
 },[]);
 const sizes=useRef<ResizeObserver|null>(null);

 useLayoutEffect(()=>{
  const node=board.current!;
  const frame=new ResizeObserver(()=>setWidth(node.clientWidth));
  frame.observe(node);setWidth(node.clientWidth);
  sizes.current=new ResizeObserver(entries=>measure(entries.map(entry=>entry.target as HTMLElement)));
  return ()=>{frame.disconnect();sizes.current?.disconnect();};
 },[measure]);

 // New tiles are measured before the browser paints, so an estimate is never visible.
 const shownKey=shown.map(t=>t.id).join();
 useLayoutEffect(()=>{
  const nodes=board.current!.querySelectorAll<HTMLElement>(':scope > [data-tile]');
  measure(nodes);
  nodes.forEach(node=>sizes.current?.observe(node));
  return ()=>nodes.forEach(node=>sizes.current?.unobserve(node));
 },[shownKey,measureKey,measure]);
 useEffect(()=>{if(width){const id=requestAnimationFrame(()=>setSettled(true));return ()=>cancelAnimationFrame(id);}},[width]);

 useEffect(()=>{
  let frame=0;
  const update=()=>{
   frame=0;
   // The board can already have left the page when this frame comes.
   const node=board.current;if(!node)return;
   const offset=-node.getBoundingClientRect().top,from=offset-OVERSCAN,to=offset+window.innerHeight+OVERSCAN;
   setRange(old=>Math.abs(old.from-from)<SCROLL_STEP&&Math.abs(old.to-to)<SCROLL_STEP?old:{from,to});
  };
  const schedule=()=>{frame||=requestAnimationFrame(update);};
  update();
  window.addEventListener('scroll',schedule,{passive:true});window.addEventListener('resize',schedule);
  // Pinned memos, a message or labels above this board can change its place without a scroll.
  const above=new ResizeObserver(schedule);above.observe(board.current!.closest('main')??document.body);
  return ()=>{cancelAnimationFrame(frame);above.disconnect();window.removeEventListener('scroll',schedule);window.removeEventListener('resize',schedule);};
 },[layout.height>0]);

 return <div ref={board} className="board" role="list" aria-label={label} data-settled={settled} style={{height:layout.height}}>
  {shown.map(place=><div key={place.id} role="listitem" data-tile={place.id} className="slot"
   aria-setsize={memos.length} aria-posinset={place.index+1}
   style={{width:tile,transform:`translate(${Math.round(place.column*(tile+GAP))}px, ${Math.round(place.top)}px)`}}>{render(memos[place.index])}</div>)}
 </div>;
}
