import type {Item} from './model.ts';
export const MAX_ITEMS=300;
// Turns lines of text into checklist items and back without losing ticks.
export function linesToItems(body:string,newId:()=>string):Item[]{
 const items=body.split(/\r?\n/).map(line=>line.trim()).filter(Boolean).map(line=>{
  const match=/^(?:[-*+•]\s+)?(?:\[([ xX])\]\s*)?(.*)$/.exec(line)!;
  return {id:newId(),text:match[2],done:(match[1]??' ')!==' '};
 }).filter(item=>item.text);
 if(items.length>MAX_ITEMS)throw Error('A memo can hold '+MAX_ITEMS+' checklist items');
 if(items.some(item=>item.text.length>1000))throw Error('A checklist item can hold 1,000 characters');
 return items;
}
export function itemsToLines(items:readonly Item[]):string{
 return items.filter(item=>item.text.trim()).map(item=>'- ['+(item.done?'x':' ')+'] '+item.text).join('\n');
}
// Open items stay in their own order; ticked ones follow when the reader prefers that.
export function orderItems(items:readonly Item[],tickedLast:boolean):Item[]{
 return tickedLast?[...items.filter(i=>!i.done),...items.filter(i=>i.done)]:[...items];
}
