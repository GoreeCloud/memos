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
// Each part is worked out when it is first asked for. Most changes to a board ask for none of them.
const references=new WeakMap<Memo,string[]>();
function referencesOf(memo:Memo):string[]{
 let ids=references.get(memo);
 if(!ids)references.set(memo,ids=referenceIds([memo.body,...memo.items.map(item=>item.text)].join('\n')).filter(id=>id!==memo.id));
 return ids;
}
export function buildLinkIndex(memos:readonly Memo[]):MemoLinkIndex{
 let visible:Map<string,Memo>|undefined,links:Pick<MemoLinkIndex,'outgoing'|'incoming'|'byLabel'>|undefined;
 const all=()=>visible??=new Map(memos.filter(memo=>memo.status!=='trashed').map(memo=>[memo.id,memo]));
 const linked=()=>{
  if(links)return links;
  const outgoing=new Map<string,string[]>(),incoming=new Map<string,string[]>(),byLabel=new Map<string,string[]>(),known=all();
  for(const memo of known.values()){
   const ids=referencesOf(memo);outgoing.set(memo.id,ids);
   for(const id of ids)if(known.has(id)){const sources=incoming.get(id);if(sources)sources.push(memo.id);else incoming.set(id,[memo.id]);}
   if(memo.status==='active')for(const label of new Set(memo.labels)){const notes=byLabel.get(label);if(notes)notes.push(memo.id);else byLabel.set(label,[memo.id]);}
  }
  return links={outgoing,incoming,byLabel};
 };
 return {get visible(){return all();},get outgoing(){return linked().outgoing;},get incoming(){return linked().incoming;},get byLabel(){return linked().byLabel;}};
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
