import {colors,isMemoId,isUTCTimestamp,type Draft,type Memo} from './model.ts';

export const MAX_DRAFTS=50;
export type DraftTarget=Pick<Memo,'id'|'revision'>;
export type CaptureCheckpoint={id:string;createdAt:string;draft:Draft;target:DraftTarget|null;automatic?:true;generation?:number};
export function makeCheckpoint(draft:Draft,target:DraftTarget|null,id:string,createdAt:string):CaptureCheckpoint{
 if(!isMemoId(id)||!isUTCTimestamp(createdAt))throw Error('Invalid checkpoint identity');
 if(typeof draft.title!=='string'||draft.title.length>240||typeof draft.body!=='string'||draft.body.length>100000||!colors.includes(draft.color))throw Error('Invalid draft content');
 if(!Array.isArray(draft.labels)||draft.labels.length>32||draft.labels.some(l=>typeof l!=='string'||l.length>80))throw Error('Invalid draft labels');
 if(!Array.isArray(draft.items)||draft.items.length>300||draft.items.some(i=>!i||typeof i.id!=='string'||!i.id||i.id.length>80||typeof i.text!=='string'||i.text.length>1000||typeof i.done!=='boolean')||new Set(draft.items.map(i=>i.id)).size!==draft.items.length)throw Error('Invalid draft checklist');
 if(target&&(!isMemoId(target.id)||!Number.isSafeInteger(target.revision)||target.revision<1))throw Error('Invalid original memo revision');
 return {id,createdAt,draft:{title:draft.title,body:draft.body,labels:[...draft.labels],items:draft.items.map(i=>({...i})),color:draft.color},target:target?{id:target.id,revision:target.revision}:null};
}
export function checkpointTarget(checkpoint:CaptureCheckpoint,memos:readonly Memo[]):{kind:'new'}|{kind:'edit';memo:Memo}|{kind:'conflict'}{
 if(!checkpoint.target)return {kind:'new'};
 const memo=memos.find(m=>m.id===checkpoint.target!.id);
 if(!memo||memo.status==='trashed'||memo.revision!==checkpoint.target.revision)return {kind:'conflict'};
 return {kind:'edit',memo};
}

export const AUTOSAVE_DELAY_MS=700;
export function nextAutomaticCheckpoint(draft:Draft,target:DraftTarget|null,id:string,now:string,expected:number,current?:CaptureCheckpoint):CaptureCheckpoint{
 if(!Number.isSafeInteger(expected)||expected<0||expected>=Number.MAX_SAFE_INTEGER)throw Error('Invalid autosave generation');
 if(expected===0?!!current:!current||current.automatic!==true||current.generation!==expected)throw Error('Autosave checkpoint changed or was removed');
 if(current&&JSON.stringify(current.target)!==JSON.stringify(target))throw Error('Autosave target changed');
 return {...makeCheckpoint(draft,target,id,now),automatic:true,generation:expected+1};
}
