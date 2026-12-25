// Analytics that never leave the device: how often a feature was used on a day, how long three
// things took, and how often something failed. Only numbers are kept. No text, name, label, search
// word, memo id or time of day ever gets in here.
import type {Memo} from './model.ts';
import {referenceIds} from './links.ts';

export const features=['memos','ticked','searches','checklists','pinned','links','files'] as const;
export const speeds=['opening','saving','searching'] as const;
export const problems=['saving','opening','files','other'] as const;
export type Feature=typeof features[number];
export type Speed=typeof speeds[number];
export type Problem=typeof problems[number];
export type Counts=Partial<Record<Feature,number>>;
// Times are kept as how many fell into each step, so a day stays small and a typical time can still be found.
export type Day={day:string;counts:Counts;times:Partial<Record<Speed,Record<string,number>>>;problems:Partial<Record<Problem,number>>};
export type Consent={on:boolean;since:string;until:string};
export type Period='week'|'month'|'year';
export type Bar={from:string;to:string;count:number};

export const KEPT_DAYS=365;
const STEP=Math.log(1.15),LAST_STEP=80,MOST=1e9;
export const never:Consent={on:false,since:'',until:''};

export const dayOf=(date:Date)=>[String(date.getFullYear()).padStart(4,'0'),String(date.getMonth()+1).padStart(2,'0'),String(date.getDate()).padStart(2,'0')].join('-');
// Noon, so a change of the clocks never moves a day.
export const dateOf=(day:string)=>{const [year,month,date]=day.split('-').map(Number);return new Date(year,month-1,date,12);};
export function addDays(day:string,by:number):string{const date=dateOf(day);date.setDate(date.getDate()+by);return dayOf(date);}
export const isDay=(value:unknown):value is string=>typeof value==='string'&&/^\d{4}-\d\d-\d\d$/.test(value)&&dayOf(dateOf(value))===value;
export const isExpired=(day:string,today:string)=>day<=addDays(today,-KEPT_DAYS);

const parse=(source:string|null):Record<string,unknown>=>{try{const value=JSON.parse(source??'');return value&&typeof value==='object'?value:{};}catch{return {};}};
// Anything but a clear, complete yes means no.
export function readConsent(source:string|null):Consent{
 const {on,since,until}=parse(source);
 if(!isDay(since))return never;
 return {on:on===true,since,until:isDay(until)?until:''};
}
const whole=(value:unknown)=>typeof value==='number'&&Number.isSafeInteger(value)&&value>0?Math.min(value,MOST):0;
function known<K extends string>(names:readonly K[],value:unknown):Partial<Record<K,number>>{
 const found:Partial<Record<K,number>>={};
 if(value&&typeof value==='object')for(const name of names){const count=whole((value as Record<string,unknown>)[name]);if(count)found[name]=count;}
 return found;
}
const steps=Array.from({length:LAST_STEP+1},(_,i)=>String(i));
// Fields that are not known are dropped, also when somebody or something else wrote them.
export function readDay(day:string,source:string|null):Day{
 const raw=parse(source),times:Day['times']={};
 for(const speed of speeds){const found=known(steps,(raw.times as Record<string,unknown>|undefined)?.[speed]);if(Object.keys(found).length)times[speed]=found as Record<string,number>;}
 return {day,counts:known(features,raw.counts),times,problems:known(problems,raw.problems)};
}
const plus=(a=0,b=0)=>Math.min(MOST,a+b);
export function count(day:Day,used:Counts):Day{
 const counts={...day.counts};for(const name of features)if(used[name])counts[name]=plus(counts[name],used[name]);
 return {...day,counts};
}
export function time(day:Day,speed:Speed,ms:number):Day{
 // A minute is a sleeping device, not a slow app.
 if(!Number.isFinite(ms)||ms<0||ms>60_000)return day;
 const step=Math.min(LAST_STEP,Math.max(0,Math.ceil(Math.log(Math.max(ms,1))/STEP))),old=day.times[speed]??{};
 return {...day,times:{...day.times,[speed]:{...old,[step]:plus(old[step],1)}}};
}
export const fail=(day:Day,problem:Problem):Day=>({...day,problems:{...day.problems,[problem]:plus(day.problems[problem],1)}});

