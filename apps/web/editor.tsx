import {flushSync} from 'react-dom';
import {useEffect,useLayoutEffect,useMemo,useRef,useState,type KeyboardEvent} from 'react';
import {blank,type Draft,type Item,type Memo} from '../../core/model.ts';
import {AUTOSAVE_DELAY_MS,type CaptureCheckpoint} from '../../core/capture.ts';
import {itemsToLines,linesToItems,MAX_ITEMS} from '../../core/checklist.ts';
import {connections,memoReference,relatedMemos,type MemoLinkIndex} from '../../core/links.ts';
import {findIn,linkName,LinkNames,MAX_FOUND,openLink,paintRuns,plainNames,suggestMemos} from '../../core/names.ts';
import * as storage from './store.ts';
import {Dialog} from './dialog.tsx';
import {Icon,type IconName} from './icons.tsx';
import {LinkPicker,optionId,PICKER} from './link-picker.tsx';
import {dropsFile,PhotoDialog,pictureIn} from './photo-dialog.tsx';
import {looksLikeList} from '../../core/guide.ts';
import {changeEnd,Steps} from '../../core/steps.ts';
import {paper,Swatches} from './colors.tsx';
import {press,Tip,type Guide} from './tip.tsx';
import {failed,isUnexpected} from './analytics.ts';
import {boxAt,Painted} from './painted.tsx';
import {RichText} from './rich-text.tsx';
import {nameOf} from './memo-tile.tsx';
import {fullDate,shortDate} from './dates.ts';

export type EditorStart={memo:Memo|null;draft:Draft;checkpoint?:CaptureCheckpoint;detached?:boolean;focus?:'body'|'items';find?:string};
type Props={
 guide:Guide;start:EditorStart;graph:MemoLinkIndex;allLabels:readonly string[];
 onClose:()=>void;onSaved:(began:number)=>Promise<void>;openMemo:(memo:Memo)=>void;
 onRestored:()=>Promise<void>;notify:(message:string)=>void;
};
const copy=(draft:Draft):Draft=>({title:draft.title,body:draft.body,labels:[...draft.labels],items:draft.items.map(item=>({...item})),color:draft.color});
const message=(error:unknown)=>error instanceof Error?error.message:String(error);
const newItem=():Item=>({id:crypto.randomUUID(),text:'',done:false});
// The fields of the memo itself, not the ones for finding or adding a label.
const MINE='.editor-title,.editor-body,.editor-item input';
const isEmpty=(draft:Draft)=>!draft.title.trim()&&!draft.body.trim()&&!draft.items.some(item=>item.text.trim());

