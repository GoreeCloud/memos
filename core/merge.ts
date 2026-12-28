import {compareUTC,validate,type Item,type Memo} from './model.ts';

// Two devices changed the same thing. Everything here is decided from three versions: the one both
// started from, the one on this device, and the one of the server. No clock decides about words.

/** A memo as it travels. The revision counts on one device only, so it stays at home. */
export type Words=Omit<Memo,'id'|'revision'>;
export type Merged={memo:Words;clash:boolean};

const MOST_STEPS=4_000_000;
/** The same content, whatever order its fields are in. */
export function same(a:unknown,b:unknown):boolean{
 if(a===b)return true;
 if(!a||!b||typeof a!=='object'||typeof b!=='object'||Array.isArray(a)!==Array.isArray(b))return false;
 if(Array.isArray(a))return a.length===(b as unknown[]).length&&a.every((value,i)=>same(value,(b as unknown[])[i]));
 const keys=Object.keys(a);
 return keys.length===Object.keys(b).length&&keys.every(key=>Object.hasOwn(b,key)&&same((a as Record<string,unknown>)[key],(b as Record<string,unknown>)[key]));
}

// Which line of `other` is which line of `base`. Null when the texts are too long to compare.
function matches(base:readonly string[],other:readonly string[]):Map<number,number>|null{
 const found=new Map<number,number>();let start=0,a=base.length,b=other.length;
 while(start<a&&start<b&&base[start]===other[start]){found.set(start,start);start++;}
 while(a>start&&b>start&&base[a-1]===other[b-1])found.set(--a,--b);
 const rows=a-start,columns=b-start;if(rows*columns>MOST_STEPS)return null;
 const width=columns+1,length=new Uint32Array((rows+1)*width);
 for(let i=rows-1;i>=0;i--)for(let j=columns-1;j>=0;j--)length[i*width+j]=base[start+i]===other[start+j]?length[(i+1)*width+j+1]+1:Math.max(length[(i+1)*width+j],length[i*width+j+1]);
 for(let i=0,j=0;i<rows&&j<columns;)if(base[start+i]===other[start+j])found.set(start+i++,start+j++);else if(length[(i+1)*width+j]>=length[i*width+j+1])i++;else j++;
 return found;
}

/** Joins changes to different lines. New lines in the same place stay both. Null when the same line was changed twice. */
export function mergeText(base:string,mine:string,theirs:string):string|null{
 if(mine===theirs||mine===base)return theirs;if(theirs===base)return mine;
 const [old,left,right]=[base,mine,theirs].map(text=>text.split('\n'));
 const here=matches(old,left),there=matches(old,right);if(!here||!there)return null;
 const out:string[]=[];let o=0,l=0,r=0;
 for(let i=0;i<=old.length;i++){
  const nextLeft=i===old.length?left.length:here.get(i),nextRight=i===old.length?right.length:there.get(i);
  if(nextLeft===undefined||nextRight===undefined)continue;
  const was=old.slice(o,i),a=left.slice(l,nextLeft),b=right.slice(r,nextRight);
  if(same(a,b)||same(a,was))out.push(...b);else if(same(b,was))out.push(...a);
  // An empty text is one empty line, so writing on a blank page is adding, not replacing.
  else if(was.every(line=>line===''))out.push(...b,...a);else return null;
  if(i<old.length)out.push(old[i]);o=i+1;l=nextLeft+1;r=nextRight+1;
 }
 return out.join('\n');
}

function mergeLabels(base:readonly string[],mine:readonly string[],theirs:readonly string[]):string[]{
 // Labels that this device took away go, and those that it added come.
 const gone=new Set(base.filter(label=>!mine.includes(label)));
 return [...new Set([...theirs.filter(label=>!gone.has(label)),...mine.filter(label=>!base.includes(label))])];
}

