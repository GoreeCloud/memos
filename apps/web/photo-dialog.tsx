import {useEffect,useRef,useState,type ClipboardEvent,type DragEvent} from 'react';
import type {Draft} from '../../core/model.ts';
import {looksLikeList} from '../../core/guide.ts';
import {MAX_ITEMS} from '../../core/checklist.ts';
import {addItems,addText,asLines,asText,offered,type Line} from '../../core/photo-text.ts';
import {Dialog} from './dialog.tsx';
import {Icon} from './icons.tsx';
import {PhotoReader,type Read} from './photo-reader.ts';

type Row=Line&{id:string};
const rowsOf=(lines:readonly Line[]):Row[]=>lines.map(line=>({...line,id:crypto.randomUUID()}));
/** The picture in something that was pasted or dropped. */
export const pictureIn=(data:DataTransfer|null)=>[...data?.files??[]].find(file=>file.type.startsWith('image/'));
export const dropsFile=(data:DataTransfer|null)=>!!data?.types.includes('Files');

/** Reads a photo and shows what was found before any of it goes into the memo. */
export function PhotoDialog({draft,first,onAdd,onCancel}:{draft:Draft;first?:File;onAdd:(next:Draft,count:number,list:boolean)=>void;onCancel:()=>void}){
 const [state,setState]=useState<'choose'|'reading'|'found'>(first?'reading':'choose'),[problem,setProblem]=useState(''),[read,setRead]=useState<Read|null>(null);
 const [rows,setRows]=useState<Row[]>([]),[text,setText]=useState(''),[list,setList]=useState(true);
 const [reader]=useState(()=>new PhotoReader()),turn=useRef(0),shown=useRef<string|null>(null);
 const hand=matchMedia('(pointer:coarse)').matches;
 const drop=()=>{if(shown.current)URL.revokeObjectURL(shown.current);shown.current=null;};
 async function open(photo:File){
  const mine=++turn.current;setState('reading');setProblem('');
  try{
   const next=await reader.read(photo);if(mine!==turn.current){URL.revokeObjectURL(next.picture);return;}
   const lines=offered(next.lines,draft.title);
   if(!lines.length){URL.revokeObjectURL(next.picture);throw Error('No words were found in this photo. Printed words in good light are read best.');}
   drop();shown.current=next.picture;setRead(next);setRows(rowsOf(lines));setText(asText(lines));setList(draft.items.length>0||looksLikeList(lines.map(line=>line.text).join('\n')));setState('found');
  }catch(error){if(mine===turn.current){setProblem(error instanceof Error?error.message:String(error));setState('choose');}}
 }
 useEffect(()=>{if(first)void open(first);return ()=>{turn.current++;reader.close();drop();};},[]);
 // Both ways of keeping it show the same words, also after a correction.
 function keepAs(asList:boolean){if(asList===list)return;if(asList){if(text!==asText(rows))setRows(rowsOf(asLines(text)));}else setText(asText(rows));setList(asList);}
 const count=list?rows.filter(row=>row.text.trim()).length:asLines(text).length,next=!count?null:list?addItems(draft,rows,()=>crypto.randomUUID()):addText(draft,text);
 const pasted=(event:ClipboardEvent)=>{const file=pictureIn(event.clipboardData);if(file){event.preventDefault();void open(file);}};
 const dropped=(event:DragEvent)=>{event.preventDefault();event.stopPropagation();const file=pictureIn(event.dataTransfer);if(file)void open(file);else if(dropsFile(event.dataTransfer))setProblem('This file is not a picture.');};
 const pick=(label:string,icon:'camera'|'picture',camera?:boolean)=><label className={'photo-way'+(camera===hand?' first':'')}><Icon name={icon} size={32}/><span>{label}</span><input type="file" accept="image/*" capture={camera?'environment':undefined} onChange={event=>{const file=event.target.files?.[0];event.target.value='';if(file)void open(file);}}/></label>;
 const name=state==='found'?'Found in your photo':'Text from a photo';
 return <Dialog label={name} className={'photo'+(state==='found'?' found':'')} onDismiss={onCancel}>
  <div className="photo-body" onPaste={pasted} onDragOver={event=>{if(dropsFile(event.dataTransfer)){event.preventDefault();event.stopPropagation();}}} onDrop={dropped}>
   <header>{state==='found'&&<button type="button" className="icon-button" title="Back" aria-label="Back to the memo" onClick={onCancel}><Icon name="arrowLeft"/></button>}<h2>{name}</h2></header>
   {state==='choose'&&<>{problem&&<p className="dialog-note marked" role="alert"><Icon name="info"/><span>{problem}</span></p>}
    <div className="photo-ways">{hand&&pick('Take a photo','camera',true)}{pick('Choose a photo','picture',false)}</div>
    {!hand&&<p className="soft">You can also drop a picture here or paste one.</p>}
    <p className="photo-private"><Icon name="lock"/><span>This device reads the photo by itself. It is not sent anywhere.</span></p></>}
   {state==='reading'&&<div className="photo-reading" role="status"><i/><p>Reading your photo…</p></div>}
   {state==='found'&&read&&<>
    <div className="photo-scroll"><Picture read={read}/>
     <div className="photo-side">
      <div className="photo-bar"><p role="status">{list?`${count} of ${read.lines.length} ${read.lines.length===1?'line':'lines'}`:''}</p>
       <div className="segments" role="radiogroup" aria-label="Keep it as">{([['List','checklist',true],['Text','memo',false]] as const).map(([label,icon,value])=><label key={label}><input type="radio" name="photo-as" checked={list===value} onChange={()=>keepAs(value)}/><span><Icon name={icon} size={18}/>{label}</span></label>)}</div></div>
      {list?<ul className="photo-rows">{rows.map((row,i)=><li key={row.id}><i aria-hidden="true"/><input type="text" aria-label={'Line '+(i+1)} maxLength={1000} value={row.text} onChange={event=>setRows(rows.map(other=>other.id===row.id?{...other,text:event.target.value}:other))}/>
       <button type="button" className="icon-button small" aria-label={'Leave out line '+(i+1)} onClick={()=>setRows(rows.filter(other=>other.id!==row.id))}><Icon name="close" size={16}/></button></li>)}{!rows.length&&<li className="soft">Every line was left out.</li>}</ul>:
      <textarea className="photo-text" aria-label="Text" maxLength={100_000} value={text} onChange={event=>setText(event.target.value)}/>}
      {count>0&&!next&&<p className="dialog-note marked" role="alert"><Icon name="info"/><span>{list?`A memo can hold ${MAX_ITEMS} checklist items. Leave some lines out, or keep it as text.`:'This is more than one memo can hold.'}</span></p>}
     </div></div>
    <footer><label className="button quiet">Another photo<input type="file" accept="image/*" onChange={event=>{const file=event.target.files?.[0];event.target.value='';if(file)void open(file);}}/></label>
     <button type="button" className="button primary" disabled={!next} onClick={()=>onAdd(next!,count,list)}>Add to memo</button></footer></>}
   {state!=='found'&&<footer><button type="button" className="button" onClick={onCancel}>Cancel</button></footer>}
  </div></Dialog>;
}

/** The photo upright, moved so that everything that was found is in sight and marked. */
function Picture({read:{picture,width,height,turns,lines}}:{read:Read}){
 const side=turns%2===1,w=side?height:width,h=side?width:height,space=Math.max(w,h)*.03;
 const left=Math.max(0,Math.min(...lines.map(line=>line.left))-space),top=Math.max(0,Math.min(...lines.map(line=>line.top))-space),right=Math.min(w,Math.max(...lines.map(line=>line.right))+space),bottom=Math.min(h,Math.max(...lines.map(line=>line.bottom))+space);
 const upright=['',`translate(${w} 0) rotate(90)`,`translate(${w} ${h}) rotate(180)`,`translate(0 ${h}) rotate(270)`][turns];
 return <svg className="photo-picture" role="img" aria-label="Your photo, with the lines that were found" viewBox={`${left} ${top} ${right-left} ${bottom-top}`}>
  <image href={picture} width={width} height={height} transform={upright||undefined}/>
  {lines.map((line,i)=>{const room=Math.min(line.bottom-line.top,line.right-line.left)*.18;return <rect key={i} x={line.left-room} y={line.top-room} width={line.right-line.left+2*room} height={line.bottom-line.top+2*room} rx={room*2}/>;})}</svg>;
}