export function Editor({guide,start,graph,allLabels,onClose,onSaved,openMemo,onRestored,notify}:Props){
 const [draft,setDraft]=useState<Draft>(()=>start.focus==='items'&&!start.draft.items.length?{...copy(start.draft),items:[newItem()]}:copy(start.draft));
 const [memo,setMemo]=useState(start.detached?null:start.memo),original=useRef(JSON.stringify(start.checkpoint?null:start.memo?copy(start.memo):blank()));
 const [status,setStatus]=useState(start.checkpoint?'Draft restored':''),[error,setError]=useState(''),[conflict,setConflict]=useState(false);
 const [preview,setPreview]=useState(false),[panel,setPanel]=useState<'none'|'links'|'history'>('none'),[saving,setSaving]=useState(false);
 const body=useRef<HTMLTextAreaElement>(null),title=useRef<HTMLInputElement>(null),lock=useRef(false),focusItem=useRef<string|null>(null),list=useRef<HTMLDivElement>(null);
 const resumed=start.checkpoint?.automatic&&!start.detached?start.checkpoint:undefined;
 const session=useRef<{id:string;generation:number;tail:Promise<void>;last?:CaptureCheckpoint}>({id:resumed?.id??crypto.randomUUID(),generation:resumed?.generation??0,tail:Promise.resolve(),last:resumed});
 const form=useRef<HTMLFormElement>(null),scroller=useRef<HTMLDivElement>(null),paint=useRef<HTMLDivElement>(null),picker=useRef<HTMLDivElement>(null),findField=useRef<HTMLInputElement>(null),findButton=useRef<HTMLButtonElement>(null);
 const target=memo?{id:memo.id,revision:memo.revision}:null;
 const changed=JSON.stringify(draft)!==original.current;
 const update=(patch:Partial<Draft>)=>{setError('');setDraft(previous=>({...previous,...patch}));};

 // The draft holds the codes that links are stored with. Everything on screen shows names.
 const known=useMemo(()=>{
  // Only needed once somebody types a name between brackets.
  let byName:Map<string,string[]>|undefined;
  return {graph,named(name:string){
   if(!byName){byName=new Map();for(const other of graph.visible.values())if(other.id!==start.memo?.id){const title=linkName(nameOf(other)),same=byName.get(title);if(same)same.push(other.id);else byName.set(title,[other.id]);}}
   return byName.get(name)??[];
  }};
 },[graph,start.memo?.id]);
 const latest=useRef(known);latest.current=known;
 const [steps]=useState(()=>new Steps(draft)),[can,setCan]=useState({undo:false,redo:false});
 useLayoutEffect(()=>{
  steps.note(draft,performance.now());
  setCan(old=>old.undo===steps.canUndo&&old.redo===steps.canRedo?old:{undo:steps.canUndo,redo:steps.canRedo});
 },[draft,steps]);
 const [names]=useState(()=>new LinkNames(id=>{const found=latest.current.graph.visible.get(id);return found?nameOf(found):null;},name=>latest.current.named(name)));
 const shown=useMemo(()=>names.toNames(draft.body),[names,draft.body]),links=useMemo(()=>names.links(shown),[names,shown]);
 const caret=useRef<[number,number]|null>(null);
 function write(node:HTMLTextAreaElement){
  const stored=names.toCodes(node.value);
  // Only pasted codes change on the way back. The cursor then belongs after the name.
  if(names.toNames(stored)!==node.value){const at=names.toNames(names.toCodes(node.value.slice(0,node.selectionStart))).length;caret.current=[at,at];}
  update({body:stored});
 }

 // The browser only knows about single fields. These steps also know ticks, lists, labels and colors.
 function travel(back:boolean){
  const next=back?steps.undo():steps.redo();if(!next)return;
  if(next.body!==draft.body&&document.activeElement===body.current){const to=names.toNames(next.body),at=changeEnd(shown,to);caret.current=[at,at];}
  setError('');setLinking(null);setDraft(next);
 }
 // Lines from a photo are one step. The note about them goes when something else is done.
 const [photo,setPhoto]=useState<{first?:File}|null>(null),[added,setAdded]=useState<{text:string;draft:Draft}|null>(null);
 const justAdded=added?.draft===draft?added:null;
 useEffect(()=>{if(!added)return;const timer=window.setTimeout(()=>setAdded(null),9_000);return ()=>window.clearTimeout(timer);},[added]);
 function addFromPhoto(next:Draft,count:number,list:boolean){
  setError('');setPreview(false);setLinking(null);setDraft(next);setPhoto(null);
  setAdded({text:list?count+(count===1?' item':' items')+' added from your photo':'Text added from your photo',draft:next});
  requestAnimationFrame(()=>{const area=scroller.current,last=list?area?.querySelector('.add-item'):body.current;last?.scrollIntoView({block:'end'});});
 }
 const moved=useRef(travel);moved.current=travel;
 // The browser's own undo, for example from its menu or by shaking a phone, takes the same way.
 useEffect(()=>{
  const node=form.current!,own=(event:InputEvent)=>{
   if(event.inputType!=='historyUndo'&&event.inputType!=='historyRedo'||!(event.target as Element).matches(MINE))return;
   event.preventDefault();moved.current(event.inputType==='historyUndo');
  };
  node.addEventListener('beforeinput',own);return ()=>node.removeEventListener('beforeinput',own);
 },[]);

 // Two opening brackets offer memos to link.
 const [linking,setLinking]=useState<{from:number;query:string}|null>(null),[choice,setChoice]=useState(0),dismissed=useRef(-1);
 const suggestions=useMemo(()=>linking?suggestMemos([...graph.visible.values()].filter(other=>other.id!==memo?.id),linking.query,nameOf):[],[linking,graph,memo?.id]);
 function look(){
  const node=body.current,open=node&&document.activeElement===node&&node.selectionStart===node.selectionEnd?openLink(node.value,node.selectionStart):null;
  if(!open)dismissed.current=-1;
  const next=open&&open.from!==dismissed.current?open:null;
  if(next?.from===linking?.from&&next?.query===linking?.query)return;
  setLinking(next);setChoice(0);
 }
 function choose(chosen:Memo){
  const link='[['+names.nameOf(chosen.id)+']]',from=linking!.from;
  replace(from,body.current!.selectionStart,link,from+link.length,from+link.length);setLinking(null);
 }
 function linkKeys(event:KeyboardEvent<HTMLTextAreaElement>){
  if(!linking||event.nativeEvent.isComposing||event.ctrlKey||event.metaKey||event.altKey)return;
  const stop=()=>{event.preventDefault();event.stopPropagation();};
  if(event.key==='Escape'){stop();dismissed.current=linking.from;setLinking(null);}
  else if(!suggestions.length)return;
  else if(event.key==='ArrowDown'||event.key==='ArrowUp'){stop();setChoice((choice+(event.key==='ArrowDown'?1:suggestions.length-1))%suggestions.length);}
  else if((event.key==='Enter'&&!event.shiftKey)||(event.key==='Tab'&&!event.shiftKey)){stop();choose(suggestions[choice]);}
 }
 function place(){
  const list=picker.current;if(!list||!linking||!paint.current)return;
  const line=boxAt(paint.current,linking.from),area=scroller.current!;
  if(getComputedStyle(list).position!=='fixed'){
   // On a phone the list sits above the tools, and the line being written stays in sight.
   const over=line.bottom+8-area.getBoundingClientRect().bottom;if(over>0)area.scrollTop+=over;return;
  }
  const below=line.bottom+8;
  list.style.left=Math.max(12,Math.min(line.left-14,innerWidth-list.offsetWidth-12))+'px';
  list.style.top=(below+list.offsetHeight<=innerHeight-12?below:Math.max(12,line.top-8-list.offsetHeight))+'px';
 }
 useEffect(()=>{if(!linking)return;window.addEventListener('resize',place);return ()=>window.removeEventListener('resize',place);});

 // Find looks through the text and the checklist, in the order they are read.
 const itemNames=useMemo(()=>draft.items.map(item=>names.toNames(item.text)),[names,draft.items]);
 const [find,setFind]=useState<{query:string;at:number}|null>(()=>start.find&&[shown,...itemNames].some(part=>findIn(part,start.find!,1).length)?{query:start.find,at:0}:null);
 const inBody=useMemo(()=>find?findIn(shown,find.query):[],[find?.query,shown]);
 const inItems=useMemo(()=>{let first=inBody.length;return itemNames.map(text=>{const found=find?findIn(text,find.query):[],entry={found,first};first+=found.length;return entry;});},[find?.query,itemNames,inBody]);
 const total=inBody.length+inItems.reduce((sum,entry)=>sum+entry.found.length,0),current=find&&total?Math.min(find.at,total-1):-1;
 const step=(by:number)=>{if(find&&total)setFind({...find,at:(current+by+total)%total});};
 function openFind(){
  const node=body.current,picked=node&&document.activeElement===node?node.value.slice(node.selectionStart,node.selectionEnd):'';
  // Drawn at once, so that the next key already lands in the field.
  flushSync(()=>{setPreview(false);setLinking(null);setFind(old=>({query:picked&&picked.length<=80&&!picked.includes('\n')?picked:old?.query??'',at:0}));});
  findField.current?.focus();findField.current?.select();
 }
 function closeFind(){
  const hit=inBody[current],item=hit?-1:inItems.findIndex(entry=>current>=entry.first&&current<entry.first+entry.found.length);
  flushSync(()=>setFind(null));
  // A phone would open its keyboard for this, so there the button gets the focus back.
  if(matchMedia('(pointer:coarse)').matches){findButton.current?.focus();return;}
  if(current>=0&&item>=0){list.current?.querySelectorAll<HTMLInputElement>('input[type=text]')[item]?.focus();return;}
  body.current?.focus({preventScroll:!!hit});if(hit)body.current?.setSelectionRange(hit.from,hit.to);
 }
 useEffect(()=>{
  const hit=form.current?.querySelector<HTMLElement>('.hit.now'),area=scroller.current;if(!hit||!area)return;
  const box=hit.getBoundingClientRect(),view=area.getBoundingClientRect();
  if(box.top<view.top+12||box.bottom>view.bottom-12)area.scrollTop+=box.top-view.top-view.height/2;
  const row=hit.closest<HTMLElement>('.item-text>.paint');if(row)row.scrollLeft+=Math.max(0,box.right-row.getBoundingClientRect().right+24);
 },[find?.query,current]);

 // An on-screen keyboard leaves little room. Some phones lay it over the page without telling the layout.
 const [tight,setTight]=useState(false);
 useEffect(()=>{
  const view=window.visualViewport;if(!view)return;
  const fit=()=>{
   if(view.scale>1.01)return;
   setTight(view.height<520);form.current?.style.setProperty('--keyboard',Math.max(0,Math.round(innerHeight-view.height-view.offsetTop))+'px');
  };
  fit();view.addEventListener('resize',fit);view.addEventListener('scroll',fit);
  return ()=>{view.removeEventListener('resize',fit);view.removeEventListener('scroll',fit);};
 },[]);

 // A pause in typing keeps a draft in this browser, so closing the tab does not lose it.
 useEffect(()=>{
  // Everything was taken back, so there is nothing unfinished any more.
  if(!changed&&session.current.last&&!lock.current){
   const current=session.current;setStatus('');
   current.tail=current.tail.then(async()=>{if(current.last&&!lock.current){await storage.removeDraft(current.last).catch(()=>{});current.last=undefined;current.generation=0;}});
   return;
  }
  if(!changed||isEmpty(draft)||lock.current)return;
  setStatus('Keeping a draft…');let cancelled=false;const current=session.current;
  const timer=window.setTimeout(()=>{
   current.tail=current.tail.then(async()=>{
    if(cancelled||lock.current)return;
    try{const record=await storage.saveAutomaticDraft(draft,target,current.id,current.generation);current.generation=record.generation!;current.last=record;if(!cancelled)setStatus('Draft kept in this browser');}
    catch(problem){if(!cancelled)setStatus('Draft not kept: '+message(problem));}
   });
  },AUTOSAVE_DELAY_MS);
  return ()=>{cancelled=true;window.clearTimeout(timer);};
 },[draft,changed]);

 useLayoutEffect(()=>{
  const node=body.current;if(!node)return;
  // The box is filled from here instead of through React's value, which also rewrites the
  // starting text on every key and so breaks the browser's undo into single letters.
  if(node.value!==shown)node.value=shown;
  if(caret.current!==null){node.setSelectionRange(...caret.current);caret.current=null;}
  node.style.height='auto';node.style.height=node.scrollHeight+2+'px';
 },[shown,preview]);
 useLayoutEffect(place);
 useEffect(()=>{(find?form.current?.querySelector<HTMLElement>('[data-next]'):start.focus==='items'?list.current?.querySelector<HTMLInputElement>('input[type=text]'):body.current)?.focus();},[]);
 useLayoutEffect(()=>{
  if(!focusItem.current)return;
  list.current?.querySelector<HTMLInputElement>(`[data-item="${focusItem.current}"]`)?.focus();focusItem.current=null;
 },[draft.items]);

 async function clearDraft(){await session.current.tail;if(session.current.last)await storage.removeDraft(session.current.last).catch(()=>{});}
 async function discard(){lock.current=true;await clearDraft();onClose();if(changed)notify('Changes discarded');}
 async function save(asNew=false,close=true):Promise<boolean>{
  if(lock.current)return false;
  if(!changed&&!asNew&&!start.checkpoint){lock.current=close;await clearDraft();if(close)onClose();return true;}
  if(isEmpty(draft)&&!memo){lock.current=true;await clearDraft();if(close)onClose();return true;}
  const began=performance.now();lock.current=true;setSaving(true);setError('');
  try{
   await session.current.tail;
   const kept={...draft,items:draft.items.filter(item=>item.text.trim())};
   const result=await storage.commitCapture(kept,asNew?null:target,asNew?undefined:session.current.last);
   if(asNew||start.detached){if(session.current.last&&!result.retiredDraftId)await storage.removeDraft(session.current.last).catch(()=>{});}
   if(start.checkpoint&&start.checkpoint.id!==result.retiredDraftId&&start.checkpoint!==session.current.last)await storage.removeDraft(start.checkpoint).catch(()=>{});
   await onSaved(began);
   if(close)onClose();
   return true;
  }catch(problem){
   const text=message(problem);if(isUnexpected(problem))failed('saving');
   setConflict(/changed elsewhere|no longer exists/.test(text));
   setError(/changed elsewhere/.test(text)?'This memo was changed in another tab or window. Your text is still here.':/no longer exists/.test(text)?'This memo was deleted in another tab or window. Your text is still here.':/Enter a title/.test(text)?'This memo is empty. Write something, or close it and move it to the trash.':text);
   lock.current=false;setSaving(false);return false;
  }
 }
 async function follow(next:Memo){if(await save(false,false))openMemo(next);}

 function wrap(mark:string){
  const node=body.current!,{selectionStart:from,selectionEnd:to,value}=node,inner=value.slice(from,to);
  replace(from,to,mark+inner+mark,from+mark.length,to+mark.length);
 }
 function prefix(mark:string){
  const node=body.current!,{selectionStart,selectionEnd,value}=node,from=value.lastIndexOf('\n',selectionStart-1)+1;
  const block=value.slice(from,selectionEnd),lines=block.split('\n'),remove=lines.every(line=>line.startsWith(mark));
  const next=lines.map(line=>remove?line.slice(mark.length):mark+line).join('\n');
  replace(from,selectionEnd,next,from+next.length,from+next.length);
 }
 // execCommand keeps the browser's own undo history working for toolbar edits.
 function replace(from:number,to:number,text:string,start:number,end:number){
  const node=body.current!;node.focus();node.setSelectionRange(from,to);
  // The cursor moves at once. A frame later, the next letter may already have been typed.
  if(document.execCommand('insertText',false,text))node.setSelectionRange(start,end);
  else{caret.current=[start,end];update({body:names.toCodes(node.value.slice(0,from)+text+node.value.slice(to))});}
 }
 function toggleChecklist(){
  setError('');
  try{
   if(draft.items.length)update({items:[],body:[draft.body,itemsToLines(draft.items)].filter(Boolean).join('\n')});
   else{
    const items=linesToItems(draft.body,()=>crypto.randomUUID());
    if(!items.length)items.push(newItem());
    focusItem.current=items.at(-1)!.id;update({items,body:''});setPreview(false);
   }
  }catch(problem){setError(message(problem));}
 }
 function itemKeys(event:KeyboardEvent<HTMLInputElement>,index:number){
  const items=draft.items;
  if(event.key==='Enter'&&!event.ctrlKey&&!event.metaKey){
   event.preventDefault();if(items.length>=MAX_ITEMS)return;
   const next=newItem();focusItem.current=next.id;update({items:[...items.slice(0,index+1),next,...items.slice(index+1)]});
  }else if(event.key==='Backspace'&&!items[index].text&&items.length>1){
   event.preventDefault();focusItem.current=items[Math.max(0,index-1)].id;update({items:items.filter((_,i)=>i!==index)});
  }else if(event.altKey&&(event.key==='ArrowUp'||event.key==='ArrowDown')){
   const to=index+(event.key==='ArrowUp'?-1:1);event.preventDefault();if(to<0||to>=items.length)return;
   const next=[...items];[next[index],next[to]]=[next[to],next[index]];focusItem.current=items[index].id;update({items:next});
  }else if(event.key==='ArrowUp'||event.key==='ArrowDown'){
   event.preventDefault();list.current?.querySelectorAll<HTMLInputElement>('input[type=text]')[index+(event.key==='ArrowUp'?-1:1)]?.focus();
  }
 }
 function keys(event:KeyboardEvent){
  if(!(event.ctrlKey||event.metaKey))return;
  const key=event.key.toLowerCase();
  if(key==='enter'||key==='s'){event.preventDefault();void save();}
  // Pressed again in its own field, the browser's own search still opens.
  else if(key==='f'&&!event.shiftKey&&!event.altKey&&event.target!==findField.current){event.preventDefault();openFind();}
  else if((key==='z'||key==='y'&&event.ctrlKey&&!event.shiftKey)&&!event.altKey){
   const at=event.target as Element;if(at.matches('input[type=text],input[type=search],textarea')&&!at.matches(MINE))return;
   event.preventDefault();travel(key==='z'&&!event.shiftKey);
  }
  else if(event.target===body.current&&(key==='b'||key==='i')){event.preventDefault();wrap(key==='b'?'**':'*');}
 }
 const tool=(label:string,icon:IconName,run:()=>void,pressed?:boolean,disabled?:boolean)=><button type="button" className="icon-button" title={label} aria-label={label} aria-pressed={pressed} disabled={disabled} onClick={run}><Icon name={icon}/></button>;
 const memoTitle=(id:string)=>{const found=graph.visible.get(id);return found?nameOf(found):null;};

 // Doing it is enough, with or without the tip.
 useEffect(()=>{if(draft.items.length)guide.done('checklist');},[draft.items.length>0,guide]);
 useEffect(()=>{if(links.length||panel==='links')guide.done('link');},[links.length>0,panel,guide]);
 const calm=!preview&&panel==='none'&&!find&&!linking&&!error&&!photo,listTip=calm&&guide.open('checklist')&&!draft.items.length&&looksLikeList(draft.body),linkTip=calm&&!listTip&&guide.open('link')&&graph.visible.size>3&&!!draft.body.trim();
 const inEditor=(label:string)=>()=>form.current?.querySelector(`[aria-label="${label}"]`),keep=()=>[body.current,form.current?.querySelector('.editor-foot .primary')??null];
 const painted=!!links.length||!!inBody.length||!!linking;

 return <Dialog label={memo?'Edit memo':'New memo'} {...paper(draft.color,'editor'+(tight?' tight':'')+(linking?' linking':''))} onDismiss={()=>void save()}>
  <form ref={form} className="editor-form" onSubmit={event=>{event.preventDefault();void save();}} onKeyDown={keys}
   onPaste={event=>{const first=pictureIn(event.clipboardData);if(first&&!event.clipboardData.types.includes('text/plain')){event.preventDefault();setPhoto({first});}}}
   onDragOver={event=>{if(dropsFile(event.dataTransfer))event.preventDefault();}} onDrop={event=>{if(!dropsFile(event.dataTransfer))return;event.preventDefault();const first=pictureIn(event.dataTransfer);if(first)setPhoto({first});else setError('Only a picture can be dropped here.');}}>
   <header className="editor-head">
    <input ref={title} className="editor-title" aria-label="Title" placeholder="Title" maxLength={240} value={draft.title} onChange={event=>update({title:event.target.value})} onKeyDown={event=>{if(event.key==='Enter'&&!event.ctrlKey&&!event.metaKey){event.preventDefault();body.current?.focus();}}}/>
    {tool('Undo','undo',()=>travel(true),undefined,!can.undo)}{tool('Redo','redo',()=>travel(false),undefined,!can.redo)}
    {!find&&<button ref={findButton} type="button" className="icon-button" title="Find in this memo" aria-label="Find in this memo" onClick={openFind}><Icon name="search"/></button>}
   </header>
   {find&&<div className="find" role="search" aria-label="In this memo" onKeyDown={event=>{if(event.key==='Escape'){event.preventDefault();event.stopPropagation();closeFind();}}}>
    <Icon name="search"/><input ref={findField} type="search" aria-label="Find in this memo" placeholder="Find" enterKeyHint="next" autoComplete="off" maxLength={200} value={find.query} onChange={event=>setFind({query:event.target.value,at:0})} onKeyDown={event=>{if(event.key==='Enter'&&!event.ctrlKey&&!event.metaKey){event.preventDefault();step(event.shiftKey?-1:1);}}}/>
    <span className="find-count" role="status">{find.query.trim()?total?`${current+1} of ${total}${total>=MAX_FOUND?'+':''}`:'No matches':''}</span>
    <button type="button" className="icon-button up" title="Previous" aria-label="Previous match" disabled={!total} onClick={()=>step(-1)}><Icon name="chevronDown"/></button>
    <button type="button" className="icon-button" data-next title="Next" aria-label="Next match" disabled={!total} onClick={()=>step(1)}><Icon name="chevronDown"/></button>
    <button type="button" className="icon-button" title="Close" aria-label="Close find" onClick={closeFind}><Icon name="close"/></button></div>}
   <div className="editor-scroll" ref={scroller} onScroll={linking?place:undefined}>
    {preview?<div className="editor-preview">{draft.body.trim()?<RichText source={draft.body} memoTitle={memoTitle} openMemo={id=>{const next=graph.visible.get(id);if(next)void follow(next);}}/>:<p className="soft">Nothing written yet.</p>}</div>:
     <div className="editor-text">{painted&&<div className="paint" ref={paint} aria-hidden="true"><Painted runs={paintRuns(shown,links,inBody,0,linking?.from)} current={current}/></div>}
     <textarea ref={body} className={'editor-body'+(painted?' painted':'')} aria-label="Memo" rows={draft.items.length?1:4} placeholder={draft.items.length?'Add a note':'Write a memo…'} maxLength={100_000} onChange={event=>{write(event.target);look();}} onSelect={look} onBlur={()=>setLinking(null)} onKeyDown={linkKeys}
      aria-autocomplete="list" aria-controls={linking&&suggestions.length?PICKER:undefined} aria-activedescendant={linking&&suggestions.length?optionId(choice):undefined}/></div>}
    {draft.items.length>0&&<div className="editor-items" ref={list}>{draft.items.map((item,index)=><div className="editor-item" key={item.id}>
     <input type="checkbox" aria-label={'Done: '+(itemNames[index]||'item '+(index+1))} checked={item.done} onChange={event=>update({items:draft.items.map(other=>other.id===item.id?{...other,done:event.target.checked}:other)})}/>
     <span className="item-text">{inItems[index].found.length>0&&<span className={'paint'+(item.done?' done':'')} aria-hidden="true"><Painted runs={paintRuns(itemNames[index],[],inItems[index].found,inItems[index].first)} current={current}/></span>}<input type="text" data-item={item.id} aria-label={'Checklist item '+(index+1)} placeholder="List item" className={(item.done?'done':'')+(inItems[index].found.length?' painted':'')||undefined} maxLength={1000} value={itemNames[index]} onChange={event=>update({items:draft.items.map(other=>other.id===item.id?{...other,text:names.toCodes(event.target.value)}:other)})} onKeyDown={event=>itemKeys(event,index)}/></span>
     <button type="button" className="icon-button small" aria-label={'Remove item '+(index+1)} onClick={()=>update({items:draft.items.filter(other=>other.id!==item.id)})}><Icon name="close" size={16}/></button></div>)}
     <button type="button" className="add-item" disabled={draft.items.length>=MAX_ITEMS} onClick={()=>{const next=newItem();focusItem.current=next.id;update({items:[...draft.items,next]});}}><Icon name="plus" size={18}/>Add item</button></div>}
    <LabelField labels={draft.labels} known={allLabels} onChange={labels=>update({labels})}/>
    {panel==='links'&&<Links memo={memo} draft={draft} graph={graph} insert={id=>update({body:draft.body+(draft.body&&!draft.body.endsWith('\n')?'\n':'')+memoReference(id)})} follow={follow}/>}
    {panel==='history'&&memo&&<History memo={memo} memoTitle={memoTitle} dirty={changed} onRestore={async revision=>{
     try{await storage.restoreRevision(memo,revision);await onRestored();notify('Earlier version restored');onClose();}catch(problem){setError(message(problem));}
    }}/>}
   </div>
   {error&&<div className="editor-error" role="alert"><Icon name="alert" size={18}/><p>{error}</p>{conflict&&<button type="button" className="button" onClick={()=>{setConflict(false);setMemo(null);void save(true);}}>Save as a new memo</button>}</div>}
   <div className="editor-note" role="status">{justAdded&&<div className="toast"><span>{justAdded.text}</span><button type="button" onClick={()=>{setAdded(null);travel(true);}}>Undo</button></div>}</div>
   {linking&&<LinkPicker ref={picker} found={suggestions} query={linking.query} current={choice} choose={choose}/>}
   <p className="unseen" role="status">{linking?suggestions.length?suggestions.length+(suggestions.length===1?' memo':' memos')+' to link':'No memo has that name':''}</p>
   <footer className="editor-foot">
    <div className="editor-tools" role="toolbar" aria-label="Formatting">
     {!preview&&<>{tool('Bold','bold',()=>wrap('**'))}{tool('Italic','italic',()=>wrap('*'))}{tool('Strikethrough','strike',()=>wrap('~~'))}{tool('Heading','heading',()=>prefix('# '))}{tool('Bulleted list','bullets',()=>prefix('- '))}</>}
     {tool(draft.items.length?'Turn checklist into text':'Turn text into checklist','checklist',toggleChecklist,draft.items.length>0)}
     {tool('Preview formatting','eye',()=>{setFind(null);setPreview(!preview);},preview)}
    </div>
    <div className="editor-tools">
     {tool('Connections','link',()=>setPanel(panel==='links'?'none':'links'),panel==='links')}
     {tool('Text from a photo','scan',()=>setPhoto({}))}
     {memo&&tool('Version history','clock',()=>setPanel(panel==='history'?'none':'history'),panel==='history')}
    </div>
    <Swatches value={draft.color} onPick={color=>update({color})}/>
    <p className="editor-status" role="status">{status||(memo?'Edited '+shortDate(memo.updatedAt):'')}</p>
    {changed&&<button type="button" className="button quiet" onClick={()=>void discard()}>Discard</button>}
    <button type="submit" className="button primary" disabled={saving}>Done</button>
   </footer>
  </form>
  {photo&&<PhotoDialog draft={draft} first={photo.first} onAdd={addFromPhoto} onCancel={()=>setPhoto(null)}/>}
  <Tip when={listTip} guide={guide} title="Make it a checklist" target={inEditor('Turn text into checklist')} keep={keep}>{press()} here and every line becomes something to tick off.</Tip>
  <Tip when={linkTip} guide={guide} title="Link your memos" target={inEditor('Connections')} keep={keep}>Type <kbd>[[</kbd> and pick a memo by its name, or open Connections here.</Tip>
 </Dialog>;
}

function LabelField({labels,known,onChange}:{labels:string[];known:readonly string[];onChange:(labels:string[])=>void}){
 const [text,setText]=useState('');
 const add=(value:string)=>{const next=value.replace(/^#/,'').trim();if(next&&!labels.includes(next)&&labels.length<32)onChange([...labels,next.slice(0,80)]);setText('');};
 return <div className="label-field"><Icon name="tag" size={18}/>{labels.map(label=><span className="chip" key={label}>{label}<button type="button" aria-label={'Remove label '+label} onClick={()=>onChange(labels.filter(other=>other!==label))}><Icon name="close" size={16}/></button></span>)}
  <input type="text" list="known-labels" aria-label="Add a label" placeholder={labels.length?'Add another':'Add a label'} maxLength={80} value={text}
   onChange={event=>{const value=event.target.value;if(value.endsWith(','))add(value.slice(0,-1));else setText(value);}}
   onKeyDown={event=>{if(event.key==='Enter'&&!event.ctrlKey&&!event.metaKey&&text.trim()){event.preventDefault();add(text);}else if(event.key==='Enter'&&!event.ctrlKey&&!event.metaKey)event.preventDefault();else if(event.key==='Backspace'&&!text&&labels.length)onChange(labels.slice(0,-1));}} onBlur={()=>text.trim()&&add(text)}/>
  <datalist id="known-labels">{known.filter(label=>!labels.includes(label)).map(label=><option key={label} value={label}/>)}</datalist></div>;
}

function Links({memo,draft,graph,insert,follow}:{memo:Memo|null;draft:Draft;graph:MemoLinkIndex;insert:(id:string)=>void;follow:(memo:Memo)=>void}){
 const [query,setQuery]=useState('');
 const found=useMemo(()=>{const q=query.trim().toLocaleLowerCase();return q?[...graph.visible.values()].filter(m=>m.id!==memo?.id&&!draft.body.includes(memoReference(m.id))&&(nameOf(m)+' '+m.labels.join(' ')).toLocaleLowerCase().includes(q)).slice(0,6):[];},[query,graph,memo,draft.body]);
 const linked=memo?connections(graph,memo.id):{outgoing:[],incoming:[],unavailable:0},related=memo?relatedMemos(graph,memo.id):[];
 const row=(entry:Memo,note?:string)=><li key={entry.id}><button type="button" onClick={()=>follow(entry)}><i {...paper(entry.color,'dot')}/>{nameOf(entry)}{note&&<small>{note}</small>}</button></li>;
 return <section className="panel" aria-label="Connections"><label className="field"><span>Link another memo</span><input type="search" value={query} placeholder="Find by title or label" onChange={event=>setQuery(event.target.value)}/></label>
  {query.trim()&&<ul className="rows">{found.map(entry=><li key={entry.id}><button type="button" onClick={()=>{insert(entry.id);setQuery('');}}><Icon name="plus" size={16}/>{nameOf(entry)}</button></li>)}{!found.length&&<li className="soft">No other memo matches.</li>}</ul>}
  {linked.outgoing.length>0&&<><h3>Links to</h3><ul className="rows">{linked.outgoing.map(m=>row(m))}</ul></>}
  {linked.incoming.length>0&&<><h3>Linked from</h3><ul className="rows">{linked.incoming.map(m=>row(m))}</ul></>}
  {related.length>0&&<><h3>Same labels</h3><ul className="rows">{related.map(entry=>row(entry.memo,entry.sharedLabels.join(', ')))}</ul></>}
  {linked.unavailable>0&&<p className="soft">{linked.unavailable} linked {linked.unavailable===1?'memo is':'memos are'} no longer available.</p>}
  {!query.trim()&&!linked.outgoing.length&&!linked.incoming.length&&!related.length&&<p className="soft">Nothing is connected yet. Linked memos show each other here.</p>}</section>;
}

function History({memo,memoTitle,dirty,onRestore}:{memo:Memo;memoTitle:(id:string)=>string|null;dirty:boolean;onRestore:(revision:number)=>void}){
 const [rows,setRows]=useState<Memo[]|null>(null),[failed,setFailed]=useState('');
 useEffect(()=>{let live=true;storage.history(memo.id).then(all=>live&&setRows(all),problem=>live&&setFailed(message(problem)));return ()=>{live=false;};},[memo.id]);
 return <section className="panel" aria-label="Version history"><h3>Version history</h3>{failed&&<p role="alert">{failed}</p>}{!rows&&!failed&&<p className="soft">Loading versions…</p>}
  {rows&&rows.length<2&&<p className="soft">This is the first version. Each saved change is kept here.</p>}
  {rows&&rows.length>1&&<ol className="versions">{rows.map(row=><li key={row.revision}><div><strong>{row.revision===memo.revision?'Current version':fullDate(row.updatedAt)}</strong><p>{plainNames([row.title,row.body,row.items.map(item=>(item.done?'✓ ':'○ ')+item.text).join('  ')].filter(Boolean).join(' · '),memoTitle).slice(0,220)}</p></div>{row.revision<memo.revision&&<button type="button" className="button" disabled={dirty} onClick={()=>onRestore(row.revision)}>Restore</button>}</li>)}</ol>}
  {dirty&&rows&&rows.length>1&&<p className="soft">Save or discard your changes before restoring a version.</p>}</section>;
}
export const emptyStart=(focus:'body'|'items'='body',body=''):EditorStart=>({memo:null,draft:{...blank(),body},focus});
