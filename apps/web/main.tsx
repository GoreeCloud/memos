import React,{useEffect,useMemo,useRef,useState} from 'react';
import {createRoot} from 'react-dom/client';
import {blank,colors,visible,compareUTC,type Draft,type Memo,type Status} from '../../core/model.ts';
import * as storage from './store.ts';
import {buildLinkIndex,connections,memoReference,relatedMemos} from '../../core/links.ts';
import {MAX_BULK_MEMOS,type BulkAction,type MemoSelection} from '../../core/bulk.ts';
import {checkpointTarget,MAX_DRAFTS,AUTOSAVE_DELAY_MS,type CaptureCheckpoint} from '../../core/capture.ts';
import {runMutation} from '../../core/mutation.ts';
import {useRecovery,RecoverySetPanel,RecoveryPanel} from './recovery-panel.tsx';
import {MemoCard} from './memo-card.tsx';
import {boardGroups,selectVisible,toggleMemoSelection,resolveVisibleSelection} from '../../core/board.ts';
import './style.css';
function App(){
 const [memos,setMemos]=useState<Memo[]>([]),[draft,setDraft]=useState<Draft>(blank),[editing,setEditing]=useState<Memo|null>(null);
 const [query,setQuery]=useState(''),[label,setLabel]=useState(''),[status,setStatus]=useState<Status>('active'),[collapsed,setCollapsed]=useState(false);
 const [selection,setSelection]=useState<MemoSelection[]>([]);
 const [bulkKind,setBulkKind]=useState<BulkAction['kind']>('add-label');
 const [bulkLabel,setBulkLabel]=useState('');
 const [bulkColor,setBulkColor]=useState<Draft['color']>('neutral');
 const [bulkPinned,setBulkPinned]=useState(true);
 const [message,setMessage]=useState('Loading local notes…'),[busy,setBusy]=useState(false),[ready,setReady]=useState(false);
 const titleRef=useRef<HTMLInputElement>(null);
 const captureLock=useRef(false);

 const [checkpoints,setCheckpoints]=useState<CaptureCheckpoint[]>([]);
 const [draftsOpen,setDraftsOpen]=useState(false);
 const autoSession=useRef<{id:string;generation:number;tail:Promise<void>;last?:CaptureCheckpoint}|null>(null);
 const [autoStatus,setAutoStatus]=useState('No unsaved changes');
 const editorOccupied=!!editing||draft.title!==''||draft.body!==''||draft.items.length>0||draft.labels.length>0||draft.color!=='neutral';
 useEffect(()=>{
  if(!ready||busy||captureLock.current||(!editorOccupied&&!autoSession.current))return;
  const session=autoSession.current??{id:crypto.randomUUID(),generation:0,tail:Promise.resolve(),last:undefined};
  autoSession.current=session;
  const target=editing?{id:editing.id,revision:editing.revision}:null;
  let cancelled=false;
  setAutoStatus('Draft changes pending…');
  const timer=window.setTimeout(()=>{
   session.tail=session.tail.then(async()=>{
    if(cancelled||captureLock.current||autoSession.current!==session)return;
    try{
     const record=await storage.saveAutomaticDraft(draft,target,session.id,session.generation);
     session.generation=record.generation!;session.last=record;
     setCheckpoints(previous=>[record,...previous.filter(x=>x.id!==record.id)].sort((a,b)=>compareUTC(b.createdAt,a.createdAt)||a.id.localeCompare(b.id)));
     if(!cancelled&&autoSession.current===session)setAutoStatus('Draft saved locally');
    }catch(e){
     if(!cancelled&&autoSession.current===session)setAutoStatus('Draft not saved: '+String(e));
    }
   });
  },AUTOSAVE_DELAY_MS);
  return ()=>{cancelled=true;window.clearTimeout(timer);};
 },[draft,editing,editorOccupied,ready,busy]);
 const connectionsRef=useRef<HTMLElement>(null);
 const [linkedId,setLinkedId]=useState('');
 const graph=useMemo(()=>buildLinkIndex(memos),[memos]);
 const selected=graph.visible.get(linkedId);
 const linked=useMemo(()=>connections(graph,linkedId),[graph,linkedId]);
 const suggestions=useMemo(()=>relatedMemos(graph,linkedId),[graph,linkedId]);
 const linkChoices=useMemo(()=>Array.from(graph.visible.values()).sort((a,b)=>a.title.localeCompare(b.title)||a.id.localeCompare(b.id)),[graph]);
 useEffect(()=>{if(linkedId)connectionsRef.current?.focus();},[linkedId]);
 const [versions,setVersions]=useState<{id:string;rows:Memo[]}|null>(null);
 const historyRequest=useRef(0);
 async function refresh(){setMemos(await storage.all());}
 useEffect(()=>{refresh().then(()=>{setReady(true);setMessage('Local development preview — synthetic notes only.');}).catch(e=>setMessage(String(e)));},[]);
 const rows=useMemo(()=>visible(memos,query,status,label),[memos,query,status,label]);
 const groups=useMemo(()=>boardGroups(rows,status,collapsed),[rows,status,collapsed]);
 const selectedIds=useMemo(()=>new Set(selection.map(x=>x.id)),[selection]);
 const labels=useMemo(()=>[...new Set(memos.filter(m=>m.status===status).flatMap(m=>m.labels))].sort(),[memos,status]);
 async function action(fn:()=>Promise<void>,success:string){
  if(captureLock.current||busy||!ready)return false;
  captureLock.current=true;setBusy(true);
  try{
   const result=await runMutation(fn,refresh);
   if(!result.committed){setMessage(String(result.error));return false;}
   setMessage(result.refresh==='ok'?success:success+' Refresh failed; reload the view before further changes.');
   if(result.refresh==='failed')setReady(false);
   return true;
  }finally{captureLock.current=false;setBusy(false);}
 }
 function toggleSelection(m:Memo){
  if(!ready||busy||captureLock.current||editing)return;
  setSelection(previous=>toggleMemoSelection(previous,m));
 }
 async function performBulk(){
  if(captureLock.current||busy||!ready||editing)return;
  let targets:MemoSelection[];
  try{targets=resolveVisibleSelection(selection,groups.visible);}catch(e){setSelection([]);setMessage(String(e));return;}
  const operation:BulkAction=bulkKind==='add-label'||bulkKind==='remove-label'?{kind:bulkKind,label:bulkLabel}:bulkKind==='color'?{kind:bulkKind,color:bulkColor}:bulkKind==='pin'?{kind:'pin',pinned:bulkPinned}:{kind:bulkKind};
  captureLock.current=true;setBusy(true);
  try{
   const result=await runMutation(()=>storage.bulkUpdate(targets,operation),refresh);
   setSelection([]);historyRequest.current++;setVersions(null);
   if(!result.committed){setMessage(String(result.error));return;}
   setMessage(result.value+' memos updated.'+(result.refresh==='failed'?' Refresh failed; reload the view before further changes.':''));
   if(result.refresh==='failed')setReady(false);
  }finally{captureLock.current=false;setBusy(false);}
 }
 async function refreshDrafts(){setCheckpoints(await storage.listDrafts());}
 const recovery=useRecovery({ready,busy,editorOccupied,selection,captureLock,setBusy,setReady,setMessage,refresh,refreshDrafts});
 const {download,prepareMultipart}=recovery;
 async function showDrafts(){if(draftsOpen){setDraftsOpen(false);return;}try{await refreshDrafts();setDraftsOpen(true);}catch(e){setMessage(String(e));}}
 async function checkpoint(){
  if(captureLock.current||busy||!ready)return;
  captureLock.current=true;setBusy(true);
  try{
   const result=await runMutation(()=>storage.saveDraft(draft,editing?{id:editing.id,revision:editing.revision}:null),refreshDrafts);
   if(!result.committed){setMessage(String(result.error));return;}
   setDraftsOpen(true);
   if(result.refresh==='failed')setCheckpoints(previous=>[result.value,...previous.filter(x=>x.id!==result.value.id)]);
   setMessage(result.refresh==='ok'?'Draft checkpoint saved locally.':'Draft checkpoint saved locally. Draft list refresh failed; reopen saved drafts.');
  }finally{captureLock.current=false;setBusy(false);}
 }
 function resumeCheckpoint(record:CaptureCheckpoint,asNew=false){
  if(editorOccupied||busy){setMessage('Save or clear the current editor first.');return;}
  const target=checkpointTarget(record,memos);
  if(target.kind==='conflict'&&!asNew){setMessage('Original memo changed or is unavailable. Open as new to preserve your text.');return;}
  setEditing(!asNew&&target.kind==='edit'?target.memo:null);
  setDraft({...record.draft,labels:[...record.draft.labels],items:record.draft.items.map(i=>({...i}))});
  setMessage('Draft loaded. The saved checkpoint remains available.');titleRef.current?.focus();
 }
 async function removeCheckpoint(record:CaptureCheckpoint){
  if(captureLock.current||busy||record.id===autoSession.current?.id||!window.confirm('Remove this saved draft checkpoint? Saved memos are unaffected.'))return;
  captureLock.current=true;setBusy(true);
  try{
   const result=await runMutation(()=>storage.removeDraft(record),refreshDrafts);
   if(!result.committed){setMessage(String(result.error));return;}
   if(result.refresh==='failed')setCheckpoints(previous=>previous.filter(x=>x.id!==record.id));
   setMessage(result.refresh==='ok'?'Draft checkpoint removed.':'Draft checkpoint removed. Draft list refresh failed; reopen saved drafts.');
  }finally{captureLock.current=false;setBusy(false);}
 }
 function reset(){autoSession.current=null;setAutoStatus('No unsaved changes');setEditing(null);setDraft(blank());}
 async function save(e:React.FormEvent){
  e.preventDefault();const session=autoSession.current;
  const snapshot=structuredClone(draft),target=editing?{id:editing.id,revision:editing.revision}:null;
  if(await action(async()=>{
   // The synchronous operation lock prevents any queued autosave from starting.
   await session?.tail;
   const result=await storage.commitCapture(snapshot,target,session?.last);
   if(result.retiredDraftId)setCheckpoints(previous=>previous.filter(x=>x.id!==result.retiredDraftId));
  },'Saved to browser storage.'))reset();
 }
 function edit(m:Memo){setEditing(m);setDraft({title:m.title,body:m.body,labels:[...m.labels],items:m.items.map(i=>({...i})),color:m.color});titleRef.current?.focus();}
 function insertReference(id:string){if(!id)return;try{const reference=memoReference(id);setDraft(previous=>{const next=previous.body+(previous.body?'\n':'')+reference;return next.length<=100000?{...previous,body:next}:previous;});if(draft.body.length+reference.length+(draft.body?1:0)>100000)setMessage('Memo length limit reached.');}catch(e){setMessage(String(e));}}
 async function toggleHistory(m:Memo){
  if(!ready||busy||captureLock.current)return;
  const request=++historyRequest.current;
  if(versions?.id===m.id){setVersions(null);return;}
  try{const rows=await storage.history(m.id);if(request===historyRequest.current)setVersions({id:m.id,rows});}
  catch(e){if(request===historyRequest.current)setMessage(String(e));}
 }
 async function exportSelection(){
  if(!ready||busy||captureLock.current)return;
  try{resolveVisibleSelection(selection,groups.visible);}catch(e){setSelection([]);setMessage(String(e));return;}
  await download('selected');
 }
 function card(m:Memo){
  return <MemoCard key={m.id} memo={m} selected={selectedIds.has(m.id)} selectionFull={selection.length>=MAX_BULK_MEMOS} ready={ready} busy={busy} editorOccupied={editorOccupied} editing={!!editing} linkedId={linkedId} versions={versions} toggleSelection={toggleSelection} onPatch={(memo,patch,notice)=>action(()=>storage.update(memo,patch),notice)} onEdit={edit} onConnect={setLinkedId} onHistory={toggleHistory} onRestoreRevision={async(memo,revision)=>{if(await action(()=>storage.restoreRevision(memo,revision),"Revision restored as a new version.")){historyRequest.current++;setVersions(null);}}}/>;
 }
 return <main><header className="toolbar"><div><h1>GoreeCloud Memos</h1><small>Capture everything. Remember effortlessly.</small></div><button disabled={!ready||busy} onClick={()=>void download()}>Export recovery bundle</button><button disabled={!ready||busy} onClick={()=>void download('drafts')}>Export saved drafts</button><button disabled={!ready||busy} onClick={prepareMultipart}>Prepare multipart backup</button></header><RecoverySetPanel recovery={recovery} ready={ready} busy={busy} editorOccupied={editorOccupied}/><p role="status" className="notice">{message}</p><RecoveryPanel recovery={recovery} ready={ready} busy={busy} editorOccupied={editorOccupied}/><form className="capture" onSubmit={save} onKeyDown={e=>{if((e.ctrlKey||e.metaKey)&&e.key==='Enter'){e.preventDefault();void save(e);}}}><fieldset disabled={!ready||busy}><h2>{editing?'Edit memo':'Quick capture'}</h2><p role="status" className="autosave-status">{autoStatus}</p><label>Title<input ref={titleRef} maxLength={240} value={draft.title} onChange={e=>setDraft({...draft,title:e.target.value})}/></label><label>Memo<textarea maxLength={100000} placeholder="Capture a thought…" value={draft.body} onChange={e=>setDraft({...draft,body:e.target.value})}/></label>{draft.items.map((i,index)=><div className="edit-item" key={i.id}><label>Item {index+1}<input maxLength={1000} value={i.text} onChange={e=>setDraft({...draft,items:draft.items.map(x=>x.id===i.id?{...x,text:e.target.value}:x)})}/></label><button type="button" onClick={()=>setDraft({...draft,items:draft.items.filter(x=>x.id!==i.id)})}>Remove</button></div>)}<div className="tools"><label>Reference another memo<select value="" disabled={busy||!ready} onChange={e=>insertReference(e.target.value)}><option value="">Choose memo</option>{linkChoices.filter(m=>m.id!==editing?.id).map(m=><option key={m.id} value={m.id}>{m.title||"Untitled memo"} · {m.id.slice(0,8)}</option>)}</select></label><button type="button" disabled={draft.items.length>=300} onClick={()=>setDraft({...draft,items:[...draft.items,{id:crypto.randomUUID(),text:'',done:false}]})}>Add checklist item</button><label>Labels (comma-separated)<input value={draft.labels.join(',')} onChange={e=>setDraft({...draft,labels:e.target.value.split(',')})}/></label><label>Color<select value={draft.color} onChange={e=>setDraft({...draft,color:e.target.value as Draft['color']})}>{colors.map(c=><option key={c}>{c}</option>)}</select></label><button type="submit" disabled={!ready||busy}>{editing?'Save changes':'Save memo'}</button><button type="button" disabled={!editorOccupied||busy} onClick={checkpoint}>Save draft checkpoint</button>{editorOccupied&&<button type="button" onClick={()=>{if(window.confirm('Clear the editor? Saved draft checkpoints are retained.'))reset();}}>Clear editor</button>}</div></fieldset></form><section className="drafts" aria-label="Saved draft checkpoints"><button disabled={!ready||busy} aria-expanded={draftsOpen} onClick={showDrafts}>{draftsOpen?'Hide saved drafts':'Show saved drafts'}</button>{draftsOpen&&<><p>{checkpoints.length} of {MAX_DRAFTS} saved checkpoints. Saved drafts are included in recovery bundles. Pending editor changes are not included until a checkpoint commits. Automatic checkpoints update after a short typing pause. Successful saves retire their matching checkpoint; manual and conflicting checkpoints remain.</p>{checkpoints.map(record=><div key={record.id} className="revision"><p><strong>{record.draft.title||'Untitled draft'}</strong> · {record.createdAt}</p><p>{record.automatic?'Automatic · ':''}{record.target?'Edit checkpoint':'New memo checkpoint'}</p><button disabled={busy||editorOccupied||checkpointTarget(record,memos).kind==='conflict'} onClick={()=>resumeCheckpoint(record)}>Resume draft</button>{record.target&&<button disabled={busy||editorOccupied} onClick={()=>resumeCheckpoint(record,true)}>Open as new memo</button>}<button disabled={busy||record.id===autoSession.current?.id} onClick={()=>removeCheckpoint(record)}>Remove checkpoint</button></div>)}</>}</section>{linkedId&&<section ref={connectionsRef} tabIndex={-1} className="connections" aria-label="Memo connections"><header><h2>MemoLinks · {selected?.title||"Memo unavailable"}</h2><button onClick={()=>setLinkedId("")}>Close connections</button></header>{selected?<><p className="body">{selected.body}</p><h3>References ({linked.outgoing.length})</h3>{linked.outgoing.map(m=><button key={m.id} onClick={()=>setLinkedId(m.id)}>{m.title||"Untitled memo"}</button>)}{linked.outgoing.length===0&&<p>No available references.</p>}{linked.unavailable>0&&<p>{linked.unavailable} unavailable references.</p>}<h3>Backlinks ({linked.incoming.length})</h3>{linked.incoming.map(m=><button key={m.id} onClick={()=>setLinkedId(m.id)}>{m.title||"Untitled memo"}</button>)}{linked.incoming.length===0&&<p>No backlinks.</p>}<h3>Related memos</h3>{suggestions.map(({memo,sharedLabels})=><div key={memo.id}><button onClick={()=>setLinkedId(memo.id)}>{memo.title||"Untitled memo"}</button> <small>Shared labels: {sharedLabels.join(", ")}</small></div>)}{suggestions.length===0&&<p>No unlinked memos with matching labels.</p>}</>:<p>This memo is no longer available.</p>}</section>}<nav aria-label="Memo views">{(['active','archived','trashed'] as Status[]).map(s=><button key={s} aria-pressed={status===s} onClick={()=>{setStatus(s);setLabel('');setSelection([]);}}>{s==='active'?'Home':s==='archived'?'Archive':'Trash'}</button>)}</nav><section className="filter"><label>Search<input type="search" value={query} onChange={e=>{setQuery(e.target.value);setSelection([]);}}/></label><label>Label<select value={label} onChange={e=>{setLabel(e.target.value);setSelection([]);}}><option value="">All labels</option>{labels.map(l=><option key={l}>{l}</option>)}</select></label></section><section className="bulk" aria-label="Bulk memo actions"><button disabled={!ready||busy||!!editing||groups.visible.length===0} onClick={()=>setSelection(selectVisible(groups.visible))}>Select visible (up to {MAX_BULK_MEMOS})</button>{selection.length>0&&<><span>{selection.length} selected</span><label>Action<select value={bulkKind} onChange={e=>setBulkKind(e.target.value as BulkAction['kind'])}><option value="add-label">Add label</option><option value="remove-label">Remove label</option><option value="color">Change color</option><option value="pin">Pin or unpin</option><option value="archive">Archive</option><option value="restore">Restore</option><option value="trash">Move to trash</option></select></label>{(bulkKind==='add-label'||bulkKind==='remove-label')&&<label>Label<input maxLength={80} value={bulkLabel} onChange={e=>setBulkLabel(e.target.value)}/></label>}{bulkKind==='color'&&<label>Color<select value={bulkColor} onChange={e=>setBulkColor(e.target.value as Draft['color'])}>{colors.map(c=><option key={c}>{c}</option>)}</select></label>}{bulkKind==='pin'&&<label className="check"><input type="checkbox" checked={bulkPinned} onChange={e=>setBulkPinned(e.target.checked)}/>Pinned</label>}<button disabled={busy||!!editing||!ready} onClick={performBulk}>Apply to {selection.length} selected</button><button disabled={busy||!ready} onClick={()=>void exportSelection()}>Export selected notes and history</button><button disabled={busy} onClick={()=>setSelection([])}>Clear selection</button></>}</section>{groups.pinned.length>0&&<section><h2><button aria-expanded={!collapsed} onClick={()=>{setCollapsed(!collapsed);setSelection([]);}}>Pinned memos ({groups.pinned.length}) {collapsed?'▸':'▾'}</button></h2>{!collapsed&&<div className="masonry">{groups.pinned.map(card)}</div>}</section>}<section><h2>{status==='active'?'All memos':status==='archived'?'Archived memos':'Trash'}</h2><div className="masonry">{groups.regular.map(card)}</div>{rows.length===0&&<p>No matching memos.</p>}</section></main>;
}
createRoot(document.getElementById('root')!).render(<App/>);
