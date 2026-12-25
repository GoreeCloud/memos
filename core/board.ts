import {MAX_BULK_MEMOS,validateSelection,type MemoSelection} from './bulk.ts';
import {isSorted,type Memo,type Status} from './model.ts';

export function boardGroups(rows:readonly Memo[],status:Status,collapsed:boolean){
 if(status!=='active')return {pinned:[] as Memo[],regular:rows,visible:rows};
 // Rows come with the pinned ones first. Then two cuts are enough.
 let cut=0;while(cut<rows.length&&rows[cut].pinned)cut++;
 if(isSorted(rows)){const pinned=rows.slice(0,cut),regular=rows.slice(cut);return {pinned,regular,visible:collapsed?regular:rows};}
 const pinned:Memo[]=[],regular:Memo[]=[];
 for(const memo of rows){
  if(memo.pinned)pinned.push(memo);
  else regular.push(memo);
 }
 return {pinned,regular,visible:collapsed?regular:[...pinned,...regular]};
}
export function selectVisible(rows:readonly Memo[]):MemoSelection[]{
 return rows.slice(0,MAX_BULK_MEMOS).map(({id,revision})=>({id,revision}));
}
export function toggleMemoSelection(selection:readonly MemoSelection[],memo:Memo):MemoSelection[]{
 if(selection.some(x=>x.id===memo.id))return selection.filter(x=>x.id!==memo.id);
 if(selection.length>=MAX_BULK_MEMOS)return [...selection];
 return [...selection,{id:memo.id,revision:memo.revision}];
}
export function resolveVisibleSelection(selection:readonly MemoSelection[],rows:readonly Memo[]):MemoSelection[]{
 const targets=selection.map(x=>({...x}));validateSelection(targets);
 const revisions=new Map(rows.map(m=>[m.id,m.revision]));
 if(targets.some(x=>revisions.get(x.id)!==x.revision))throw Error('Selection changed. Select visible notes again.');
 return targets;
}
