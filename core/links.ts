import {isMemoId,compareUTC,type Memo} from './model.ts';

const linkPattern=/\[\[memo:([A-Za-z0-9][A-Za-z0-9-]{0,79})\]\]/g;
export function memoReference(id:string):string{
 if(!isMemoId(id))throw Error('Invalid memo reference');
 return '[[memo:'+id+']]';
}
export function referenceIds(body:string):string[]{
 return [...new Set(Array.from(body.matchAll(linkPattern),m=>m[1]))];
}
export type MemoLinkIndex={
 visible:Map<string,Memo>;
 outgoing:Map<string,string[]>;
 incoming:Map<string,string[]>;
 byLabel:Map<string,string[]>;
};
export function buildLinkIndex(memos:Memo[]):MemoLinkIndex{
 const visible=new Map(memos.filter(m=>m.status!=='trashed').map(m=>[m.id,m]));
 const outgoing=new Map<string,string[]>(),incoming=new Map<string,string[]>(),byLabel=new Map<string,string[]>();
 for(const memo of visible.values()){
  const ids=referenceIds([memo.body,...memo.items.map(item=>item.text)].join('\n')).filter(id=>id!==memo.id);
  outgoing.set(memo.id,ids);
  for(const id of ids)if(visible.has(id)){
   const sources=incoming.get(id)||[];sources.push(memo.id);incoming.set(id,sources);
  }
  if(memo.status==='active')for(const label of new Set(memo.labels)){
   const notes=byLabel.get(label)||[];notes.push(memo.id);byLabel.set(label,notes);
  }
 }
 return {visible,outgoing,incoming,byLabel};
}
export function connections(index:MemoLinkIndex,id:string){
 if(!index.visible.has(id))return {outgoing:[] as Memo[],incoming:[] as Memo[],unavailable:0};
 const ids=index.outgoing.get(id)||[];
 const outgoing=ids.flatMap(ref=>{const m=index.visible.get(ref);return m?[m]:[];});
 const incoming=(index.incoming.get(id)||[]).flatMap(ref=>{const m=index.visible.get(ref);return m?[m]:[];});
 return {outgoing,incoming,unavailable:ids.length-outgoing.length};
}
export function relatedMemos(index:MemoLinkIndex,id:string,limit=5):{memo:Memo;sharedLabels:string[]}[]{
 const source=index.visible.get(id);
 if(!source||source.status!=='active')return [];
 const excluded=new Set([id,...(index.outgoing.get(id)||[]),...(index.incoming.get(id)||[])]);
 const candidates=new Map<string,string[]>();
 for(const label of new Set(source.labels))for(const candidate of index.byLabel.get(label)||[]){
  if(excluded.has(candidate))continue;
  const shared=candidates.get(candidate)||[];shared.push(label);candidates.set(candidate,shared);
 }
 return Array.from(candidates,([id,sharedLabels])=>({memo:index.visible.get(id)!,sharedLabels}))
 .sort((a,b)=>b.sharedLabels.length-a.sharedLabels.length||compareUTC(b.memo.updatedAt,a.memo.updatedAt)||a.memo.id.localeCompare(b.memo.id))
 .slice(0,Math.max(0,Math.min(20,Math.floor(limit))));
}
