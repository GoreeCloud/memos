import {useState} from 'react';
import type {Memo} from '../../core/model.ts';
import {MAX_BULK_MEMOS} from '../../core/bulk.ts';
import {fileName,markdownFiles,memosToPage} from '../../core/export.ts';
import {zip} from '../../core/zip.ts';
import * as storage from './store.ts';
import {Dialog} from './dialog.tsx';
import {Icon,type IconName} from './icons.tsx';
import {nameOf} from './memo-tile.tsx';

export type ExportScope={heading:string;memos:readonly Memo[];everything?:boolean};
export type ExportKind='markdown'|'page'|'backup';
export function saveFile(data:BlobPart,name:string,type:string){
 const url=URL.createObjectURL(new Blob([data],{type})),link=document.createElement('a');
 link.href=url;link.download=name;link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
}
const day=(value:string)=>new Date(value).toLocaleDateString('en-US',{dateStyle:'long'});
export async function exportMemos({heading,memos,everything}:ExportScope,kind:ExportKind,titleOf:(id:string)=>string|null,tickedLast:boolean){
 if(kind==='backup'){
  saveFile(everything?await storage.exportBackup():await storage.exportSelectedBackup(memos.map(({id,revision})=>({id,revision}))),'goreecloud-memos-'+(everything?'recovery':'selected-notes')+'.json','application/json');return;
 }
 const today=new Date(),name=fileName(heading)+' '+[today.getFullYear(),today.getMonth()+1,today.getDate()].map(n=>String(n).padStart(2,'0')).join('-');
 if(kind==='page'){saveFile(memosToPage(memos,{heading,titleOf,date:day,now:today.toISOString(),tickedLast}),name+'.html','text/html');return;}
 const files=markdownFiles(memos,nameOf,titleOf);
 if(files.length===1)saveFile(files[0].data as BlobPart,files[0].name.split('/').at(-1)!,'text/markdown');
 else saveFile(zip(files),name+'.zip','application/zip');
}

export function ExportDialog({scope,busy,onExport,onCancel}:{scope:ExportScope;busy:boolean;onExport:(kind:ExportKind)=>void;onCancel:()=>void}){
 const [kind,setKind]=useState<ExportKind>('markdown'),{memos,everything}=scope,count=memos.length,tooMany=!everything&&count>MAX_BULK_MEMOS;
 const kinds:[ExportKind,IconName,string,string][]=[
  ['markdown','file','Markdown',count===1?'One text file. Opens in any notes app.':'One text file per memo, together in a zip. Opens in any notes app.'],
  ['page','globe','Web page','One page that opens in any browser and prints well.'],
  ['backup','shield','Memos backup',tooMany?`Holds up to ${MAX_BULK_MEMOS} memos at a time. Settings can back up everything.`:everything?'Everything, with earlier versions, drafts and the trash. Only for bringing it back into Memos.':'Everything, with earlier versions. Only for bringing it back into Memos.']];
 return <Dialog label={`Export ${count} ${count===1?'memo':'memos'}`} className="confirm" onDismiss={onCancel}><form className="confirm-body" onSubmit={event=>{event.preventDefault();onExport(kind);}}>
  <h2>Export {count} {count===1?'memo':'memos'}</h2>
  <fieldset className="kinds" aria-label="Kind of file">{kinds.map(([id,icon,name,text])=><label key={id}><Icon name={icon} size={24}/><span><strong>{name}</strong><small>{text}</small></span><input type="radio" name="export-kind" value={id} aria-label={name+'. '+text} checked={kind===id} disabled={id==='backup'&&tooMany} data-autofocus={id==='markdown'||undefined} onChange={()=>setKind(id)}/></label>)}</fieldset>
  <p className="dialog-note"><Icon name="info" size={18}/><span>{count===1&&kind!=='backup'?'This file is not encrypted. Anyone who has it can read it.':'These files are not encrypted. Anyone who has them can read them.'}</span></p>
  <div className="row end"><button type="button" className="button" onClick={onCancel}>Cancel</button><button type="submit" className="button primary" disabled={busy||!count}>Save</button></div>
 </form></Dialog>;
}
