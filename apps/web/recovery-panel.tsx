import {useRef,useState,type RefObject} from 'react';
import * as storage from './store.ts';
import {Icon} from './icons.tsx';
import type {MemoSelection} from '../../core/bulk.ts';
import {runMutation} from '../../core/mutation.ts';
import {previewRecovery,type RecoveryPreview} from '../../core/recovery-preview.ts';
import {MAX_BACKUP_BYTES,decodeRecoveryFile} from '../../core/recovery.ts';
import type {RecoveryPart} from '../../core/partition.ts';
import {createRecoveryManifest,parseManifest,partName,MAX_MANIFEST_BYTES} from '../../core/recovery-set.ts';
import {MAX_PARTITION_BYTES,MAX_RECOVERY_PARTS} from '../../core/partition.ts';
import {encryptRecovery,decryptRecovery,MAX_ENCRYPTED_BACKUP_BYTES} from '../../core/encrypted-recovery.ts';
import {encryptRecoverySet,MAX_ENCRYPTED_SET_BYTES,type EncryptedRecoveryFile} from '../../core/encrypted-set.ts';
import {MAX_ENCRYPTED_MANIFEST_BYTES} from '../../core/encrypted-recovery.ts';
// IndexedDB and Web Crypto report failures in developer terms; these are the ones people meet.
function plain(error:unknown):string{
 const name=error instanceof Error?error.name:'',text=error instanceof Error?error.message:String(error);
 if(name==='ConstraintError')return 'Some of these memos are already here, so nothing was restored.';
 if(name==='QuotaExceededError')return 'This browser has no space left for the backup. Nothing was restored.';
 if(name==='SyntaxError'||name==='TypeError')return 'This file is damaged or is not a Memos backup.';
 return text;
}
type RecoveryOptions={
 ready:boolean;busy:boolean;editorOccupied:boolean;selection:MemoSelection[];captureLock:RefObject<boolean>;
 setBusy:(value:boolean)=>void;setReady:(value:boolean)=>void;setMessage:(value:string)=>void;
 refresh:()=>Promise<void>;refreshDrafts:()=>Promise<void>;saved:()=>void;failed:()=>void;
};
export function useRecovery({ready,busy,editorOccupied,selection,captureLock,setBusy,setReady,setMessage,refresh,refreshDrafts,saved,failed}:RecoveryOptions){
 const backupReadGeneration=useRef(0);
 const exportPassphrase=useRef<HTMLInputElement>(null),confirmPassphrase=useRef<HTMLInputElement>(null),importPassphrase=useRef<HTMLInputElement>(null);
 const [multipart,setMultipart]=useState<{id:string;parts:RecoveryPart[];manifest:string}|null>(null);
 const [encryptedParts,setEncryptedParts]=useState<EncryptedRecoveryFile[]>([]);
 const [backup,setBackup]=useState<RecoveryPreview|null>(null);
 async function prepareMultipart(){
  if(captureLock.current||busy||!ready)return;
  captureLock.current=true;setBusy(true);setMultipart(null);
  try{
   const parts=await storage.exportPartitionedBackup();
   const id=crypto.randomUUID(),manifest=await createRecoveryManifest(id,parts);
   setMultipart({id,parts,manifest});
   saved();setMessage('The set is ready. Save the list and every part.');
  }catch(e){failed();setMessage(plain(e));}finally{captureLock.current=false;setBusy(false);}
 }
 function downloadManifest(id:string,source:string){
  const url=URL.createObjectURL(new Blob([source],{type:'application/json'})),a=document.createElement('a');
  a.href=url;a.download='goreecloud-memos-'+id+'-manifest.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
 }
 async function importSet(files:File[]){
  if(captureLock.current||busy||!ready||editorOccupied||!files.length)return;
  if(files.length>MAX_RECOVERY_PARTS+1){setMessage('Too many files for one set.');return;}
  const manifests=files.filter(f=>f.name.endsWith('-manifest.json'));
  if(manifests.length!==1){setMessage('Choose the list of parts and every numbered part together.');return;}
  const manifestFile=manifests[0],parts=files.filter(f=>f!==manifestFile);
  if(manifestFile.size>MAX_MANIFEST_BYTES||parts.some(f=>f.size>MAX_BACKUP_BYTES)||parts.reduce((sum,f)=>sum+f.size,0)>MAX_PARTITION_BYTES){setMessage('These files are larger than a backup set can be.');return;}
  captureLock.current=true;setBusy(true);setBackup(null);backupReadGeneration.current++;
  try{
   const manifest=decodeRecoveryFile(new Uint8Array(await manifestFile.arrayBuffer()),MAX_MANIFEST_BYTES),info=parseManifest(manifest);
   if(!window.confirm('Restore all '+info.parts.length+' parts? Memos you already have are never replaced.'))return;
   const sources=await Promise.all(parts.map(async f=>({name:f.name,source:decodeRecoveryFile(new Uint8Array(await f.arrayBuffer()))})));
   const result=await runMutation(()=>storage.restoreRecoverySet(manifest,sources),async()=>{await refresh();await refreshDrafts();});
   if(!result.committed){setMessage(plain(result.error));return;}
   setMessage(result.refresh==='ok'?'Backup restored':'Backup restored, but the board could not refresh. Reload the page.');
   if(result.refresh==='failed')setReady(false);
  }catch(e){setMessage(plain(e));}finally{captureLock.current=false;setBusy(false);}
 }
 function downloadPart(part:RecoveryPart,index:number,batch:string,total:number){
  const blob=new Blob([part.source],{type:'application/json'}),url=URL.createObjectURL(blob),a=document.createElement('a');
  a.href=url;a.download=partName(batch,index,total);
  a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
 }
 async function download(mode:'all'|'selected'|'drafts'='all'){
  if(captureLock.current||busy||!ready)return;
  captureLock.current=true;setBusy(true);
  try{
   const source=mode==='selected'?await storage.exportSelectedBackup(selection):mode==='drafts'?await storage.exportDraftBackup():await storage.exportBackup();
   const blob=new Blob([source],{type:'application/json'}),url=URL.createObjectURL(blob),a=document.createElement('a');
   a.href=url;a.download='goreecloud-memos-'+(mode==='all'?'recovery':mode==='selected'?'selected-notes':'saved-drafts')+'.json';
   a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
   setMessage(mode==='selected'?'Selected memos saved to a file':mode==='drafts'?'Drafts saved to a file':'Backup saved to a file');saved();
  }catch(e){failed();setMessage(plain(e));}finally{captureLock.current=false;setBusy(false);}
 }
 async function prepareEncryptedSet(){
  if(captureLock.current||busy||!ready)return;
  const passphrase=exportPassphrase.current?.value??'',confirmation=confirmPassphrase.current?.value??'';
  if(exportPassphrase.current)exportPassphrase.current.value='';
  if(confirmPassphrase.current)confirmPassphrase.current.value='';
  if(passphrase!==confirmation||Array.from(passphrase).length<16){setMessage('Enter the same passphrase twice, with at least 16 characters.');return;}
  captureLock.current=true;setBusy(true);setEncryptedParts([]);
  try{
   const parts=await storage.exportPartitionedBackup();
   setEncryptedParts(await encryptRecoverySet(crypto.randomUUID(),parts,passphrase));
   saved();setMessage('The encrypted set is ready. Save every file.');
  }catch(e){failed();setMessage(plain(e));}finally{captureLock.current=false;setBusy(false);}
 }
 function downloadEncryptedPart(file:EncryptedRecoveryFile){
  const url=URL.createObjectURL(new Blob([file.data],{type:'application/octet-stream'})),a=document.createElement('a');
  a.href=url;a.download=file.name;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
 }
 async function importEncryptedSet(files:File[]){
  if(captureLock.current||busy||!ready||editorOccupied||!files.length)return;
  const passphrase=importPassphrase.current?.value??'';
  if(importPassphrase.current)importPassphrase.current.value='';
  if(files.length<2||files.length>MAX_RECOVERY_PARTS+1||files.filter(f=>f.name.endsWith('-manifest.gcmset')).length!==1){setMessage('Choose the encrypted list of parts and every encrypted part together.');return;}
  if(files.some(f=>f.size>(f.name.endsWith('-manifest.gcmset')?MAX_ENCRYPTED_MANIFEST_BYTES:MAX_ENCRYPTED_BACKUP_BYTES))||files.reduce((sum,f)=>sum+f.size,0)>MAX_ENCRYPTED_SET_BYTES){setMessage('These files are larger than a backup set can be.');return;}
  if(!window.confirm('Restore this encrypted set? Memos you already have are never replaced.'))return;
  captureLock.current=true;setBusy(true);setBackup(null);backupReadGeneration.current++;
  try{
   const inputs=await Promise.all(files.map(async f=>({name:f.name,data:new Uint8Array(await f.arrayBuffer())})));
   const result=await runMutation(()=>storage.restoreEncryptedSet(inputs,passphrase),async()=>{await refresh();await refreshDrafts();});
   if(!result.committed){setMessage(plain(result.error));return;}
   setMessage(result.refresh==='ok'?'Backup restored':'Backup restored, but the board could not refresh. Reload the page.');
   if(result.refresh==='failed')setReady(false);
  }catch(e){setMessage(plain(e));}finally{captureLock.current=false;setBusy(false);}
 }
 async function downloadEncrypted(){
  if(captureLock.current||busy||!ready)return;
  const passphrase=exportPassphrase.current?.value??'',confirmation=confirmPassphrase.current?.value??'';
  if(exportPassphrase.current)exportPassphrase.current.value='';
  if(confirmPassphrase.current)confirmPassphrase.current.value='';
  if(passphrase!==confirmation||Array.from(passphrase).length<16){setMessage('Enter the same passphrase twice, with at least 16 characters.');return;}
  captureLock.current=true;setBusy(true);
  try{
   const source=await storage.exportBackup(),encrypted=await encryptRecovery(source,passphrase);
   const url=URL.createObjectURL(new Blob([encrypted],{type:'application/octet-stream'})),a=document.createElement('a');
   a.href=url;a.download='goreecloud-memos-encrypted.gcmemo';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
   saved();setMessage('Encrypted backup saved. Keep the passphrase somewhere safe.');
  }catch(e){failed();setMessage(plain(e));}finally{captureLock.current=false;setBusy(false);}
 }
 async function readEncryptedBackup(file:File|undefined){
  if(!file||captureLock.current||busy||!ready||editorOccupied)return;
  const passphrase=importPassphrase.current?.value??'';
  if(importPassphrase.current)importPassphrase.current.value='';
  const generation=++backupReadGeneration.current;setBackup(null);
  if(file.size>MAX_ENCRYPTED_BACKUP_BYTES){setMessage('This file is larger than a backup can be.');return;}
  captureLock.current=true;setBusy(true);
  try{
   const source=await decryptRecovery(new Uint8Array(await file.arrayBuffer()),passphrase);
   if(generation!==backupReadGeneration.current)return;
   setBackup(previewRecovery(source));
   setMessage('Backup opened. Check the details, then restore.');
  }catch(e){if(generation===backupReadGeneration.current)setMessage(plain(e));}
  finally{captureLock.current=false;setBusy(false);}
 }
 async function readBackup(file:File|undefined){
  if(captureLock.current||busy||!ready||editorOccupied)return;
  const generation=++backupReadGeneration.current;setBackup(null);if(!file)return;
  try{if(file.size>MAX_BACKUP_BYTES)throw Error('Snapshot exceeds the preview restore limit');const source=decodeRecoveryFile(new Uint8Array(await file.arrayBuffer()));
   if(generation!==backupReadGeneration.current)return;
   setBackup(previewRecovery(source));setMessage('Backup opened. Check the details, then restore.');
  }catch(e){if(generation===backupReadGeneration.current)setMessage(plain(e));}
 }

 async function commitPreview(){
  if(!backup||editorOccupied||captureLock.current||busy||!ready)return;
  captureLock.current=true;setBusy(true);backupReadGeneration.current++;
  try{
   const result=await runMutation(()=>storage.restoreBackup(backup.source),async()=>{await refresh();await refreshDrafts();});
   if(!result.committed){setMessage(plain(result.error));return;}
   setBackup(null);
   setMessage(result.refresh==='ok'?'Backup restored':'Backup restored, but the board could not refresh. Reload the page.');
   if(result.refresh==='failed')setReady(false);
  }finally{captureLock.current=false;setBusy(false);}
 }
 function cancelPreview(){backupReadGeneration.current++;setBackup(null);}

 return {backup,multipart,encryptedParts,exportPassphrase,confirmPassphrase,importPassphrase,prepareMultipart,downloadManifest,importSet,downloadPart,download,prepareEncryptedSet,downloadEncryptedPart,importEncryptedSet,downloadEncrypted,readEncryptedBackup,readBackup,commitPreview,cancelPreview,setMultipart,setEncryptedParts};
}
type PanelProps={recovery:ReturnType<typeof useRecovery>;ready:boolean;busy:boolean};
const size=(bytes:number)=>bytes<1_048_576?Math.max(1,Math.round(bytes/1024))+' KB':(bytes/1_048_576).toFixed(1)+' MB';
export function BackupPanel({recovery,ready,busy}:PanelProps){
 const {backup,multipart,encryptedParts,exportPassphrase,confirmPassphrase,importPassphrase,download,downloadEncrypted,prepareMultipart,downloadManifest,downloadPart,setMultipart,prepareEncryptedSet,downloadEncryptedPart,setEncryptedParts,importSet,readBackup,readEncryptedBackup,importEncryptedSet,commitPreview,cancelPreview}=recovery;
 const off=!ready||busy;
 const file=(label:string,accept:string,multiple:boolean,run:(files:File[])=>void)=><label className="button file">{label}<input type="file" accept={accept} multiple={multiple} disabled={off} onChange={event=>{const files=[...event.currentTarget.files??[]];event.currentTarget.value='';if(files.length)run(files);}}/></label>;
 return <div className="backup">
  <h3>Make a backup</h3>
  <p className="soft">A backup holds your memos, their earlier versions and kept drafts.</p>
  <form className="backup-form" onSubmit={event=>{event.preventDefault();void downloadEncrypted();}}><fieldset disabled={off}>
   <label className="field"><span>Passphrase for this backup</span><input ref={exportPassphrase} type="password" autoComplete="new-password" minLength={16} maxLength={1024} required/></label>
   <label className="field"><span>Repeat the passphrase</span><input ref={confirmPassphrase} type="password" autoComplete="new-password" minLength={16} maxLength={1024} required/></label>
   <p className="soft">Use at least 16 characters and keep it somewhere safe. Without it the backup cannot be opened, not even by GoreeCloud.</p>
   <button type="submit" className="button primary"><Icon name="lock" size={18}/>Save encrypted backup</button></fieldset></form>
  <details className="answer"><summary>Other kinds of backup</summary><p>These suit very large collections. The first three are not encrypted, so anyone with the file can read it.</p><div className="row wrap"><button type="button" className="button" disabled={off} onClick={()=>void download()}>Readable file</button><button type="button" className="button" disabled={off} onClick={()=>void prepareMultipart()}>Readable set of files</button><button type="button" className="button" disabled={off} onClick={()=>void download('drafts')}>Drafts only</button><button type="button" className="button" disabled={off} onClick={()=>void prepareEncryptedSet()}>Encrypted set of files</button></div><p className="soft">The encrypted set uses the passphrase entered above.</p></details>
  {multipart&&<div className="callout"><p><strong>Save the list and every part.</strong> All of them are needed to restore the set.</p><ul className="rows"><li><button type="button" onClick={()=>downloadManifest(multipart.id,multipart.manifest)}><Icon name="download" size={18}/>List of parts</button></li>{multipart.parts.map((part,index)=><li key={index}><button type="button" onClick={()=>downloadPart(part,index,multipart.id,multipart.parts.length)}><Icon name="download" size={18}/>Part {index+1} of {multipart.parts.length}<small>{part.memos} memos, {size(part.bytes)}</small></button></li>)}</ul><button type="button" className="button quiet" onClick={()=>setMultipart(null)}>Close</button></div>}
  {encryptedParts.length>0&&<div className="callout"><p><strong>Save all {encryptedParts.length} files and keep their names.</strong></p><ul className="rows">{encryptedParts.map(part=><li key={part.name}><button type="button" onClick={()=>downloadEncryptedPart(part)}><Icon name="download" size={18}/>{part.name.endsWith('-manifest.gcmset')?'List of parts':part.name.replace(/^.*-part-/,'Part ').replace(/\.\w+$/,'').replaceAll('-',' ')}<small>{size(part.data.byteLength)}</small></button></li>)}</ul><button type="button" className="button quiet" onClick={()=>setEncryptedParts([])}>Close</button></div>}
  <h3>Restore a backup</h3>
  <p className="soft">Restoring only adds memos. It never replaces one you already have, and it stops without changing anything if a file is damaged or a memo is already here.</p>
  <div className="backup-form"><label className="field"><span>Passphrase, for encrypted backups</span><input ref={importPassphrase} type="password" autoComplete="off" maxLength={1024}/></label>
   <div className="row wrap">{file('Open encrypted backup','.gcmemo,application/octet-stream',false,files=>void readEncryptedBackup(files[0]))}{file('Open encrypted set','.gcmset,.gcmemo,application/octet-stream',true,files=>void importEncryptedSet(files))}{file('Open readable file','.json,application/json',false,files=>void readBackup(files[0]))}{file('Open readable set','.json,application/json',true,files=>void importSet(files))}</div></div>
  {backup&&<div className="callout" role="status"><p><strong>{backup.count} {backup.count===1?'memo':'memos'} ready to restore</strong>, with {backup.revisionCount} saved versions and {backup.draftCount} drafts.</p><div className="row"><button type="button" className="button primary" disabled={busy} onClick={()=>void commitPreview()}>Restore</button><button type="button" className="button quiet" disabled={busy} onClick={cancelPreview}>Cancel</button></div></div>}
 </div>;
}
