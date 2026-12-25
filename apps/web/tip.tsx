import {useEffect,useLayoutEffect,useRef,useState,type ReactNode} from 'react';
import {placeTip,type Box,type TipId,type TipPlace} from '../../core/guide.ts';

export type Guide={open:(id:TipId)=>boolean;done:(id:TipId)=>void;later:()=>void;off:()=>void};
export const press=()=>matchMedia('(pointer:coarse)').matches?'Tap':'Click';
const Pin=()=><svg width="34" height="34" viewBox="0 0 34 34" aria-hidden="true"><circle cx="17" cy="17" r="13" className="pin-head"/><circle cx="12.6" cy="12.6" r="3.4" className="pin-shine"/></svg>;

// A note pinned beside the control it talks about. It takes no focus and goes away once the
// person has done what it says. "target" and "keep" are looked up again, because the page moves.
export function Tip({when,target,keep,around,title,children,guide}:{when:boolean;target:()=>Element|null|undefined;keep?:()=>(Element|null)[];around?:(target:Element)=>Element|null;title:string;children:ReactNode;guide:Guide}){
 const [ready,setReady]=useState(false),[place,setPlace]=useState<(TipPlace&{ring:Box})|null>(null),note=useRef<HTMLElement>(null),find=useRef({target,keep,around});find.current={target,keep,around};
 useEffect(()=>{if(!when){setReady(false);setPlace(null);return;}const timer=setTimeout(()=>setReady(true),900);return ()=>clearTimeout(timer);},[when]);
 useLayoutEffect(()=>{
  if(!ready)return;
  let marked:Element|null=null;
  const look=()=>{
   const element=find.current.target()??null,size=note.current;
   if(marked!==element){marked?.removeAttribute('data-tipped');element?.setAttribute('data-tipped','');marked=element;}
   if(!element||!size){setPlace(null);return;}
   const ring=element.getBoundingClientRect(),next=placeTip(ring,{width:size.offsetWidth,height:size.offsetHeight},{width:innerWidth,height:window.visualViewport?.height??innerHeight},(find.current.keep?.()??[]).flatMap(item=>item?[item.getBoundingClientRect()]:[]),find.current.around?.(element)?.getBoundingClientRect());
   setPlace(old=>!next?null:old&&old.left===next.left&&old.top===next.top&&old.endX===next.endX&&old.endY===next.endY?old:{...next,ring:{left:ring.left,top:ring.top,width:ring.width,height:ring.height}});
  };
  look();const timer=setInterval(look,250);window.addEventListener('scroll',look,true);window.addEventListener('resize',look);
  return ()=>{clearInterval(timer);window.removeEventListener('scroll',look,true);window.removeEventListener('resize',look);marked?.removeAttribute('data-tipped');};
 },[ready]);
 if(!ready)return null;
 const middle=place?(place.pinY+place.endY)/2:0;
 return <div className={place?'tip shown':'tip'} data-tip>
  {place&&<svg className="tip-thread" aria-hidden="true"><rect x={place.ring.left-6} y={place.ring.top-6} width={place.ring.width+12} height={place.ring.height+12} rx={Math.min(place.ring.height/2+6,32)}/><path d={`M${place.pinX} ${place.pinY}C${place.pinX} ${middle},${place.endX} ${middle},${place.endX} ${place.endY}`}/></svg>}
  <section ref={note} className="tip-note" aria-label="Tip" aria-hidden={!place} inert={!place} style={place?{left:place.left,top:place.top}:undefined} onKeyDown={event=>{if(event.key==='Escape'){event.preventDefault();event.stopPropagation();guide.later();}}}>
   <h2>{title}</h2><p>{children}</p><div><button type="button" onClick={guide.later}>Later</button><button type="button" onClick={guide.off}>No more tips</button></div></section>
  {place&&<span className="tip-pin" style={{left:place.pinX-17,top:place.pinY-17}}><Pin/></span>}
  <p className="unseen" role="status">{place?<>Tip: {title}. {children}</>:''}</p>
 </div>;
}