// What a change did, seen from the memos before and after it.
export function usedIn(changed:readonly Memo[],before:{get(id:string):Memo|undefined}):Counts{
 const used={memos:0,ticked:0,checklists:0,pinned:0,links:0},now=new Map<string,Memo>();
 for(const memo of changed){
  const old=now.get(memo.id)??before.get(memo.id);now.set(memo.id,memo);
  if(!old&&memo.revision!==1)continue;
  if(!old)used.memos++;
  if(memo.items.length&&!old?.items.length)used.checklists++;
  if(memo.pinned&&!old?.pinned)used.pinned++;
  if(memo.items.length){const done=new Set(old?.items.filter(item=>item.done).map(item=>item.id));for(const item of memo.items)if(item.done&&!done.has(item.id))used.ticked++;}
  if(memo.body!==old?.body&&memo.body.includes('[[memo:')){const linked=new Set(old?referenceIds(old.body):[]);for(const id of referenceIds(memo.body))if(id!==memo.id&&!linked.has(id))used.links++;}
 }
 return used;
}

const lengths:Record<Period,number>={week:7,month:28,year:364};
export type Summary={from:string;bars:Bar[];counts:Record<Feature,number>;typical:Record<Speed,number|null>;problems:Record<Problem,number>;trouble:number};
export function summarize(days:readonly Day[],period:Period,today:string):Summary{
 const from=addDays(today,1-lengths[period]),size=period==='year'?7:1,within=days.filter(day=>day.day>=from&&day.day<=today),byDay=new Map(within.map(day=>[day.day,day]));
 const bars=Array.from({length:lengths[period]/size},(_,i)=>{
  const first=addDays(from,i*size);let total=0;for(let n=0;n<size;n++)total+=byDay.get(addDays(first,n))?.counts.memos??0;
  return {from:first,to:addDays(first,size-1),count:total};
 });
 const sum=<K extends string>(names:readonly K[],of:(day:Day)=>Partial<Record<K,number>>)=>Object.fromEntries(names.map(name=>[name,within.reduce((all,day)=>all+(of(day)[name]??0),0)])) as Record<K,number>;
 const failed=sum(problems,day=>day.problems);
 return {from,bars,counts:sum(features,day=>day.counts),problems:failed,trouble:Object.values(failed).reduce((a,b)=>a+b,0),
  typical:Object.fromEntries(speeds.map(speed=>[speed,middle(within.map(day=>day.times[speed]))])) as Record<Speed,number|null>};
}
function middle(all:readonly (Record<string,number>|undefined)[]):number|null{
 const totals=new Array<number>(LAST_STEP+1).fill(0);let total=0;
 for(const times of all)for(const step in times){totals[Number(step)]+=times[step];total+=times[step];}
 if(!total)return null;
 let seen=0;for(let step=0;step<=LAST_STEP;step++){seen+=totals[step];if(seen*2>=total)return Math.exp((step-.5)*STEP);}
 return null;
}
export const table:readonly [string,(day:Day)=>number|null][]=[
 ['Memos written',day=>day.counts.memos??0],['Items ticked off',day=>day.counts.ticked??0],['Searches',day=>day.counts.searches??0],['Checklists made',day=>day.counts.checklists??0],['Memos pinned',day=>day.counts.pinned??0],['Links added',day=>day.counts.links??0],['Exports and backups',day=>day.counts.files??0],
 ['Typical opening in ms',day=>middle([day.times.opening])],['Typical saving in ms',day=>middle([day.times.saving])],['Typical searching in ms',day=>middle([day.times.searching])],
 ['Problems while saving',day=>day.problems.saving??0],['Problems while opening',day=>day.problems.opening??0],['Problems with files',day=>day.problems.files??0],['Other problems',day=>day.problems.other??0],
];
// A plain table that every spreadsheet opens. It holds days and numbers, nothing else.
export function toTable(days:readonly Day[]):string{
 return [['Day',...table.map(([name])=>name)],...[...days].sort((a,b)=>a.day<b.day?-1:1).map(day=>[day.day,...table.map(([,read])=>{const value=read(day);return value===null?'':String(Math.round(value));})])].map(row=>row.join(',')).join('\r\n')+'\r\n';
}
