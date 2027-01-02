import type {Draft} from './model.ts';

// Undo and redo for everything in an open memo: words, ticks, lists, labels and colors.
// The Android app has the same rules in Steps.kt, with the same tests.
const PAUSE=900,LONGEST=4_000,MOST=200,ROOM=4_000_000;
const sizeOf=(draft:Draft)=>draft.title.length+draft.body.length+draft.items.reduce((sum,item)=>sum+item.text.length+40,0);
const same=(a:Draft,b:Draft)=>a===b||JSON.stringify(a)===JSON.stringify(b);

/** The one field that somebody types in, and whether it grows. Empty for everything that is a step of its own. */
function typedIn(a:Draft,b:Draft):string{
 if(a.color!==b.color||a.items.length!==b.items.length||a.labels.join('\n')!==b.labels.join('\n'))return '';
 const fields:[string,string,string][]=[['title',a.title,b.title],['body',a.body,b.body]];
 for(let i=0;i<a.items.length;i++){const was=a.items[i]!,is=b.items[i]!;if(was.id!==is.id||was.done!==is.done)return '';fields.push([was.id,was.text,is.text]);}
 const changed=fields.filter(([,was,is])=>was!==is);if(changed.length!==1)return '';
 const [name,was,is]=changed[0]!,more=is.length-was.length;
 // A pasted text, a chosen word or a mark around words is more than a few letters at once. So is a new line.
 return more===0||Math.abs(more)>3||(is.match(/\n/g)?.length??0)!==(was.match(/\n/g)?.length??0)?'':name+(more>0?'+':'-');
}

export class Steps{
 private past:Draft[]=[];private next:Draft[]=[];private kind='';private at=0;private began=0;private now:Draft;
 constructor(start:Draft){this.now=start;}
 get canUndo(){return this.past.length>0;}
 get canRedo(){return this.next.length>0;}
 /** Remembers a change. Letters typed without a pause are one step. */
 note(draft:Draft,time:number):void{
  if(same(draft,this.now))return;
  const kind=typedIn(this.now,draft),goesOn=kind!==''&&kind===this.kind&&time-this.at<PAUSE&&time-this.began<LONGEST;
  if(!goesOn){
   this.past.push(this.now);this.began=time;
   let room=ROOM;for(let i=this.past.length-1;i>=0;i--)if((room-=sizeOf(this.past[i]!))<0||this.past.length-i>MOST){this.past.splice(0,i+1);break;}
  }
  this.now=draft;this.next=[];this.kind=kind;this.at=time;
 }
 undo():Draft|null{const before=this.past.pop();if(!before)return null;this.next.push(this.now);this.kind='';return this.now=before;}
 redo():Draft|null{const after=this.next.pop();if(!after)return null;this.past.push(this.now);this.kind='';return this.now=after;}
}

/** Where the cursor belongs after a step: behind what changed. */
export function changeEnd(before:string,after:string):number{
 const most=Math.min(before.length,after.length);let start=0,end=0;
 while(start<most&&before[start]===after[start])start++;
 while(end<most-start&&before[before.length-1-end]===after[after.length-1-end])end++;
 return after.length-end;
}
