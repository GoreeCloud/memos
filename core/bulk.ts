import {colors,revise,type Color,type Memo} from './model.ts';

export const MAX_BULK_MEMOS=200;
export type BulkAction={kind:'add-label'|'remove-label';label:string}|{kind:'color';color:Color}|{kind:'pin';pinned:boolean}|{kind:'archive'|'restore'|'trash'};
export type MemoSelection={id:string;revision:number};
export function validateSelection(selection:MemoSelection[]):void{
 if(!selection.length||selection.length>MAX_BULK_MEMOS)throw Error('Select 1 to '+MAX_BULK_MEMOS+' memos');
 if(selection.some(x=>!x.id||!Number.isSafeInteger(x.revision)||x.revision<1)||new Set(selection.map(x=>x.id)).size!==selection.length)throw Error('Invalid or duplicate selection');
}
export function applyBulk(current:Memo,expected:number,action:BulkAction,now:string):Memo{
 if(current.revision!==expected)throw Error('Selected memo changed; refresh selection before applying');
 if(current.status==='trashed'&&action.kind!=='restore')throw Error('Restore trashed memos before editing');
 switch(action.kind){
 case 'add-label':
 case 'remove-label': {
  const label=action.label.trim();
  if(!label||label.length>80)throw Error('Label must contain 1 to 80 characters');
  const labels=action.kind==='add-label'?[...new Set([...current.labels,label])]:current.labels.filter(x=>x!==label);
  if(labels.length>32)throw Error('Memo label limit reached');
  if(JSON.stringify(labels)===JSON.stringify(current.labels))return current;
  return revise(current,expected,{labels},now);
 }
 case 'color':
  if(!(colors as readonly string[]).includes(action.color))throw Error('Invalid memo color');
  return current.color===action.color?current:revise(current,expected,{color:action.color},now);
 case 'pin':
  if(current.status!=='active')throw Error('Only active memos can be pinned');
  if(typeof action.pinned!=='boolean')throw Error('Invalid pin state');
  return current.pinned===action.pinned?current:revise(current,expected,{pinned:action.pinned},now);
 case 'archive':
  return current.status==='archived'?current:revise(current,expected,{status:'archived'},now);
 case 'restore':
  return current.status==='active'?current:revise(current,expected,{status:'active'},now);
 case 'trash':
  return revise(current,expected,{status:'trashed'},now);
 default:throw Error('Unknown bulk action');
 }
}