function mergeItems(base:readonly Item[],mine:readonly Item[],theirs:readonly Item[]):{items:Item[];clash:boolean}{
 const was=new Map(base.map(item=>[item.id,item])),here=new Map(mine.map(item=>[item.id,item])),there=new Map(theirs.map(item=>[item.id,item]));
 const result=new Map<string,Item>();let clash=false;
 for(const id of new Set([...there.keys(),...here.keys()])){
  const old=was.get(id),a=here.get(id),b=there.get(id);
  // Removed on one side: it goes, unless the other side wrote in it since.
  if(!a||!b){const kept=(a??b)!;if(!old||kept.text!==old.text)result.set(id,kept);continue;}
  const text=a.text===b.text||a.text===old?.text?b.text:b.text===old?.text?a.text:null;
  if(text===null)clash=true;
  result.set(id,{id,text:text??b.text,done:old&&a.done===old.done?b.done:old&&b.done===old.done?a.done:a.done||b.done});
 }
 // The order of the side that moved something. New items follow the one they were written below.
 const common=(list:readonly Item[])=>list.map(item=>item.id).filter(id=>was.has(id)&&here.has(id)&&there.has(id));
 const [first,second]=same(common(theirs),common(base))&&!same(common(mine),common(base))?[mine,theirs]:[theirs,mine];
 const order=first.map(item=>item.id).filter(id=>result.has(id)),placed=new Set(order);
 second.forEach((item,i)=>{
  if(!result.has(item.id)||placed.has(item.id))return;
  let before=i-1;while(before>=0&&!placed.has(second[before].id))before--;
  order.splice(before<0?0:order.indexOf(second[before].id)+1,0,item.id);placed.add(item.id);
 });
 return {items:order.map(id=>result.get(id)!),clash};
}

const wrote=(base:Words,next:Words)=>base.title!==next.title||base.body!==next.body||!same(base.items.map(({id,text})=>[id,text]),next.items.map(({id,text})=>[id,text]));
const text=(memo:Words)=>[memo.title,memo.body,memo.items.map(({text})=>text)];

/**
 * Without a common base, nobody knows who changed what: different words are a clash.
 * After a clash, `memo` has the words of the server. The caller keeps the version of this device beside it.
 */
export function mergeMemo(base:Words|null,mine:Words,theirs:Words):Merged{
 if(same(mine,theirs))return {memo:theirs,clash:false};
 const updatedAt=compareUTC(mine.updatedAt,theirs.updatedAt)>0?mine.updatedAt:theirs.updatedAt;
 if(!base){
  if(same(text(mine),text(theirs)))return {memo:{...theirs,labels:mergeLabels([],mine.labels,theirs.labels).slice(0,32),updatedAt},clash:false};
  return {memo:theirs,clash:true};
 }
 const pick=<T>(old:T,a:T,b:T)=>same(a,old)?b:same(b,old)?a:null;
 const title=pick(base.title,mine.title,theirs.title)??(mine.title===theirs.title?theirs.title:null);
 const body=mergeText(base.body,mine.body,theirs.body),items=mergeItems(base.items,mine.items,theirs.items);
 const labels=mergeLabels(base.labels,mine.labels,theirs.labels);
 const clash=title===null||body===null||items.clash||body.length>100_000||items.items.length>300||labels.length>32;
 // Whoever wrote in a memo wants to find it again, so writing brings it back from the trash or the archive of the other device.
 const status=wrote(base,mine)&&!wrote(base,theirs)&&mine.status!==theirs.status?mine.status:wrote(base,theirs)&&!wrote(base,mine)&&mine.status!==theirs.status?theirs.status:pick(base.status,mine.status,theirs.status)??(mine.status==='active'||theirs.status==='active'?'active':'archived');
 const memo:Words={
  title:clash?theirs.title:title!,body:clash?theirs.body:body!,items:clash?theirs.items:items.items,labels:clash?theirs.labels:labels,
  color:pick(base.color,mine.color,theirs.color)??theirs.color,pinned:status==='active'&&(pick(base.pinned,mine.pinned,theirs.pinned)??theirs.pinned),status,updatedAt,
 };
 return {memo,clash};
}

/** Settings and the colors of labels: each entry by itself. Where both changed the same one, the server stays. */
export function mergeEntries(base:Record<string,unknown>|null,mine:Record<string,unknown>,theirs:Record<string,unknown>):Record<string,unknown>{
 const out:Record<string,unknown>={...theirs};
 for(const key of new Set([...Object.keys(base??{}),...Object.keys(mine)])){
  const old=base?.[key];
  if(!same(mine[key]??null,old??null)&&same(theirs[key]??null,old??null)){if(mine[key]===undefined)delete out[key];else out[key]=mine[key];}
 }
 return out;
}

/** What the server sent is checked like an imported file. Null when it is not a memo. */
export function readWords(value:unknown):Words|null{
 if(!value||typeof value!=='object')return null;
 const row=value as Record<string,unknown>;
 if(!['active','archived','trashed'].includes(row.status as string)||typeof row.pinned!=='boolean'||typeof row.updatedAt!=='string'||!/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d{1,3})?Z$/.test(row.updatedAt)||!Number.isFinite(Date.parse(row.updatedAt)))return null;
 try{const {title,body,labels,items,color}=validate(row as unknown as Words);return {title,body,labels,items:items.map(({id,text,done})=>({id,text,done})),color,status:row.status as Words['status'],pinned:row.pinned&&row.status==='active',updatedAt:row.updatedAt};}catch{return null;}
}
