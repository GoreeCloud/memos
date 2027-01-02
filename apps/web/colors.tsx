import {createContext,useContext,useEffect,useLayoutEffect,useRef,useState,type CSSProperties,type KeyboardEvent,type PointerEvent} from 'react';
import {colors,type Color} from '../../core/model.ts';
import {colorName,fromHsv,nearby,readColor,sameColor,shade,shadesOf,shownColor,sources,toHsv,ways,written,type Hsv,type Shades,type Way} from '../../core/palette.ts';
import {Icon} from './icons.tsx';

/** The colors used last, and how to remember one. */
export const Recent=createContext<{recent:readonly Color[];used:(color:Color)=>void}>({recent:[],used:()=>{}});
const shadeStyle=(shades:Shades)=>({'--own':shades.paper,'--own-dark':shades.paperDark,'--own-label':shades.label,'--own-label-dark':shades.labelDark}) as CSSProperties;
/** What makes an element the paper of a memo. A color that somebody made brings its shades along. */
export function paper(color:Color,more=''):{className:string;style?:CSSProperties}{
 const name=shownColor(color),className=(more&&more+' ')+'paper-'+name;
 return name==='own'?{className,style:shadeStyle(shadesOf(color))}:{className};
}

// The circles that stand in the editor, in a menu and above several memos: the usual ones and a plus for all others.
export function Swatches({value,onPick,disabled,item}:{value:Color|null;onPick:(color:Color)=>void;disabled?:boolean;item?:boolean}){
 const {recent,used}=useContext(Recent),[row,setRow]=useState(()=>nearby(value,recent)),[open,setOpen]=useState(false),plus=useRef<HTMLButtonElement>(null);
 const now=value===null?null:sameColor(value);
 // The circles keep their places. Only a color that is not among them takes the first one.
 // The new selection and its recent swatch must appear in the same paint.
 useLayoutEffect(()=>{if(now!==null)setRow(old=>old.includes(now)?old:[now,...old].slice(0,5));},[now]);
 const pick=(color:Color)=>{used(color);onPick(color);};
 return <div className="swatches" role="group" aria-label="Color">
  {row.map(color=>{const on=now===color,look=paper(color,'swatch');return <button key={color} type="button" {...look} role={item?'menuitemradio':undefined} aria-label={colorName(color)} title={colorName(color)} aria-pressed={item?undefined:on} aria-checked={item?on:undefined} disabled={disabled} onClick={()=>pick(color)}>{on&&<Icon name="check" size={16}/>}</button>;})}
  <button ref={plus} type="button" className="swatch all-colors" role={item?'menuitem':undefined} aria-label="All colors" title="All colors" aria-haspopup="dialog" aria-expanded={open} disabled={disabled} onClick={()=>setOpen(!open)}><i><Icon name="plus" size={16}/></i></button>
  {open&&<Palette value={now} anchor={plus} onPick={pick} onClose={()=>{setOpen(false);plus.current?.focus({preventScroll:true});}}/>}
 </div>;
}

function Palette({value,anchor,onPick,onClose}:{value:Color|null;anchor:React.RefObject<HTMLButtonElement|null>;onPick:(color:Color)=>void;onClose:()=>void}){
 const ref=useRef<HTMLDivElement>(null),[own,setOwn]=useState(false),[place,setPlace]=useState<CSSProperties>({}),shut=useRef(onClose);shut.current=onClose;
 // The browser puts a popover above everything, also above a dialog, and keeps it out of a clipped box.
 useLayoutEffect(()=>{const box=ref.current!;box.showPopover?.();return ()=>{if(box.matches(':popover-open'))box.hidePopover();};},[]);
 useLayoutEffect(()=>{
  const put=()=>{
   if(innerWidth<=640){setPlace({});return;}
   const at=anchor.current!.getBoundingClientRect(),box=ref.current!,gap=12,{offsetWidth:w,offsetHeight:h}=box;
   const above=at.top-gap-h,top=above>=gap?above:Math.min(at.bottom+gap,innerHeight-h-gap);
   setPlace({left:Math.max(gap,Math.min(at.right-w,innerWidth-w-gap)),top:Math.max(gap,top)});
  };
  put();window.addEventListener('resize',put);return ()=>window.removeEventListener('resize',put);
 },[own,anchor]);
 // Give the popover its focus before paint, so a key sent as it opens goes to its colors.
 useLayoutEffect(()=>{
  const find=(what:string)=>ref.current!.querySelector<HTMLElement>(what);
  (find('[data-first]:is(input)')??find('[aria-pressed=true]')??find('[data-first]'))?.focus({preventScroll:true});
 },[own]);
 useEffect(()=>{
  const outside=(event:globalThis.PointerEvent)=>{const at=event.target as Node;if(!ref.current?.contains(at)&&!anchor.current?.contains(at))shut.current();};
  document.addEventListener('pointerdown',outside,true);return ()=>document.removeEventListener('pointerdown',outside,true);
 },[anchor]);
 const keys=(event:KeyboardEvent)=>{
  event.stopPropagation();
  if(event.key==='Escape'){event.preventDefault();if(own)setOwn(false);else shut.current();return;}
  const step={ArrowRight:1,ArrowLeft:-1,ArrowDown:5,ArrowUp:-5}[event.key],all=[...ref.current!.querySelectorAll<HTMLElement>('.palette-grid button')],at=all.indexOf(document.activeElement as HTMLElement);
  if(step&&at>=0){event.preventDefault();all[at+step]?.focus();}
 };
 const choose=(color:Color)=>{onPick(color);shut.current();};
 return <div ref={ref} popover="manual" className="palette" role="dialog" aria-label={own?'Your own color':'All colors'} style={place} onKeyDown={keys} onClick={event=>event.stopPropagation()}>
  {own?<OwnColor start={value?.startsWith('#')?value:null} onBack={()=>setOwn(false)} onUse={choose}/>:<>
   <header><h3>Color</h3><button type="button" className="palette-plain" aria-pressed={value==='neutral'} data-first onClick={()=>choose('neutral')}><i/>Plain</button></header>
   <div className="palette-grid">{colors.filter(name=>name!=='neutral').map(name=><button key={name} type="button" aria-pressed={value===name} onClick={()=>choose(name)}><i style={{'--dot':sources[name]} as CSSProperties}>{value===name&&<Icon name="check" size={18}/>}</i>{colorName(name)}</button>)}</div>
   <button type="button" className="palette-own" onClick={()=>setOwn(true)}><i/>Your own color<Icon name="chevronRight" size={18}/></button></>}
 </div>;
}

