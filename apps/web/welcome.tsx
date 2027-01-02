import {useEffect,useRef,useState,type ReactNode} from 'react';
import type {Preferences} from '../../core/preferences.ts';
import {Dialog} from './dialog.tsx';
import {Icon} from './icons.tsx';

type Sample={paper:string;title?:string;text?:ReactNode;items?:[string,boolean?][];pinned?:boolean};
const samples:Sample[]=[
 {paper:'green',title:'Garden plan',text:'Tomatoes need the south corner. Rotate beans to bed two.'},{paper:'sky',title:'Cabin weekend',text:<><b>Leave Friday by 4 pm.</b> Keys are in the lockbox.</>},{paper:'neutral',title:'Soup that worked',text:'Roast two squash with garlic. Blend with stock and lime.'},
 {paper:'neutral',title:'Groceries',items:[['Eggs'],['Lemons'],['Coffee beans'],['Oat milk',true]],pinned:true},{paper:'neutral',text:'What would this look like if it were easy?'},{paper:'sand',title:'Packing',items:[['Boots',true],['Rain shell'],['Headlamp']]},
 {paper:'rose',text:'Every tool should leave the day a little lighter.'},{paper:'lavender',title:'Podcast idea',text:'One object, one person who fixes it, ten minutes.'},{paper:'sky',text:'Call the dentist before Tuesday'},
 {paper:'sand',title:'Bike service',text:'Replace the chain at 2,000 miles.'},{paper:'green',title:'Books',items:[['Piranesi'],['Braiding Sweetgrass',true]]},{paper:'neutral',title:'Wi-Fi for guests',text:'The network name is on the card by the door.'},
 {paper:'neutral',title:'Gift ideas',items:[['Seed box'],['Wool blanket',true]]},{paper:'neutral',title:'Learning piano',text:'Ten minutes of scales first, then the left hand on its own.'},{paper:'rose',title:'Paint',text:'Warm white, eggshell finish, two coats.'},
 {paper:'lavender',text:'Ask Sam about the old maps'},{paper:'sky',title:'Weekend walk',text:'The long loop past the mill. Bring a thermos.'},{paper:'green',text:'Water the ferns on Sunday'}];
// Two columns show the same first notes as three.
const forTwo=[0,1,3,4,6,7,9,10,12,13,15,16,2,5,8,11,14,17].map(i=>samples[i]);
const columnsFor=(size:Preferences['tileSize'],narrow:boolean)=>({compact:narrow?3:4,comfortable:narrow?2:3,wide:narrow?1:2})[size];

// The picture beside the setup: made-up memos on a board, in the look that is being chosen.
function SampleBoard({size,plain}:{size:Preferences['tileSize'];plain:boolean}){
 const [narrow,setNarrow]=useState(()=>matchMedia('(max-width:719px)').matches);
 useEffect(()=>{const media=matchMedia('(max-width:719px)'),changed=()=>setNarrow(media.matches);media.addEventListener('change',changed);return ()=>media.removeEventListener('change',changed);},[]);
 const count=columnsFor(size,narrow),notes=count===2?forTwo:samples,columns=Array.from({length:count},(_,column)=>notes.filter((_,i)=>i%count===column));
 return <div className={'setup-board'+(plain?' plain':'')} aria-hidden="true" inert><div className="setup-notes" data-columns={count}>{columns.map((column,i)=><div key={i}>{column.map((note,j)=><div key={j} className={'tile paper-'+note.paper+(note.title?'':' thought')}>
  {note.pinned&&<svg className="setup-pin" width="34" height="34" viewBox="0 0 34 34"><circle cx="17" cy="17" r="13" className="pin-head"/><circle cx="12.6" cy="12.6" r="3.4" className="pin-shine"/></svg>}
  {note.title&&<h3>{note.title}</h3>}{note.text&&<div className="tile-body">{note.text}</div>}
  {note.items&&<ul className="tile-items">{note.items.map(([text,done])=><li key={text}><div className={done?'item done':'item'}><label><input type="checkbox" checked={!!done} readOnly tabIndex={-1}/></label><span>{text}</span></div></li>)}</ul>}</div>)}</div>)}</div></div>;
}

const STEPS=3;
export function Welcome({preferences,change,onDone,openKeep}:{preferences:Preferences;change:(patch:Partial<Preferences>)=>void;onDone:()=>void;openKeep:()=>void}){
 const step=preferences.setupStep,heading=useRef<HTMLHeadingElement>(null),shown=useRef(step);
 // Every step is announced from its heading.
 useEffect(()=>{if(shown.current!==step){shown.current=step;heading.current?.focus();}},[step]);
 const pick=<K extends 'theme'|'tileSize'>(key:K,options:[Preferences[K],string][],label:string)=><fieldset className="setting choice"><legend>{label}</legend><div className="segments">{options.map(([value,name])=><label key={value}><input type="radio" name={'welcome-'+key} checked={preferences[key]===value} onChange={()=>change({[key]:value} as Partial<Preferences>)}/><span>{name}</span></label>)}</div></fieldset>;
 const title=(text:string)=><h1 ref={heading} tabIndex={-1} data-autofocus>{text}</h1>;
 return <Dialog label="Welcome to Memos" className="setup" onDismiss={onDone}><div className="setup-text">
  <p className="setup-brand"><img src="./favicon.svg" width="40" height="40" alt=""/>GoreeCloud Memos</p>
  <div className="setup-main">
   {step===0&&<>{title('Capture everything. Remember effortlessly.')}<p>Write a thought, a list or a link, and it takes its place on your board.</p></>}
   {step===1&&<>{title('Make it yours')}<p>The board changes as you choose. You can change it again in Settings.</p>{pick('theme',[['system','Match device'],['light','Light'],['dark','Dark']],'Theme')}{pick('tileSize',[['compact','Narrow'],['comfortable','Medium'],['wide','Wide']],'Memo width')}</>}
   {step===2&&<>{title('Your memos stay with you')}<ul className="setup-facts"><li><Icon name="screen"/><div>Kept in this browser, on this device<small>No account, and nothing is sent anywhere.</small></div></li><li><Icon name="download"/><div>Save a backup now and then<small>Clearing your browser data removes your memos. They do not sync yet.</small></div></li></ul><button type="button" className="setup-link" onClick={openKeep}><Icon name="upload"/><span>Bring notes from Google Keep</span></button></>}
  </div>
  <div className="setup-foot"><p><span aria-hidden="true">{Array.from({length:STEPS},(_,i)=><i key={i} data-on={i<=step}/>)}</span>{step+1} of {STEPS}</p>
   {step>0?<button type="button" className="button quiet" onClick={()=>change({setupStep:step-1})}>Back</button>:<button type="button" className="button quiet" onClick={onDone}>Skip</button>}
   <button type="button" className="button primary" onClick={()=>step<STEPS-1?change({setupStep:step+1}):onDone()}>{step<STEPS-1?'Next':'Start writing'}</button></div>
 </div><SampleBoard size={preferences.tileSize} plain={step===1}/></Dialog>;
}
