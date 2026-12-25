import {useMemo,useSyncExternalStore} from 'react';
import {addDays,count,dayOf,fail,isDay,isExpired,never,readConsent,readDay,time,usedIn,type Consent,type Counts,type Day,type Problem,type Speed} from '../../core/analytics.ts';
import type {Memo} from '../../core/model.ts';

// The numbers live beside the memos, not among them, so no backup or export of memos can carry them.
const CONSENT='goreecloud-memos-analytics',DAY=CONSENT+'-';
const today=()=>dayOf(new Date());
const listeners=new Set<()=>void>();let version=0;
const changed=()=>{version++;listeners.forEach(listener=>listener());};
// Asked every time, so a "no" in another tab counts here at once.
const consent=():Consent=>{try{return readConsent(localStorage.getItem(CONSENT));}catch{return never;}};
function keptDays():string[]{
 try{return Object.keys(localStorage).filter(key=>key.startsWith(DAY)).map(key=>key.slice(DAY.length)).filter(isDay).sort();}catch{return [];}
}
function write(change:(day:Day)=>Day):void{
 if(!consent().on)return;
 const day=today();
 try{localStorage.setItem(DAY+day,JSON.stringify({...change(readDay(day,localStorage.getItem(DAY+day))),day:undefined}));changed();}catch{/* a full browser loses a number, never a memo */}
}
export const counted=(used:Counts)=>{if(Object.values(used).some(Boolean))write(day=>count(day,used));};
export const timed=(speed:Speed,ms:number)=>write(day=>time(day,speed,ms));
export const failed=(problem:Problem)=>write(day=>fail(day,problem));
export const sawChanges=(memos:readonly Memo[],before:{get(id:string):Memo|undefined})=>{if(consent().on)counted(usedIn(memos,before));};

export function setCounting(on:boolean):boolean{
 const {since}=consent(),kept=keptDays();
 try{
  if(!on&&!kept.length)localStorage.removeItem(CONSENT);
  else localStorage.setItem(CONSENT,JSON.stringify(on?{on:true,since:kept.length&&since?since:today()}:{on:false,since:since||kept[0],until:today()}));
  return true;
 }catch{return false;}finally{changed();}
}
export function deleteNumbers():void{
 const {on}=consent();
 try{for(const key of Object.keys(localStorage))if(key.startsWith(DAY))localStorage.removeItem(key);if(on)localStorage.setItem(CONSENT,JSON.stringify({on:true,since:today()}));else localStorage.removeItem(CONSENT);}finally{changed();}
}
// Numbers older than a year go away by themselves, also while counting is off.
export function dropOldNumbers():void{
 const now=today(),old=keptDays().filter(day=>isExpired(day,now));if(!old.length)return;
 try{
  for(const day of old)localStorage.removeItem(DAY+day);
  const state=consent();
  if(!state.on&&!keptDays().length)localStorage.removeItem(CONSENT);
  else if(state.since&&isExpired(state.since,now))localStorage.setItem(CONSENT,JSON.stringify({...state,since:addDays(now,-364),until:state.until||undefined}));
 }catch{/* tried again the next time */}
 changed();
}
export const isUnexpected=(error:unknown)=>!/changed|no longer exists|Enter a title|Previous revision/.test(error instanceof Error?error.message:String(error));
export function watchProblems():()=>void{
 const broke=(event:ErrorEvent)=>{if(!event.message?.startsWith('ResizeObserver'))failed('other');},refused=()=>failed('other');
 window.addEventListener('error',broke);window.addEventListener('unhandledrejection',refused);
 return ()=>{window.removeEventListener('error',broke);window.removeEventListener('unhandledrejection',refused);};
}

function subscribe(listener:()=>void):()=>void{
 const heard=(event:StorageEvent)=>{if(event.key===null||event.key.startsWith(CONSENT))changed();};
 listeners.add(listener);window.addEventListener('storage',heard);
 return ()=>{listeners.delete(listener);window.removeEventListener('storage',heard);};
}
export function useAnalytics():{consent:Consent;days:readonly Day[]}{
 const at=useSyncExternalStore(subscribe,()=>version);
 return useMemo(()=>{void at;return {consent:consent(),days:keptDays().map(day=>readDay(day,localStorage.getItem(DAY+day)))};},[at]);
}
