// All memos in the order of the board. A change moves only what it touched, so a board of
// 50,000 memos does not have to be read and sorted again for one tick.
import {compareMemos,markSorted,type Memo,type Status} from './model.ts';

export type MemoChanges={memos:Memo[];removed:string[]};
export const sortMemos=(memos:readonly Memo[])=>markSorted([...memos].sort(compareMemos));

export function applyChanges(sorted:readonly Memo[],{memos,removed}:MemoChanges,before?:ReadonlyMap<string,Memo>):Memo[]{
 // The last version of a memo counts when it was changed more than once.
 const latest=new Map(memos.map(memo=>[memo.id,memo])),gone=new Set(removed);
 const kept=without(sorted,[...new Set([...latest.keys(),...gone])],before),added=[...latest.values()].filter(memo=>!gone.has(memo.id));
 if(added.length>200)return sortMemos(kept.concat(added));
 for(const memo of added){
  let from=0,to=kept.length;
  while(from<to){const middle=from+to>>>1;if(compareMemos(kept[middle],memo)<0)from=middle+1;else to=middle;}
  kept.splice(from,0,memo);
 }
 return markSorted(kept);
}
// Where a memo stands is known from its order, so nothing has to be searched for one change.
function without(sorted:readonly Memo[],ids:readonly string[],before?:ReadonlyMap<string,Memo>):Memo[]{
 if(before&&ids.length<=20){
  const places:number[]=[];
  for(const id of ids){
   const old=before.get(id);if(!old)continue;
   let from=0,to=sorted.length;while(from<to){const middle=from+to>>>1;if(compareMemos(sorted[middle],old)<0)from=middle+1;else to=middle;}
   if(sorted[from]!==old){places.length=0;places.push(-1);break;}
   places.push(from);
  }
  if(places[0]!==-1){const kept=sorted.slice();for(const place of places.sort((a,b)=>b-a))kept.splice(place,1);return kept;}
 }
 const gone=new Set(ids);return sorted.filter(memo=>!gone.has(memo.id));
}
// After a full read, memos that did not change stay the same objects, so nothing is drawn again for them.
export function reconcile(before:readonly Memo[],read:readonly Memo[]):Memo[]{
 const known=new Map(before.map(memo=>[memo.id,memo]));
 return sortMemos(read.map(memo=>{const old=known.get(memo.id);return old&&old.revision===memo.revision&&old.updatedAt===memo.updatedAt&&old.title===memo.title&&old.body===memo.body?old:memo;}));
}

// The ids of the memos at the top of the board. They are kept to show the first screen before the rest is read.
export const FIRST_MEMOS=120;
export function firstIds(sorted:readonly Memo[],most=FIRST_MEMOS):string[]{
 const ids:string[]=[];let labels=false;
 // One memo with a label is always among them. Otherwise the row of labels on a phone would come late and push the board down.
 for(const memo of sorted){
  if(memo.status!=='active')continue;
  const has=memo.labels.length>0;
  if(ids.length<most||has&&!labels)ids.push(memo.id);
  if(has)labels=true;if(labels&&ids.length>=most)break;
 }
 return ids;
}
// Anything that is not a short list of ids counts as nothing, and the board opens the usual way.
export function readFirstIds(source:string|null):string[]{
 try{const ids:unknown=JSON.parse(source??'');return Array.isArray(ids)&&ids.length<=FIRST_MEMOS+1&&ids.every(id=>typeof id==='string'&&id.length>0&&id.length<=200)?[...new Set(ids as string[])]:[];}catch{return [];}
}

// How many memos there are per place and per label, kept up to date memo by memo.
export class Tally{
 readonly states:Record<Status,number>={active:0,archived:0,trashed:0};
 readonly #active=new Map<string,number>();readonly #all=new Map<string,number>();
 constructor(memos:readonly Memo[]=[]){for(const memo of memos)this.count(memo,1);}
 count(memo:Memo,by:1|-1):void{
  this.states[memo.status]+=by;
  for(const label of memo.labels)for(const counts of memo.status==='active'?[this.#active,this.#all]:[this.#all]){const next=(counts.get(label)??0)+by;if(next>0)counts.set(label,next);else counts.delete(label);}
 }
 has(label:string):boolean{return this.#all.has(label);}
 labels():[string,number][]{return [...this.#active].sort((a,b)=>a[0].localeCompare(b[0]));}
}
