import {MAX_ITEMS} from './checklist.ts';
import type {Draft} from './model.ts';

// What is read from a photo on its way into a memo. The reading itself is in public/reader.
// The Android app has the same rules in PhotoText.kt, with the same tests.

/** A line in a photo and where it stands there. goesOn: the sentence continues in the next line. */
export type Found={text:string;goesOn:boolean;left:number;top:number;right:number;bottom:number};
export type Line={text:string;goesOn:boolean};
const LONGEST=100_000,ITEM=1_000;
const plain=(text:string)=>text.trim().toLocaleLowerCase();

/** The lines to offer. The name of the memo often stands on the paper too and need not be said twice. */
export const offered=(lines:readonly Found[],title:string):Line[]=>lines.filter((line,i)=>!(i<2&&plain(title)&&plain(line.text)===plain(title))).map(({text,goesOn})=>({text:text.slice(0,ITEM),goesOn}));
/** Lines of one paragraph become one again, also where a word was cut in two. */
export function asText(lines:readonly Line[]):string{
 let text='';
 lines.forEach((line,i)=>{
  const cut=line.goesOn&&/\p{L}-$/u.test(line.text)&&/^\p{Ll}/u.test(lines[i+1]?.text??'');
  text+=(cut?line.text.slice(0,-1):line.text)+(i===lines.length-1||cut?'':line.goesOn?' ':'\n');
 });
 return text;
}
export const asLines=(text:string):Line[]=>text.split('\n').filter(line=>line.trim()).map(line=>({text:line.trim().slice(0,ITEM),goesOn:false}));

/** Puts the lines behind what is there already. Null when they do not fit. */
export function addItems(draft:Draft,lines:readonly Line[],newId:()=>string):Draft|null{
 const items=[...draft.items.filter(item=>item.text.trim()),...lines.filter(line=>line.text.trim()).map(line=>({id:newId(),text:line.text.trim(),done:false}))];
 return items.length>MAX_ITEMS?null:{...draft,items};
}
export function addText(draft:Draft,text:string):Draft|null{
 const body=[draft.body.replace(/\s+$/,''),text.trim()].filter(Boolean).join('\n\n');
 return body.length>LONGEST?null:{...draft,body};
}
