import {useRef,useState,type RefObject} from 'react';
import * as storage from './store.ts';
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
type RecoveryOptions={
 ready:boolean;busy:boolean;editorOccupied:boolean;selection:MemoSelection[];captureLock:RefObject<boolean>;
 setBusy:(value:boolean)=>void;setReady:(value:boolean)=>void;setMessage:(value:string)=>void;
 refresh:()=>Promise<void>;refreshDrafts:()=>Promise<void>;
};
export function useRecovery({ready,busy,editorOccupied,selection,captureLock,setBusy,setReady,setMessage,refresh,refreshDrafts}:RecoveryOptions){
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
   setMessage('Recovery parts prepared from one stored snapshot. Save every part.');
  }catch(e){setMessage(String(e));}finally{captureLock.current=false;setBusy(false);}
 }
 function downloadManifest(id:string,source:string){
  const url=URL.createObjectURL(new Blob([source],{type:'application/json'})),a=document.createElement('a');
  a.href=url;a.download='goreecloud-memos-'+id+'-manifest.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
 }
 async function importSet(files:File[]){
  if(captureLock.current||busy||!ready||editorOccupied||!files.length)return;
  if(files.length>MAX_RECOVERY_PARTS+1){setMessage('Too many recovery set files.');return;}
  const manifests=files.filter(f=>f.name.endsWith('-manifest.json'));
  if(manifests.length!==1){setMessage('Select exactly one manifest and all numbered parts.');return;}
  const manifestFile=manifests[0],parts=files.filter(f=>f!==manifestFile);
  if(manifestFile.size>MAX_MANIFEST_BYTES||parts.some(f=>f.size>MAX_BACKUP_BYTES)||parts.reduce((sum,f)=>sum+f.size,0)>MAX_PARTITION_BYTES){setMessage('Recovery set exceeds size limits.');return;}
  captureLock.current=true;setBusy(true);setBackup(null);backupReadGeneration.current++;
  try{
   const manifest=decodeRecoveryFile(new Uint8Array(await manifestFile.arrayBuffer()),MAX_MANIFEST_BYTES),info=parseManifest(manifest);
   if(!window.confirm('Restore all '+info.parts.length+' declared parts together? Existing IDs will not be overwritten.'))return;
   const sources=await Promise.all(parts.map(async f=>({name:f.name,source:decodeRecoveryFile(new Uint8Array(await f.arrayBuffer()))})));
   const result=await runMutation(()=>storage.restoreRecoverySet(manifest,sources),async()=>{await refresh();await refreshDrafts();});
   if(!result.committed){setMessage(String(result.error));return;}
   setMessage(result.refresh==='ok'?'Recovery set restored atomically.':'Recovery set committed; refresh failed. Reload before further changes.');
   if(result.refresh==='failed')setReady(false);
  }catch(e){setMessage(String(e));}finally{captureLock.current=false;setBusy(false);}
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
   setMessage(mode==='selected'?'Selected notes and their available history prepared for download. Drafts are excluded.':mode==='drafts'?'Saved draft bundle prepared for download. Current notes and revisions are excluded.':'Recovery bundle prepared for download. Includes saved drafts.');
  }catch(e){setMessage(String(e));}finally{captureLock.current=false;setBusy(false);}
 }
 async function prepareEncryptedSet(){
  if(captureLock.current||busy||!ready)return;
  const passphrase=exportPassphrase.current?.value??'',confirmation=confirmPassphrase.current?.value??'';
  if(exportPassphrase.current)exportPassphrase.current.value='';
  if(confirmPassphrase.current)confirmPassphrase.current.value='';
  if(passphrase!==confirmation||Array.from(passphrase).length<16){setMessage('Enter matching passphrases of at least 16 characters.');return;}
  captureLock.current=true;setBusy(true);setEncryptedParts([]);
  try{
   const parts=await storage.exportPartitionedBackup();
   setEncryptedParts(await encryptRecoverySet(crypto.randomUUID(),parts,passphrase));
   setMessage('Encrypted recovery set prepared. Save every file and keep the passphrase separately.');
  }catch(e){setMessage(String(e));}finally{captureLock.current=false;setBusy(false);}
 }
 function downloadEncryptedPart(file:EncryptedRecoveryFile){
  const url=URL.createObjectURL(new Blob([file.data],{type:'application/octet-stream'})),a=document.createElement('a');
  a.href=url;a.download=file.name;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
 }
 async function importEncryptedSet(files:File[]){
  if(captureLock.current||busy||!ready||editorOccupied||!files.length)return;
  const passphrase=importPassphrase.current?.value??'';
  if(importPassphrase.current)importPassphrase.current.value='';
  if(files.length<2||files.length>MAX_RECOVERY_PARTS+1||files.filter(f=>f.name.endsWith('-manifest.gcmset')).length!==1){setMessage('Select one encrypted manifest and all its encrypted parts.');return;}
  if(files.some(f=>f.size>(f.name.endsWith('-manifest.gcmset')?MAX_ENCRYPTED_MANIFEST_BYTES:MAX_ENCRYPTED_BACKUP_BYTES))||files.reduce((sum,f)=>sum+f.size,0)>MAX_ENCRYPTED_SET_BYTES){setMessage('Encrypted recovery set exceeds size limits.');return;}
  if(!window.confirm('Authenticate and restore all selected encrypted files together? Existing IDs will not be overwritten.'))return;
  captureLock.current=true;setBusy(true);setBackup(null);backupReadGeneration.current++;
  try{
   const inputs=await Promise.all(files.map(async f=>({name:f.name,data:new Uint8Array(await f.arrayBuffer())})));
   const result=await runMutation(()=>storage.restoreEncryptedSet(inputs,passphrase),async()=>{await refresh();await refreshDrafts();});
   if(!result.committed){setMessage(String(result.error));return;}
   setMessage(result.refresh==='ok'?'Encrypted recovery set restored atomically.':'Encrypted recovery committed; refresh failed. Reload before further changes.');
   if(result.refresh==='failed')setReady(false);
  }catch(e){setMessage(String(e));}finally{captureLock.current=false;setBusy(false);}
 }
 async function downloadEncrypted(){
  if(captureLock.current||busy||!ready)return;
  const passphrase=exportPassphrase.current?.value??'',confirmation=confirmPassphrase.current?.value??'';
  if(exportPassphrase.current)exportPassphrase.current.value='';
  if(confirmPassphrase.current)confirmPassphrase.current.value='';
  if(passphrase!==confirmation||Array.from(passphrase).length<16){setMessage('Enter matching passphrases of at least 16 characters.');return;}
  captureLock.current=true;setBusy(true);
  try{
   const source=await storage.exportBackup(),encrypted=await encryptRecovery(source,passphrase);
   const url=URL.createObjectURL(new Blob([encrypted],{type:'application/octet-stream'})),a=document.createElement('a');
   a.href=url;a.download='goreecloud-memos-encrypted.gcmemo';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
   setMessage('Encrypted recovery prepared for download. Keep the passphrase separately; it cannot be recovered.');
  }catch(e){setMessage(String(e));}finally{captureLock.current=false;setBusy(false);}
 }
 async function readEncryptedBackup(file:File|undefined){
  if(!file||captureLock.current||busy||!ready||editorOccupied)return;
  const passphrase=importPassphrase.current?.value??'';
  if(importPassphrase.current)importPassphrase.current.value='';
  const generation=++backupReadGeneration.current;setBackup(null);
  if(file.size>MAX_ENCRYPTED_BACKUP_BYTES){setMessage('Encrypted recovery exceeds the file size limit.');return;}
  captureLock.current=true;setBusy(true);
  try{
   const source=await decryptRecovery(new Uint8Array(await file.arrayBuffer()),passphrase);
   if(generation!==backupReadGeneration.current)return;
   setBackup(previewRecovery(source));
   setMessage('Encrypted recovery authenticated and decrypted. Review before importing.');
  }catch(e){if(generation===backupReadGeneration.current)setMessage(String(e));}
  finally{captureLock.current=false;setBusy(false);}
 }
 async function readBackup(file:File|undefined){
  if(captureLock.current||busy||!ready||editorOccupied)return;
  const generation=++backupReadGeneration.current;setBackup(null);if(!file)return;
  try{if(file.size>MAX_BACKUP_BYTES)throw Error('Snapshot exceeds the preview restore limit');const source=decodeRecoveryFile(new Uint8Array(await file.arrayBuffer()));
   if(generation!==backupReadGeneration.current)return;
   setBackup(previewRecovery(source));setMessage('Validated snapshot; review before importing.');
  }catch(e){if(generation===backupReadGeneration.current)setMessage(String(e));}
 }

 async function commitPreview(){
  if(!backup||editorOccupied||captureLock.current||busy||!ready)return;
  captureLock.current=true;setBusy(true);backupReadGeneration.current++;
  try{
   const result=await runMutation(()=>storage.restoreBackup(backup.source),async()=>{await refresh();await refreshDrafts();});
   if(!result.committed){setMessage(String(result.error));return;}
   setBackup(null);
   setMessage(result.refresh==='ok'?'Snapshot imported without overwriting.':'Snapshot committed; refresh failed. Reload before further changes.');
   if(result.refresh==='failed')setReady(false);
  }finally{captureLock.current=false;setBusy(false);}
 }
 function cancelPreview(){backupReadGeneration.current++;setBackup(null);}

 return {backup,multipart,encryptedParts,exportPassphrase,confirmPassphrase,importPassphrase,prepareMultipart,downloadManifest,importSet,downloadPart,download,prepareEncryptedSet,downloadEncryptedPart,importEncryptedSet,downloadEncrypted,readEncryptedBackup,readBackup,commitPreview,cancelPreview,setMultipart,setEncryptedParts};
}
type PanelProps={recovery:ReturnType<typeof useRecovery>;ready:boolean;busy:boolean;editorOccupied:boolean};
export function RecoverySetPanel({recovery,ready,busy,editorOccupied}:PanelProps){
 const {multipart,downloadManifest,importSet,downloadPart,setMultipart}=recovery;
 return <><section className="restore" aria-label="Restore recovery set"><label>Restore manifest and all parts<input type="file" multiple accept=".json,application/json" disabled={!ready||busy||editorOccupied} onChange={e=>{const files=Array.from(e.currentTarget.files??[]);e.currentTarget.value="";void importSet(files);}}/></label></section>{multipart&&<section className="restore" aria-label="Prepared recovery parts"><h2>Recovery parts ({multipart.parts.length})</h2><button onClick={()=>downloadManifest(multipart.id,multipart.manifest)}>Download recovery manifest</button><p>Save the manifest and every numbered file. Restore the complete set together or restore individual parts separately. These files are not encrypted.</p>{multipart.parts.map((part,index)=><div key={index}><button onClick={()=>downloadPart(part,index,multipart.id,multipart.parts.length)}>Download part {index+1} of {multipart.parts.length}</button> {part.memos} notes, {part.revisions} revisions, {part.drafts} drafts · {(part.bytes/1048576).toFixed(2)} MiB</div>)}<button onClick={()=>setMultipart(null)}>Clear prepared files</button></section>}</>;
}
export function RecoveryPanel({recovery,ready,busy,editorOccupied}:PanelProps){
 const {backup,encryptedParts,exportPassphrase,confirmPassphrase,importPassphrase,prepareEncryptedSet,downloadEncryptedPart,importEncryptedSet,downloadEncrypted,readEncryptedBackup,readBackup,commitPreview,cancelPreview,setEncryptedParts}=recovery;
 return <><section className="restore" aria-label="Encrypted recovery"><h2>Encrypted recovery</h2><p>Protect a single full recovery bundle or a multipart recovery set. Use a long unique passphrase; losing it makes recovery impossible. Browser storage and ordinary JSON exports are not encrypted.</p><fieldset disabled={!ready||busy}><label>New recovery passphrase<input ref={exportPassphrase} type="password" autoComplete="new-password" minLength={16} maxLength={1024}/></label><label>Confirm recovery passphrase<input ref={confirmPassphrase} type="password" autoComplete="new-password" minLength={16} maxLength={1024}/></label><button type="button" onClick={downloadEncrypted}>Export encrypted recovery</button><button type="button" onClick={prepareEncryptedSet}>Prepare encrypted multipart recovery</button><label>Existing recovery passphrase<input ref={importPassphrase} type="password" autoComplete="off" maxLength={1024}/></label><label>Choose encrypted recovery file<input type="file" accept=".gcmemo,application/octet-stream" disabled={editorOccupied} onChange={e=>{const file=e.currentTarget.files?.[0];e.currentTarget.value="";void readEncryptedBackup(file);}}/></label><label>Choose encrypted manifest and all parts<input type="file" multiple accept=".gcmset,.gcmemo,application/octet-stream" disabled={editorOccupied} onChange={e=>{const files=Array.from(e.currentTarget.files??[]);e.currentTarget.value="";void importEncryptedSet(files);}}/></label></fieldset>{encryptedParts.length>0&&<div><h3>Prepared encrypted files ({encryptedParts.length})</h3><p>Save the complete set. Keep the original filenames.</p>{encryptedParts.map(file=><div key={file.name}><button type="button" onClick={()=>downloadEncryptedPart(file)}>Download {file.name}</button> {(file.data.byteLength/1048576).toFixed(2)} MiB</div>)}<button type="button" onClick={()=>setEncryptedParts([])}>Clear prepared encrypted files</button></div>}</section><section className="restore" aria-label="Local snapshot recovery"><label>Import a local JSON snapshot<input type="file" accept=".json,application/json" disabled={!ready||busy||editorOccupied} onChange={e=>{const file=e.currentTarget.files?.[0];e.currentTarget.value="";void readBackup(file);}}/></label>{backup&&<div><p>{backup.count} notes ready to import. Existing IDs cause the whole import to fail; no notes are overwritten. The bundle contains {backup.revisionCount} revision records and {backup.draftCount} saved draft checkpoints. A duplicate draft ID or exceeded checkpoint limit aborts the entire import. Attachment data is not supported.</p><button disabled={busy||editorOccupied} onClick={commitPreview}>Import recovery bundle</button> <button disabled={busy} onClick={cancelPreview}>Cancel</button></div>}</section></>;
}
