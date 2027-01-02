import {useEffect,useLayoutEffect,useRef,useState,type KeyboardEvent} from 'react';
import {colors,type Color,type KnownColor} from '../../core/model.ts';
import {Icon,type IconName} from './icons.tsx';

export const colorNames:Record<KnownColor,string>={neutral:'Plain',iris:'Iris',moss:'Moss',sand:'Sand',sky:'Sky',rose:'Rose',peach:'Peach',teal:'Teal',lilac:'Lilac',slate:'Slate'};

export function Swatches({value,onPick,disabled}:{value:Color|null;onPick:(color:Color)=>void;disabled?:boolean}){
 return <div className="swatches" role="group" aria-label="Color">{colors.map(color=>
  <button key={color} type="button" className={'swatch paper-'+color} aria-label={colorNames[color]} title={colorNames[color]} aria-pressed={value===color} disabled={disabled} onClick={()=>onPick(color)}>{value===color&&<Icon name="check" size={16}/>}</button>)}</div>;
}

export type MenuItem={label:string;icon:IconName;danger?:boolean;run:()=>void};
export type MenuState={x:number;y:number;label:string;color?:Color;onColor?:(color:Color)=>void;items:MenuItem[];returnTo:HTMLElement|null};

export function ContextMenu({menu,onClose}:{menu:MenuState;onClose:()=>void}){
 const ref=useRef<HTMLDivElement>(null),[place,setPlace]=useState({left:menu.x,top:menu.y});
 useLayoutEffect(()=>{
  const box=ref.current!.getBoundingClientRect(),margin=12;
  setPlace({left:Math.max(margin,Math.min(menu.x,innerWidth-box.width-margin)),top:Math.max(margin,Math.min(menu.y,innerHeight-box.height-margin))});
  ref.current!.querySelector<HTMLElement>('[role=menuitem]')?.focus({preventScroll:true});
 },[menu]);
 useEffect(()=>{
  const outside=(event:PointerEvent)=>{if(!ref.current?.contains(event.target as Node))onClose();};
  document.addEventListener('pointerdown',outside,true);window.addEventListener('resize',onClose);window.addEventListener('scroll',onClose,{passive:true});
  return ()=>{document.removeEventListener('pointerdown',outside,true);window.removeEventListener('resize',onClose);window.removeEventListener('scroll',onClose);};
 },[onClose]);
 const leave=()=>{onClose();menu.returnTo?.focus({preventScroll:true});};
 function keys(event:KeyboardEvent){
  if(event.key==='Escape'){event.preventDefault();event.stopPropagation();leave();return;}
  if(event.key==='Tab'){onClose();return;}
  const step={ArrowDown:1,ArrowRight:1,ArrowUp:-1,ArrowLeft:-1}[event.key];
  if(!step&&event.key!=='Home'&&event.key!=='End')return;
  event.preventDefault();
  const all=[...ref.current!.querySelectorAll<HTMLElement>('button')],at=all.indexOf(document.activeElement as HTMLElement);
  all[event.key==='Home'?0:event.key==='End'?all.length-1:(at+step!+all.length)%all.length]?.focus();
 }
 return <div ref={ref} className="menu lens" role="menu" aria-label={menu.label} style={place} onKeyDown={keys}>
  {menu.onColor&&<div className="swatches">{colors.map(color=><button key={color} type="button" role="menuitemradio" aria-checked={menu.color===color} aria-label={colorNames[color]} title={colorNames[color]} className={'swatch paper-'+color} onClick={()=>{menu.onColor!(color);leave();}}>{menu.color===color&&<Icon name="check" size={16}/>}</button>)}</div>}
  {menu.items.map(item=><button key={item.label} type="button" role="menuitem" className={item.danger?'danger':undefined} onClick={()=>{leave();item.run();}}><Icon name={item.icon} size={18}/>{item.label}</button>)}
 </div>;
}
