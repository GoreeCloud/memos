import {create,revise,compareUTC,type Draft,type Memo} from '../../core/model.ts';
import {applyBulk,validateSelection,type BulkAction,type MemoSelection} from '../../core/bulk.ts';
import {makeCheckpoint,nextAutomaticCheckpoint,MAX_DRAFTS,type CaptureCheckpoint,type DraftTarget} from '../../core/capture.ts';
import {changeLabels,relabel,undoLabels,type LabelUndo} from '../../core/labels.ts';
import type {MemoChanges} from '../../core/collection.ts';
import {referenceIds} from '../../core/links.ts';
import {decryptRecoverySet} from '../../core/encrypted-set.ts';
import {verifyRecoverySet,type RecoveryFile} from '../../core/recovery-set.ts';
import {createPartitionWriter,type RecoveryPart} from '../../core/partition.ts';
import {MAX_LABEL_LOOKS,createRecoveryWriter,parseRecoveryBundle,recoveryPatch,type RecoveryBundle} from '../../core/recovery.ts';
const PART=2_000;
export const CHANGED='goreecloud-memos-changed';
export function createMemoStore(name='goreecloud-memos-development'){
 // What was written since the app last asked. Nothing has to be read again to show it.
 let changes:MemoChanges={memos:[],removed:[]},everything=false;
 function takeChanges():MemoChanges|null{const taken=everything?null:changes;changes={memos:[],removed:[]};everything=false;return taken;}
 function wrote(memos:readonly Memo[]|null,removed:readonly string[]=[]):void{
  if(!memos)everything=true;else{for(const memo of memos)changes.memos.push(memo);for(const id of removed)changes.removed.push(id);}
  // Other tabs hear about it through storage and read again. Without storage they do so when they come to the front.
  if(typeof window!=='undefined')try{window.localStorage.setItem(CHANGED,crypto.randomUUID());}catch{/* they still refuse to overwrite */}
 }
 let opened:Promise<IDBDatabase>|undefined;
 function database():Promise<IDBDatabase>{
  if(opened)return opened;
  const attempt=new Promise<IDBDatabase>((resolve,reject)=>{
   const request=indexedDB.open(name,4);let blocked=false;
   const clear=()=>{if(opened===attempt)opened=undefined;};
   request.onupgradeneeded=()=>{
    const db=request.result,tx=request.transaction!;
    // A request rejected at the blocked event must not migrate later.
    if(blocked){tx.abort();return;}
    if(!db.objectStoreNames.contains('labelLooks'))db.createObjectStore('labelLooks',{keyPath:'name'});
    const memos=db.objectStoreNames.contains('memos')?tx.objectStore('memos'):db.createObjectStore('memos',{keyPath:'id'});
    if(!db.objectStoreNames.contains('drafts'))db.createObjectStore('drafts',{keyPath:'id'});
    if(!db.objectStoreNames.contains('history')){
     const history=db.createObjectStore('history',{keyPath:['id','revision']});
     history.createIndex('memo','id');
     const cursor=memos.openCursor();cursor.onsuccess=()=>{const c=cursor.result;if(c){history.add(c.value);c.continue();}};
    }
   };
   request.onsuccess=()=>{if(blocked){request.result.close();return;}request.result.onversionchange=()=>{request.result.close();clear();};resolve(request.result);};
   request.onerror=()=>{clear();reject(request.error);};
   request.onblocked=()=>{blocked=true;clear();reject(Error('Storage upgrade blocked by another tab'));};
  });
  opened=attempt;return attempt;
 }
 // Read in parts, so that a draft is kept and the page answers while a large board is read. One transaction sees one state.
 async function all():Promise<Memo[]>{
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction('memos','readonly'),store=tx.objectStore('memos'),memos:Memo[]=[];
   const next=(after?:string)=>{const req=store.getAll(after===undefined?undefined:IDBKeyRange.lowerBound(after,true),PART);req.onsuccess=()=>{const part=req.result as Memo[];for(const memo of part)memos.push(memo);if(part.length===PART)next(part[PART-1].id);};};
   tx.oncomplete=()=>resolve(memos);tx.onabort=()=>reject(tx.error||Error('Read aborted'));next();
  });
 }
 // A few memos by their ids, and the memos they link to, so that links have names from the start.
 async function some(ids:readonly string[]):Promise<{memos:Memo[];linked:Memo[]}>{
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction('memos','readonly'),store=tx.objectStore('memos'),memos:Memo[]=[],linked:Memo[]=[],asked=new Set(ids);
   for(const id of asked){const req=store.get(id);req.onsuccess=()=>{
    const memo=req.result as Memo|undefined;if(!memo)return;memos.push(memo);
    if(memo.body.includes('[[memo:'))for(const to of referenceIds(memo.body))if(!asked.has(to)){asked.add(to);const link=store.get(to);link.onsuccess=()=>{if(link.result)linked.push(link.result as Memo);};}
   };}
   tx.oncomplete=()=>resolve({memos,linked});tx.onabort=()=>reject(tx.error||Error('Read aborted'));
  });
 }
 async function history(id:string):Promise<Memo[]>{
  const db=await database();return new Promise((resolve,reject)=>{const tx=db.transaction('history','readonly');const req=tx.objectStore('history').index('memo').getAll(id);tx.oncomplete=()=>resolve((req.result as Memo[]).sort((a,b)=>b.revision-a.revision));tx.onabort=()=>reject(tx.error||Error('Read aborted'));});
 }
 async function insert(memos:Memo[],historyRows:Memo[]=memos):Promise<void>{
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history'],'readwrite',{durability:'strict'});let failure:unknown;
   tx.oncomplete=()=>{wrote(memos);resolve();};tx.onabort=()=>reject(failure||tx.error||Error('Save aborted'));
   try{for(const m of memos)tx.objectStore('memos').add(m);for(const row of historyRows)tx.objectStore('history').add(row);}catch(e){failure=e;tx.abort();}
  });
 }
 async function add(draft:Draft):Promise<void>{
  return insert([create(draft,crypto.randomUUID(),new Date().toISOString())]);
 }
 async function update(memo:Memo,patch:Parameters<typeof revise>[2]):Promise<void>{
  const target={id:memo.id,revision:memo.revision},patched=structuredClone(patch);
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history'],'readwrite',{durability:'strict'}),store=tx.objectStore('memos');let failure:unknown,next:Memo;
   const req=store.get(target.id);req.onsuccess=()=>{try{
    if(!req.result)throw Error('Memo no longer exists');
    next=revise(req.result,target.revision,patched,new Date().toISOString());store.put(next);tx.objectStore('history').add(next);
   }catch(e){failure=e;tx.abort();}};
   tx.oncomplete=()=>{wrote([next]);resolve();};tx.onabort=()=>reject(failure||tx.error||Error('Save aborted'));
  });
 }
 async function bulkUpdate(selection:MemoSelection[],action:BulkAction):Promise<number>{
  const targets=selection.map(x=>({...x})),operation={...action};
  validateSelection(targets);
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history'],'readwrite',{durability:'strict'}),store=tx.objectStore('memos');
   const now=new Date().toISOString();let failure:unknown;const changed:Memo[]=[];
   tx.oncomplete=()=>{wrote(changed);resolve(changed.length);};
   tx.onabort=()=>reject(failure||tx.error||Error('Bulk operation aborted'));
   for(const target of targets){
    const req=store.get(target.id);
    req.onsuccess=()=>{try{
     const current=req.result as Memo|undefined;
     if(!current)throw Error('Selected memo no longer exists');
     const next=applyBulk(current,target.revision,operation,now);
     if(next!==current){store.put(next);tx.objectStore('history').add(next);changed.push(next);}
    }catch(e){failure=e;tx.abort();}};
   }
  });
 }
 // A label changes on every memo and kept draft in one transaction, so all of them change or none do.
 async function eachLabel(next:(id:string,labels:readonly string[])=>readonly string[]):Promise<LabelUndo>{
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history','drafts'],'readwrite',{durability:'strict'}),memos=tx.objectStore('memos'),drafts=tx.objectStore('drafts');
   let failure:unknown,undo:LabelUndo=[],changed:Memo[]=[];
   tx.oncomplete=()=>{wrote(changed);resolve(undo);};tx.onabort=()=>reject(failure||tx.error||Error('Label change aborted'));
   const readMemos=memos.getAll(),readDrafts=drafts.getAll();
   readDrafts.onsuccess=()=>{try{
    const result=changeLabels(readMemos.result as Memo[],readDrafts.result as CaptureCheckpoint[],next,new Date().toISOString());
    for(const memo of result.memos){memos.put(memo);tx.objectStore('history').add(memo);}
    for(const draft of result.drafts)drafts.put(draft);
    undo=result.undo;changed=result.memos;
   }catch(e){failure=e;tx.abort();}};
  });
 }
 const changeLabel=(from:string,to:string|null)=>eachLabel((_,labels)=>relabel(labels,from,to));
 const restoreLabels=(undo:LabelUndo)=>eachLabel(undoLabels(undo));
 // Permanent removal is limited to memos already in the trash and takes their history with them.
 async function purge(selection:MemoSelection[]):Promise<number>{
  const targets=selection.map(x=>({...x}));
  validateSelection(targets);
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history'],'readwrite',{durability:'strict'}),store=tx.objectStore('memos'),past=tx.objectStore('history');
   let failure:unknown;
   tx.oncomplete=()=>{wrote([],targets.map(target=>target.id));resolve(targets.length);};tx.onabort=()=>reject(failure||tx.error||Error('Permanent deletion aborted'));
   for(const target of targets){
    const req=store.get(target.id);
    req.onsuccess=()=>{try{
     const current=req.result as Memo|undefined;
     if(!current||current.revision!==target.revision)throw Error('Memo changed; reopen the trash before deleting');
     if(current.status!=='trashed')throw Error('Only memos in the trash can be deleted permanently');
     store.delete(target.id);
     const cursor=past.index('memo').openKeyCursor(target.id);
     cursor.onsuccess=()=>{const row=cursor.result;if(row){past.delete(row.primaryKey);row.continue();}};
    }catch(e){failure=e;tx.abort();}};
   }
  });
 }
 async function listDrafts():Promise<CaptureCheckpoint[]>{
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction('drafts','readonly'),req=tx.objectStore('drafts').getAll();
   tx.oncomplete=()=>resolve((req.result as CaptureCheckpoint[]).sort((a,b)=>compareUTC(b.createdAt,a.createdAt)||a.id.localeCompare(b.id)));
   tx.onabort=()=>reject(tx.error||Error('Draft read aborted'));
  });
 }
 async function saveDraft(draft:Draft,target:DraftTarget|null):Promise<CaptureCheckpoint>{
  const record=makeCheckpoint(draft,target,crypto.randomUUID(),new Date().toISOString()),db=await database();
  return new Promise((resolve,reject)=>{
   const tx=db.transaction('drafts','readwrite',{durability:'strict'}),store=tx.objectStore('drafts');let failure:unknown;
   tx.oncomplete=()=>resolve(record);tx.onabort=()=>reject(failure||tx.error||Error('Draft save aborted'));
   const count=store.count();count.onsuccess=()=>{try{
    if(count.result>=MAX_DRAFTS)throw Error('Draft checkpoint limit reached; remove a checkpoint first');
    store.add(record);
   }catch(e){failure=e;tx.abort();}};
  });
 }
 async function saveAutomaticDraft(draft:Draft,target:DraftTarget|null,id:string,expected:number):Promise<CaptureCheckpoint>{
  const candidate=makeCheckpoint(draft,target,id,new Date().toISOString()),db=await database();
  return new Promise((resolve,reject)=>{
   const tx=db.transaction('drafts','readwrite',{durability:'strict'}),store=tx.objectStore('drafts');
   let failure:unknown,record:CaptureCheckpoint;
   tx.oncomplete=()=>resolve(record);tx.onabort=()=>reject(failure||tx.error||Error('Autosave aborted'));
   const request=store.get(id);request.onsuccess=()=>{try{
    const current=request.result as CaptureCheckpoint|undefined;
    record=nextAutomaticCheckpoint(candidate.draft,candidate.target,id,candidate.createdAt,expected,current);
    if(current){store.put(record);return;}
    const count=store.count();count.onsuccess=()=>{try{
     if(count.result>=MAX_DRAFTS)throw Error('Draft checkpoint limit reached; remove a checkpoint first');
     store.add(record);
    }catch(e){failure=e;tx.abort();}};
   }catch(e){failure=e;tx.abort();}};
  });
 }
 // Commit the editor and retire only its exact, superseded automatic checkpoint.
 async function commitCapture(draft:Draft,target:DraftTarget|null,reviewed?:CaptureCheckpoint):Promise<{memo:Memo;retiredDraftId?:string}>{
  const now=new Date().toISOString(),candidate=makeCheckpoint(draft,target,crypto.randomUUID(),now);
  const expected=reviewed?structuredClone(reviewed):undefined;
  const db=await database();
  return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history','drafts'],'readwrite',{durability:'strict'});
   const memos=tx.objectStore('memos'),historyStore=tx.objectStore('history'),drafts=tx.objectStore('drafts');
   let failure:unknown,result:{memo:Memo;retiredDraftId?:string};
   tx.oncomplete=()=>{wrote([result.memo]);resolve(result);};tx.onabort=()=>reject(failure||tx.error||Error('Capture commit aborted'));
   function commit(memo:Memo){
    result={memo};
    if(candidate.target)memos.put(memo);else memos.add(memo);
    historyStore.add(memo);
    if(expected?.automatic!==true||!Number.isSafeInteger(expected.generation)||JSON.stringify(expected.target)!==JSON.stringify(candidate.target))return;
    const req=drafts.get(expected.id);
    req.onsuccess=()=>{try{
     const current=req.result as CaptureCheckpoint|undefined;
     if(current&&JSON.stringify(current)===JSON.stringify(expected)){
      drafts.delete(expected.id);result.retiredDraftId=expected.id;
     }
    }catch(e){failure=e;tx.abort();}};
   }
   if(candidate.target){
    const base=candidate.target,request=memos.get(base.id);
    request.onsuccess=()=>{try{
     if(!request.result)throw Error('Memo no longer exists');
     commit(revise(request.result,base.revision,candidate.draft,now));
    }catch(e){failure=e;tx.abort();}};
   }else{try{commit(create(candidate.draft,candidate.id,now));}catch(e){failure=e;tx.abort();}}
  });
 }
 async function removeDraft(reviewed:CaptureCheckpoint):Promise<void>{
  const expected=structuredClone(reviewed),db=await database();
  return new Promise((resolve,reject)=>{
   const tx=db.transaction('drafts','readwrite',{durability:'strict'}),store=tx.objectStore('drafts');
   let failure:unknown;
   tx.oncomplete=()=>resolve();tx.onabort=()=>reject(failure||tx.error||Error('Draft removal aborted'));
   const request=store.get(expected.id);
   request.onsuccess=()=>{try{
    const current=request.result as CaptureCheckpoint|undefined;
    if(!current||JSON.stringify(current)!==JSON.stringify(expected))throw Error('Draft checkpoint changed or was removed; reopen saved drafts');
    store.delete(expected.id);
   }catch(e){failure=e;tx.abort();}};
  });
 }
 async function restoreRevision(memo:Memo,revision:number):Promise<void>{
  const versions=await history(memo.id),snapshot=versions.find(v=>v.revision===revision);
  if(!snapshot||revision>=memo.revision)throw Error('Previous revision not found');
  return update(memo,recoveryPatch(snapshot));
 }
 // Snapshot import is all-or-nothing and never replaces an existing ID.
 async function restoreBackup(source:string):Promise<void>{return restoreBundle(parseRecoveryBundle(source));}
 async function restoreRecoverySet(manifest:string,files:readonly RecoveryFile[]):Promise<void>{return restoreBundle(await verifyRecoverySet(manifest,files));}
 async function restoreEncryptedSet(files:readonly {name:string;data:Uint8Array}[],passphrase:string):Promise<void>{return restoreBundle(await decryptRecoverySet(files,passphrase));}
 async function restoreBundle(bundle:RecoveryBundle):Promise<void>{
  const db=await database();return new Promise((resolve,reject)=>{
   const tx=db.transaction(['memos','history','drafts','labelLooks'],'readwrite',{durability:'strict'});
   const draftStore=tx.objectStore('drafts');let failure:unknown;
   tx.oncomplete=()=>{wrote(null);resolve();};tx.onabort=()=>reject(failure||tx.error||Error('Recovery import aborted'));
   // Check capacity inside this same transaction. Existing local colors win.
   const looks=tx.objectStore('labelLooks');
   if(bundle.labels?.length){
    const keys=looks.getAllKeys(undefined,MAX_LABEL_LOOKS+1);
    keys.onsuccess=()=>{try{
     const existing=new Set(keys.result);
     const additions=bundle.labels!.filter(row=>!existing.has(row.name));
     if(existing.size+additions.length>MAX_LABEL_LOOKS)throw Error('Too many label appearances');
     for(const look of additions)looks.add(look);
    }catch(e){failure=e;tx.abort();}};
   }
   const count=draftStore.count();count.onsuccess=()=>{try{
    const drafts=bundle.drafts??[];
    if(count.result+drafts.length>MAX_DRAFTS)throw Error('Recovery exceeds local draft checkpoint limit');
    for(const m of bundle.memos)tx.objectStore('memos').add(m);
    for(const h of bundle.history)tx.objectStore('history').add(h);
    for(const draft of drafts)draftStore.add(draft);
   }catch(e){failure=e;tx.abort();}};
  });
 }
 type ExportScope={kind:'all'}|{kind:'selected';targets:MemoSelection[]}|{kind:'drafts'};
 async function exportRecovery(scope:ExportScope):Promise<string>{
  const db=await database();return new Promise((resolve,reject)=>{
   const writer=createRecoveryWriter(),tx=db.transaction(['memos','history','drafts','labelLooks'],'readonly');
   let failure:unknown,failed=false;
   tx.oncomplete=()=>{try{resolve(writer.finish());}catch(e){reject(e);}};
   tx.onabort=()=>reject(failure||tx.error||Error('Snapshot read aborted'));
   function abort(error:unknown){if(!failed){failed=true;failure=error;tx.abort();}}
   const seen=new Set<string>();
   function includeLooks(names:string[]){
    if(scope.kind==='all')return;
    for(const name of names){
     if(seen.has(name))continue;
     seen.add(name);
     const req=tx.objectStore('labelLooks').get(name);
     req.onsuccess=()=>{if(!failed&&req.result)try{writer.append('labels',req.result);}catch(e){abort(e);}};
    }
   }
   function appendCursor(section:'memos'|'history'|'drafts'|'labels',request:IDBRequest<IDBCursorWithValue|null>){
    request.onsuccess=()=>{if(failed)return;try{
     const cursor=request.result;if(!cursor)return;
     if(section==='drafts')includeLooks(cursor.value.draft.labels);
     if(section==='history')includeLooks(cursor.value.labels);
     writer.append(section,cursor.value);cursor.continue();
    }catch(e){abort(e);}};
   }
   if(scope.kind==='all'){
    appendCursor('labels',tx.objectStore('labelLooks').openCursor());
    for(const section of ['memos','history','drafts'] as const)appendCursor(section,tx.objectStore(section).openCursor());
   }else if(scope.kind==='drafts'){
    appendCursor('drafts',tx.objectStore('drafts').openCursor());
   }else{
    const memos=tx.objectStore('memos'),historyIndex=tx.objectStore('history').index('memo');
    for(const target of scope.targets){
     const request=memos.get(target.id);
     request.onsuccess=()=>{if(failed)return;try{
      const memo=request.result as Memo|undefined;
      if(!memo||memo.revision!==target.revision)throw Error('Selected memo changed or is unavailable; refresh selection before exporting');
      writer.append('memos',memo);
      appendCursor('history',historyIndex.openCursor(target.id));
     }catch(e){abort(e);}};
    }
   }
  });
 }
 async function exportBackup():Promise<string>{return exportRecovery({kind:'all'});}
 async function exportSelectedBackup(selection:MemoSelection[]):Promise<string>{
  const targets=selection.map(x=>({id:x.id,revision:x.revision}));validateSelection(targets);
  return exportRecovery({kind:'selected',targets});
 }
 async function exportDraftBackup():Promise<string>{return exportRecovery({kind:'drafts'});}
 async function exportPartitionedBackup():Promise<RecoveryPart[]>{
  const db=await database();return new Promise((resolve,reject)=>{
   const writer=createPartitionWriter(),tx=db.transaction(['memos','history','drafts','labelLooks'],'readonly');
   let failure:unknown,failed=false,historyCount=0,visited=0;
   function abort(error:unknown){if(!failed){failed=true;failure=error;tx.abort();}}
   tx.onabort=()=>reject(failure||tx.error||Error('Multipart recovery read aborted'));
   tx.oncomplete=()=>{try{
    if(visited!==historyCount)throw Error('Recovery contains orphaned history');
    resolve(writer.finish());
   }catch(e){reject(e);}};
   const history=tx.objectStore('history'),countRequest=history.count();
   countRequest.onsuccess=()=>{historyCount=countRequest.result;};
   const memos=tx.objectStore('memos').openCursor();
   memos.onsuccess=()=>{if(failed)return;try{
    const cursor=memos.result;
    if(!cursor){
     const looks=tx.objectStore('labelLooks').openCursor(),metadata=createRecoveryWriter();
     looks.onsuccess=()=>{if(failed)return;try{
      const row=looks.result;
      if(row){metadata.append('labels',row.value);row.continue();}
      else writer.appendGroup(metadata.finish());
     }catch(e){abort(e);}};
     const group=createRecoveryWriter(),request=tx.objectStore('drafts').openCursor();
     request.onsuccess=()=>{if(failed)return;try{
      const draft=request.result;
      if(draft){group.append('drafts',draft.value);draft.continue();}
      else writer.appendGroup(group.finish());
     }catch(e){abort(e);}};
     return;
    }
    const group=createRecoveryWriter(),memo=cursor.value as Memo;
    group.append('memos',memo);
    const request=history.index('memo').openCursor(memo.id);
    request.onsuccess=()=>{if(failed)return;try{
     const revision=request.result;
     if(revision){group.append('history',revision.value);visited++;revision.continue();}
     else{writer.appendGroup(group.finish());cursor.continue();}
    }catch(e){abort(e);}};
   }catch(e){abort(e);}};
  });
 }
 async function close(){if(opened){const db=await opened;db.close();opened=undefined;}}
 return {all,some,takeChanges,history,add,update,restoreRevision,restoreBackup,restoreRecoverySet,restoreEncryptedSet,exportBackup,exportSelectedBackup,exportDraftBackup,exportPartitionedBackup,bulkUpdate,changeLabel,restoreLabels,purge,listDrafts,saveDraft,saveAutomaticDraft,commitCapture,removeDraft,close};
}
const instance=createMemoStore();
export const {all,some,takeChanges,history,add,update,restoreRevision,restoreBackup,restoreRecoverySet,restoreEncryptedSet,exportBackup,exportSelectedBackup,exportDraftBackup,exportPartitionedBackup,bulkUpdate,changeLabel,restoreLabels,purge,listDrafts,saveDraft,saveAutomaticDraft,commitCapture,removeDraft}=instance;
