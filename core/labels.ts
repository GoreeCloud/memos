import type {CaptureCheckpoint} from './capture.ts';
import {revise,type Memo} from './model.ts';

export type LabelCount={name:string;count:number};
// A label as it can be typed everywhere: no leading # and no comma, which ends a label.
export const cleanLabel=(value:string)=>value.replace(/,/g,' ').replace(/^[\s#]+/,'').replace(/\s+/g,' ').trim().slice(0,80).trim();

export function labelCounts(memos:readonly Memo[]):LabelCount[]{
 const counts=new Map<string,number>();
 for(const memo of memos)for(const label of memo.labels)counts.set(label,(counts.get(label)??0)+1);
 return [...counts].map(([name,count])=>({name,count})).sort((a,b)=>a.name.localeCompare(b.name));
}
// What a typed name leads to. The same word in other letters is the label that already exists.
export type LabelPlan={kind:'none'}|{kind:'rename'|'merge';to:string;memos:number;aside:number};
export function planLabel(memos:readonly Memo[],from:string,typed:string):LabelPlan{
 const name=cleanLabel(typed);
 if(!name||name===from)return {kind:'none'};
 const others=labelCounts(memos).map(entry=>entry.name).filter(label=>label!==from),same=name.toLocaleLowerCase();
 const to=others.find(label=>label===name)??(from.toLocaleLowerCase()===same?undefined:others.find(label=>label.toLocaleLowerCase()===same));
 const touched=memos.filter(memo=>memo.labels.includes(from)||(to!==undefined&&memo.labels.includes(to)));
 return {kind:to===undefined?'rename':'merge',to:to??name,memos:touched.length,aside:touched.filter(memo=>memo.status!=='active').length};
}
export function relabel(labels:readonly string[],from:string,to:string|null):string[]{
 return [...new Set(labels.flatMap(label=>label!==from?[label]:to===null?[]:[to]))];
}

// One change to many memos, with what is needed to take it back.
export type LabelUndo={id:string;before:string[];after:string[]}[];
const same=(a:readonly string[],b:readonly string[])=>a.length===b.length&&a.every((label,i)=>label===b[i]);
export function changeLabels(memos:readonly Memo[],drafts:readonly CaptureCheckpoint[],next:(id:string,labels:readonly string[])=>readonly string[],now:string){
 const undo:LabelUndo=[],changed:Memo[]=[],moved=new Map<string,[number,number]>();
 for(const memo of memos){
  const labels=[...next(memo.id,memo.labels)];
  if(same(labels,memo.labels))continue;
  const revised=revise(memo,memo.revision,{labels},now);
  changed.push(revised);undo.push({id:memo.id,before:memo.labels,after:revised.labels});moved.set(memo.id,[memo.revision,revised.revision]);
 }
 // A kept draft follows along. Otherwise it would bring the old label back, or count as a conflict.
 const kept=drafts.flatMap(draft=>{
  const labels=[...next(draft.id,draft.draft.labels)],step=draft.target&&moved.get(draft.target.id),follows=!!step&&draft.target!.revision===step[0];
  if(same(labels,draft.draft.labels)&&!follows)return [];
  if(!same(labels,draft.draft.labels))undo.push({id:draft.id,before:draft.draft.labels,after:labels});
  return [{...draft,draft:{...draft.draft,labels},target:follows?{id:draft.target!.id,revision:step[1]}:draft.target}];
 });
 return {memos:changed,drafts:kept,undo};
}
// Taking back touches only what still has the labels that the change left behind.
export function undoLabels(undo:LabelUndo){
 const byId=new Map(undo.map(entry=>[entry.id,entry]));
 return (id:string,labels:readonly string[])=>{const entry=byId.get(id);return entry&&same(entry.after,labels)?entry.before:labels;};
}