function OwnColor({start,onBack,onUse}:{start:string|null;onBack:()=>void;onUse:(color:string)=>void}){
 const [at,setAt]=useState<Hsv>(()=>toHsv(start??'#3e8fb0')),[way,setWay]=useState<Way>('HEX'),[typed,setTyped]=useState<string|null>(null);
 const hex=fromHsv(at),style={...shadeStyle(shade(hex)),'--hue':Math.round(at.h)} as CSSProperties;
 const move=(next:Partial<Hsv>)=>{setTyped(null);setAt(old=>({...old,...next}));};
 const drag=(event:PointerEvent<HTMLDivElement>)=>{
  if(event.type==='pointerdown')event.currentTarget.setPointerCapture(event.pointerId);else if(!event.currentTarget.hasPointerCapture(event.pointerId))return;
  const box=event.currentTarget.getBoundingClientRect(),inside=(n:number)=>Math.min(1,Math.max(0,n));
  move({s:inside((event.clientX-box.left)/box.width),v:1-inside((event.clientY-box.top)/box.height)});
 };
 const type=(text:string)=>{setTyped(text);const color=readColor(text,way);if(color)setAt(old=>{const next=toHsv(color);return next.s&&next.v?next:{...next,h:old.h};});};
 const wrong=typed!==null&&readColor(typed,way)===null;
 return <div className="own-color" style={style}>
  <h3>Your own color</h3>
  <div className="own-samples" aria-hidden="true">{['In light','In dark'].map((text,i)=><div key={text} className={i?'dark':''}><small>{text}</small><b>Groceries</b><span>Home</span></div>)}</div>
  <div className="own-field" onPointerDown={drag} onPointerMove={drag}><i style={{left:at.s*100+'%',top:(1-at.v)*100+'%',background:hex}}/></div>
  <label className="own-range"><span>Strength</span><input type="range" min={0} max={100} value={Math.round(at.s*100)} onChange={event=>move({s:+event.target.value/100})}/></label>
  <label className="own-range"><span>Brightness</span><input type="range" min={0} max={100} value={Math.round(at.v*100)} onChange={event=>move({v:+event.target.value/100})}/></label>
  <input className="own-hue" type="range" min={0} max={359} value={Math.round(at.h)%360} aria-label="Hue" data-first onChange={event=>move({h:+event.target.value})}/>
  <div className="own-words"><div role="group" aria-label="How to write it">{ways.map(name=><button key={name} type="button" aria-pressed={way===name} onClick={()=>{setWay(name);setTyped(null);}}>{name}</button>)}</div>
   <label><i style={{background:hex}}/><input type="text" aria-label={'Color as '+way} aria-invalid={wrong} spellCheck={false} autoComplete="off" maxLength={32} value={typed??written(hex,way)} onChange={event=>type(event.target.value)} onKeyDown={event=>{if(event.key==='Enter'){event.preventDefault();if(!wrong)onUse(hex);}}}/></label></div>
  <p className="own-help" role="status">{wrong?{HEX:'Write it like #3E8FB0',RGB:'Write it like 62, 143, 176',HSL:'Write it like 197, 48%, 47%'}[way]:''}</p>
  <div className="row end"><button type="button" className="button quiet" onClick={onBack}>Cancel</button><button type="button" className="button primary" disabled={wrong} onClick={()=>onUse(hex)}>Use this color</button></div>
 </div>;
}
