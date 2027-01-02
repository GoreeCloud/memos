import {useCallback,useDeferredValue,useEffect,useMemo,useRef,useState} from 'react';
import {compareUTC,searchText,visible,type Color,type Memo,type Status} from '../../core/model.ts';
import {boardGroups,resolveVisibleSelection,selectVisible,toggleMemoSelection} from '../../core/board.ts';
import {MAX_BULK_MEMOS,type BulkAction,type MemoSelection} from '../../core/bulk.ts';
import {checkpointTarget,type CaptureCheckpoint} from '../../core/capture.ts';
import {itemsToLines,orderItems} from '../../core/checklist.ts';
import {buildLinkIndex} from '../../core/links.ts';
import {plainNames} from '../../core/names.ts';
import type {TipId} from '../../core/guide.ts';
import type {LabelUndo} from '../../core/labels.ts';
import {applyChanges,firstIds,readFirstIds,reconcile,sortMemos,Tally,type MemoChanges} from '../../core/collection.ts';
import {runMutation} from '../../core/mutation.ts';
import {minimumTileFor,previewLines,readPreferences,type Preferences} from '../../core/preferences.ts';
import * as storage from './store.ts';
import * as analytics from './analytics.ts';
import {AnalyticsPage} from './analytics-page.tsx';
import {BoardArt} from './art.tsx';
import {Confirm,Dialog} from './dialog.tsx';
import {Editor,emptyStart,type EditorStart} from './editor.tsx';
import {ExportDialog,exportMemos,type ExportKind,type ExportScope} from './export-dialog.tsx';
import {LabelDialog} from './label-dialog.tsx';
import {Icon,type IconName} from './icons.tsx';
import {MasonryBoard} from './masonry-board.tsx';
import {isShortThought,MemoTile,nameOf,type TileActions} from './memo-tile.tsx';
import {paper,Recent,Swatches} from './colors.tsx';
import {remember,sameColor} from '../../core/palette.ts';
import {ContextMenu,type MenuItem,type MenuState} from './menu.tsx';
import {useRecovery} from './recovery-panel.tsx';
import {Highlight,RichText} from './rich-text.tsx';
import {openNewVersion,useOffline} from './offline.ts';
import {Settings,shortcuts} from './settings.tsx';
import {press,Tip,type Guide} from './tip.tsx';
import {Welcome} from './welcome.tsx';

type Route={view:Status|'settings';label:string;page?:'analytics'};
type Toast={text:string;undo?:()=>void;id:number};
type Question={title:string;body:string;action:string;danger?:boolean;run:()=>void};
const PREFERENCES='goreecloud-memos-preferences';
// Ids only, never a title or a text.
const FIRST='goreecloud-memos-first';
const load=()=>{try{return readPreferences(localStorage.getItem(PREFERENCES));}catch{return readPreferences(null);}};
const text=(error:unknown)=>error instanceof Error?error.message:String(error);

function readRoute():Route{
 const [view='',label='']=location.hash.replace(/^#\/?/,'').split('/');
 if(view==='label'){try{return {view:'active',label:decodeURIComponent(label)};}catch{return {view:'active',label:''};}}
 if(view==='settings'&&label==='analytics')return {view:'settings',label:'',page:'analytics'};
 return {view:view==='archive'?'archived':view==='trash'?'trashed':view==='settings'?'settings':'active',label:''};
}
const canHearOthers=()=>{try{return !!window.localStorage;}catch{return false;}};
const go=(path:string)=>{location.hash='#/'+path;};

function estimate(memo:Memo,width:number,lines:number|null):number{
 const perLine=Math.max(12,(width-36)/7.4);
 if(isShortThought(memo))return 88+Math.ceil(memo.body.length/(perLine*.68))*29;
 const body=memo.body?memo.body.split('\n').reduce((sum,line)=>sum+Math.max(1,Math.ceil(line.length/perLine)),0):0;
 const items=lines===null?memo.items.length:Math.min(memo.items.length,Math.max(9,lines-3));
 return 72+(memo.title?Math.ceil(memo.title.length/(perLine*.85))*24+6:0)+(lines===null?body:Math.min(body,lines))*22+items*30+(memo.labels.length?34:0);
}

export function App(){
 const [memos,setMemos]=useState<readonly Memo[]>([]),[drafts,setDrafts]=useState<CaptureCheckpoint[]>([]);
 const [phase,setPhase]=useState<'loading'|'ready'|'failed'>('loading'),[failure,setFailure]=useState(''),[busy,setBusy]=useState(false),[first,setFirst]=useState(false);
 const [route,setRoute]=useState<Route>(readRoute),[query,setQuery]=useState(''),[collapsed,setCollapsed]=useState(false);
 const [selection,setSelection]=useState<MemoSelection[]>([]),[editor,setEditor]=useState<{start:EditorStart;key:number}|null>(null),[reading,setReading]=useState<Memo|null>(null);
 const [menu,setMenu]=useState<MenuState|null>(null),[toast,setToast]=useState<Toast|null>(null),[question,setQuestion]=useState<Question|null>(null),[help,setHelp]=useState(false);
 const [naming,setNaming]=useState<string|null>(null),[exporting,setExporting]=useState<ExportScope|null>(null);
 const {newVersion}=useOffline();
 const [preferences,setPreferences]=useState<Preferences>(load),[welcome,setWelcome]=useState(()=>!preferences.welcomed);
 const lock=useRef(false),queue=useRef<Promise<unknown>>(Promise.resolve()),search=useRef<HTMLInputElement>(null),latest=useRef(memos),counter=useRef(0),stale=useRef(false),reads=useRef(new Set<MemoChanges[]>()),restarts=useRef(0),began=useRef(0),due=useRef<number|null>(null),typed=useRef<number|null>(null),wasOn=useRef<Route['page']>(undefined);
 latest.current=memos;
 // The first screen can be there before the whole board has been read. It is only for the plain board: a search, a label or a count needs all memos.
 const ready=phase==='ready',usable=ready||first&&phase==='loading',status:Status=route.view==='settings'?'active':route.view;

 const notify=useCallback((message:string,undo?:()=>void)=>setToast({text:message,undo,id:++counter.current}),[]);
 useEffect(()=>{if(!toast)return;const id=window.setTimeout(()=>setToast(null),toast.undo?9_000:6_000);return ()=>window.clearTimeout(id);},[toast]);
 const change=useCallback((patch:Partial<Preferences>)=>setPreferences(old=>{
  const next={...old,...patch};try{localStorage.setItem(PREFERENCES,JSON.stringify(next));}catch{/* the choice still applies until the page closes */}
  return next;
 }),[]);

 const byId=useRef(new Map<string,Memo>()),tally=useRef(new Tally());
 // Tips: one at a time, only for what this person has not done yet, and quiet for a while after each.
 const [quiet,setQuiet]=useState(false),kept=useRef(preferences),later=useRef(false);kept.current=preferences;
 const guide=useMemo<Guide>(()=>({
  open:id=>!quiet&&!welcome&&!preferences.tipsOff&&!preferences.tipsDone.includes(id),
  done:(id:TipId)=>{const {tipsDone,tipsOff}=kept.current;if(tipsDone.includes(id))return;change({tipsDone:[...tipsDone,id]});if(!tipsOff){setQuiet(true);setTimeout(()=>{if(!later.current)setQuiet(false);},30_000);}},
  later:()=>{later.current=true;setQuiet(true);},off:()=>change({tipsOff:true}),
 }),[quiet,welcome,preferences.tipsOff,preferences.tipsDone,change]);
 const show=useCallback((rows:readonly Memo[]|null,given?:MemoChanges)=>{
  // A version that is older than the one on the board never comes back.
  const changes=given&&{...given,memos:given.memos.filter(memo=>(byId.current.get(memo.id)?.revision??0)<=memo.revision)};
  const next=rows??applyChanges(latest.current,changes!,byId.current);
  if(changes){
   const put=(id:string,memo?:Memo)=>{const old=byId.current.get(id);if(old)tally.current.count(old,-1);if(memo){tally.current.count(memo,1);byId.current.set(id,memo);}else byId.current.delete(id);};
   for(const memo of changes.memos)put(memo.id,memo);for(const id of changes.removed)put(id);
  }else{byId.current=new Map(next.map(memo=>[memo.id,memo]));tally.current=new Tally(next);}
  latest.current=next;setMemos(next);
 },[]);
 const refresh=useCallback(async()=>{stale.current=false;
  for(;;){
   // What is saved while this reads is collected, because what was read may be older.
   const since:MemoChanges[]=[],at=restarts.current;reads.current.add(since);
   let rows:Memo[];try{rows=await storage.all();}finally{reads.current.delete(since);}
   // A backup was restored in the meantime, so everything is read again.
   if(at!==restarts.current)continue;
   const during=storage.takeChanges();if(during)analytics.sawChanges(during.memos,byId.current);show(reconcile(latest.current,rows));for(const changes of since)show(null,changes);
   if(during){show(null,during);return;}
  }
 },[show]);
 // After a change only the memos it touched are shown anew. A restored backup is read in full.
 // Taking something back is not counted as using a feature.
 const settle=useCallback(async(counts=true)=>{
  const changes=storage.takeChanges();
  if(!changes){restarts.current++;await refresh();return;}
  for(const since of reads.current)since.push(changes);
  if(counts)analytics.sawChanges(changes.memos,byId.current);
  if(changes.memos.length||changes.removed.length)due.current=began.current;
  show(null,changes);
 },[refresh,show]);
 useEffect(()=>{if(due.current!==null){analytics.timed('saving',performance.now()-due.current);due.current=null;}},[memos]);
 const refreshDrafts=useCallback(async()=>{setDrafts((await storage.listDrafts()).sort((a,b)=>compareUTC(b.createdAt,a.createdAt)));},[]);
 // The memos at the top of the board come first, by their ids. They are read from the same place as all others.
 const showFirst=useCallback(async()=>{
  const ids=readFirstIds(localStorage.getItem(FIRST));if(!ids.length)return;
  const {memos,linked}=await storage.some(ids),top=memos.filter(memo=>memo.status==='active');if(!top.length)return;
  show(sortMemos(top));for(const memo of linked)byId.current.set(memo.id,memo);
  setFirst(true);
 },[show]);
 const start=useCallback(()=>{setPhase('loading');setFirst(false);refreshDrafts().then(()=>showFirst().catch(()=>{/* the whole board follows, or says what is wrong */})).then(refresh).then(()=>setPhase('ready'),error=>{analytics.failed('opening');setFailure(text(error));setPhase('failed');});},[refresh,refreshDrafts,showFirst]);
 useEffect(()=>{if(ready)try{const ids=JSON.stringify(firstIds(memos));if(localStorage.getItem(FIRST)!==ids)localStorage.setItem(FIRST,ids);}catch{/* the board then opens the usual way */}},[memos,ready]);
 useEffect(start,[start]);
 const timed=useRef(false);
 useEffect(()=>{if(usable&&!timed.current){timed.current=true;analytics.timed('opening',performance.now());}},[usable]);
 useEffect(()=>{analytics.dropOldNumbers();return analytics.watchProblems();},[]);
 useEffect(()=>{
  const changed=()=>{setRoute(readRoute());setSelection([]);setMenu(null);window.scrollTo(0,0);};
  // Another tab says when it saved something. After a long time away, or a page brought back whole, the board is read again anyway.
  let hidden=0;
  const again=()=>{if(stale.current&&document.visibilityState==='visible'&&!lock.current)void refresh().catch(()=>{stale.current=true;});};
  const returned=()=>{if(document.visibilityState==='hidden'){hidden=Date.now();return;}if(Date.now()-hidden>600_000||!canHearOthers())stale.current=true;again();};
  const heard=(event:StorageEvent)=>{if(event.key===storage.CHANGED||event.key===null){stale.current=true;again();}},shown=(event:PageTransitionEvent)=>{if(event.persisted){stale.current=true;again();}};
  window.addEventListener('hashchange',changed);document.addEventListener('visibilitychange',returned);window.addEventListener('storage',heard);window.addEventListener('pageshow',shown);
  return ()=>{window.removeEventListener('hashchange',changed);document.removeEventListener('visibilitychange',returned);window.removeEventListener('storage',heard);window.removeEventListener('pageshow',shown);};
 },[refresh]);
 // Kept as state, so that the button in the top bar always shows what is on the screen.
 const [night,setNight]=useState(()=>matchMedia('(prefers-color-scheme: dark)').matches),dark=preferences.theme==='dark'||(preferences.theme==='system'&&night);
 useEffect(()=>{
  const media=matchMedia('(prefers-color-scheme: dark)'),follow=()=>setNight(media.matches);
  follow();media.addEventListener('change',follow);return ()=>media.removeEventListener('change',follow);
 },[]);
 useEffect(()=>{document.documentElement.dataset.gcTheme=dark?'dark':'light';document.querySelector('meta[name=theme-color]')?.setAttribute('content',dark?'#151410':'#f7f5ef');},[dark]);

 // Changes run one after another, so two quick ticks are both kept.
 const commit=useCallback((write:()=>Promise<unknown>,done:string,undo?:()=>void,counts=true):Promise<boolean>=>{
  const run=queue.current.then(async()=>{
   if(lock.current){notify('Memos is still working. Try again in a moment.');return false;}
   lock.current=true;setBusy(true);began.current=performance.now();
   try{
    const result=await runMutation(write,()=>settle(counts));
    if(!result.committed){if(analytics.isUnexpected(result.error))analytics.failed('saving');notify(text(result.error));void refresh().catch(()=>{});return false;}
    if(result.refresh==='failed'){setFailure('Your change was saved, but the board could not be read again.');setPhase('failed');}
    else if(done)notify(done,undo);
    return true;
   }finally{lock.current=false;setBusy(false);if(stale.current)void refresh().catch(()=>{});}
  });
  queue.current=run.catch(()=>false);return run;
 },[notify,refresh,settle]);
 type Patch=Parameters<typeof storage.update>[1];
 const patch=useCallback((memo:Memo,change:Patch|((now:Memo)=>Patch),done:string)=>{
  const current=()=>byId.current.get(memo.id)??memo;
  return commit(()=>{const now=current();return storage.update(now,typeof change==='function'?change(now):change);},done,done?()=>void commit(()=>storage.update(current(),{status:memo.status,pinned:memo.pinned,color:memo.color}),'Undone',undefined,false):undefined);
 },[commit]);

 // Text is prepared for searching while nothing else happens, so the first search is as quick as the next.
 useEffect(()=>{
  let at=0,id=0;const idle=window.requestIdleCallback??((run:IdleRequestCallback)=>window.setTimeout(()=>run({didTimeout:false,timeRemaining:()=>4}),60)),stop=window.cancelIdleCallback??window.clearTimeout;
  const prepare=(deadline:IdleDeadline)=>{while(at<memos.length&&deadline.timeRemaining()>1)for(const end=Math.min(memos.length,at+100);at<end;at++)searchText(memos[at]);if(at<memos.length)id=idle(prepare);};
  id=idle(prepare);return ()=>stop(id);
 },[memos]);
 // Somebody who already uses a feature does not need its tip.
 useEffect(()=>{
  if(!ready||kept.current.tipsAgain)return;
  const {tipsDone}=kept.current,all=latest.current,used=[...tipsDone,...(all[0]?.pinned?['pin' as const]:[]),...(all.some(memo=>memo.items.length)?['checklist' as const]:[]),...(all.some(memo=>memo.body.includes('[[memo:'))?['link' as const]:[])],next=[...new Set(used)];
  if(next.length>tipsDone.length)change({tipsDone:next});
 },[ready,change]);
 useEffect(()=>{if(query.trim())guide.done('search');},[query,guide]);
 const graph=useMemo(()=>buildLinkIndex(memos),[memos]);
 const shownQuery=useDeferredValue(query);
 // From the last letter until the matches are there. A search counts once, however often it is corrected.
 const searching=!!query.trim();
 useEffect(()=>{if(!searching)return;const id=window.setTimeout(()=>analytics.counted({searches:1}),1_000);return ()=>window.clearTimeout(id);},[searching]);
 useEffect(()=>{if(typed.current!==null&&shownQuery===query){if(query.trim())analytics.timed('searching',performance.now()-typed.current);typed.current=null;}},[shownQuery,query]);
 const rows=useMemo(()=>visible(memos,shownQuery,status,route.label),[memos,shownQuery,status,route.label]);
 const groups=useMemo(()=>boardGroups(rows,status,collapsed),[rows,status,collapsed]);
 const counts=useMemo(()=>{void memos;const {states}=tally.current;return {...states,labels:tally.current.labels(),has:(label:string)=>tally.current.has(label)};},[memos]);
 const selected=useMemo(()=>new Set(selection.map(x=>x.id)),[selection]),selecting=selection.length>0;

 const edit=useCallback((start:EditorStart)=>{setMenu(null);setEditor({start,key:++counter.current});},[]);
 // Opened from a search, a memo shows where the words are.
 const searched=useRef('');searched.current=query.trim();
 const open=useCallback((memo:Memo,find='')=>{if(memo.status==='trashed')setReading(memo);else edit({memo,draft:memo,find});},[edit]);
 const create=useCallback((focus:'body'|'items'='body',body='')=>{
  const first=emptyStart(focus,body);
  if(route.label)first.draft.labels=[route.label];
  edit(first);
 },[edit,route.label]);
 const [unfolded,setUnfolded]=useState<ReadonlySet<string>>(()=>new Set());
 const unfold=useCallback((memo:Memo)=>setUnfolded(old=>{const next=new Set(old);if(!next.delete(memo.id))next.add(memo.id);return next;}),[]);
 const openById=useCallback((id:string)=>{const memo=byId.current.get(id);if(memo)open(memo);},[open]);
 const toggle=useCallback((memo:Memo)=>{setSelection(old=>{if(old.length>=MAX_BULK_MEMOS&&!old.some(x=>x.id===memo.id)){notify('You can select up to '+MAX_BULK_MEMOS+' memos at a time');return old;}return toggleMemoSelection(old,memo);});},[notify]);
 const remove=useCallback((targets:MemoSelection[])=>setQuestion({title:targets.length===1?'Delete this memo forever?':`Delete ${targets.length} memos forever?`,body:'All saved versions are deleted too. This cannot be undone.',action:'Delete forever',danger:true,run:()=>{void commit(()=>storage.purge(targets),targets.length===1?'Memo deleted':targets.length+' memos deleted').then(()=>{setSelection([]);setReading(null);});}}),[commit]);
 // A new function whenever the memos change, so tiles show a new title of a memo they link to.
 const memoTitle=useMemo(()=>{void memos;return (id:string)=>{const memo=byId.current.get(id);return memo&&memo.status!=='trashed'?nameOf(memo):null;};},[memos]);
 const copyMemo=useCallback(async(memo:Memo)=>{
  try{await navigator.clipboard.writeText(plainNames([memo.title,memo.body,itemsToLines(memo.items)].filter(Boolean).join('\n\n'),memoTitle));notify('Copied');}catch{notify('The browser did not allow copying');}
 },[notify,memoTitle]);

 const actions=useMemo<TileActions>(()=>({
  open:memo=>open(memo,searched.current),select:toggle,openById,memoTitle,unfold,
  pin:memo=>{if(!memo.pinned)guide.done('pin');void patch(memo,{pinned:!memo.pinned},memo.pinned?'Unpinned':'Pinned');},
  archive:memo=>void patch(memo,{status:'archived'},'Archived'),
  restore:memo=>void patch(memo,{status:'active'},memo.status==='trashed'?'Restored':'Back on the board'),
  tick:(memo,item)=>void patch(memo,now=>({items:now.items.map(other=>other.id===item.id?{...other,done:!item.done}:other)}),''),
  menu:(memo,at,from)=>{
   const trashed=memo.status==='trashed',items:MenuItem[]=[
    {label:trashed?'Read':'Open',icon:trashed?'eye':'edit',run:()=>open(memo,searched.current)},
    ...(memo.status==='active'?[{label:memo.pinned?'Unpin':'Pin',icon:(memo.pinned?'pinned':'pin') as IconName,run:()=>{if(!memo.pinned)guide.done('pin');void patch(memo,{pinned:!memo.pinned},memo.pinned?'Unpinned':'Pinned');}}]:[]),
    {label:'Select',icon:'check',run:()=>toggle(memo)},{label:'Copy text',icon:'copy',run:()=>void copyMemo(memo)},
    memo.status==='active'?{label:'Archive',icon:'archive',run:()=>void patch(memo,{status:'archived'},'Archived')}:{label:trashed?'Restore':'Move back to the board',icon:'restore',run:()=>void patch(memo,{status:'active'},trashed?'Restored':'Back on the board')},
    trashed?{label:'Delete forever',icon:'trash',danger:true,run:()=>remove([{id:memo.id,revision:memo.revision}])}:{label:'Move to trash',icon:'trash',danger:true,run:()=>void patch(memo,{status:'trashed'},'Moved to the trash')},
   ];
   setMenu({...at,label:'Actions for '+nameOf(memo),items,returnTo:from,...(trashed?{}:{color:memo.color,onColor:(color:Color)=>{if(sameColor(memo.color)!==color)void patch(memo,{color},'Color changed');}})});
  },
 }),[open,toggle,openById,unfold,patch,memoTitle,copyMemo,remove,guide]);

 async function bulk(action:BulkAction,done:(count:number)=>string){
  let targets:MemoSelection[];
  if(action.kind==='pin'&&action.pinned)guide.done('pin');
  try{targets=resolveVisibleSelection(selection,groups.visible);}catch{setSelection([]);notify('Some of these memos changed. Select them again.');return;}
  let count=0;
  if(await commit(async()=>{count=await storage.bulkUpdate(targets,action);},''))notify(done(count));
  setSelection([]);
 }
 // The board follows the label it is showing, also when the change is taken back.
 const showLabel=useCallback((from:string,to:string|null)=>{const now=readRoute();if(now.view==='active'&&now.label===from)go(to===null?'':'label/'+encodeURIComponent(to));},[]);
 async function changeLabel(from:string,to:string|null,done:string){
  const taken:{undo:LabelUndo}={undo:[]},shown=readRoute().label===from;
  if(!await commit(async()=>{taken.undo=await storage.changeLabel(from,to);},''))return;
  void refreshDrafts().catch(()=>{});showLabel(from,to);
  notify(done,()=>void commit(()=>storage.restoreLabels(taken.undo),'Undone',undefined,false).then(undone=>{if(undone){void refreshDrafts().catch(()=>{});if(shown)showLabel(to??'',from);}}));
 }
 const labelMenu=(label:string,at:{x:number;y:number},from:HTMLElement|null)=>{
  const users=memos.filter(memo=>memo.labels.includes(label)),shown=users.filter(memo=>memo.status!=='trashed');
  setMenu({...at,label:'Actions for the label '+label,returnTo:from,items:[
   {label:'Rename or merge',icon:'edit',run:()=>setNaming(label)},
   ...(shown.length?[{label:'Export these memos',icon:'download' as IconName,run:()=>setExporting({heading:label,memos:shown})}]:[]),
   {label:'Remove this label',icon:'tagOff',danger:true,run:()=>setQuestion({title:`Remove the label “${label}”?`,body:(users.length===1?'It is on 1 memo. The memo stays.':`It is on ${users.length} memos. The memos stay.`),action:'Remove label',danger:true,run:()=>void changeLabel(label,null,'Label removed')})}]});
 };
 async function runExport(kind:ExportKind){
  const scope=exporting!;setBusy(true);
  try{await exportMemos(scope,kind,memoTitle,preferences.tickedLast);setExporting(null);analytics.counted({files:1});notify(scope.memos.length===1?'Memo exported':scope.memos.length+' memos exported');}
  catch(error){if(analytics.isUnexpected(error))analytics.failed('files');setExporting(null);notify(text(error));}finally{setBusy(false);}
 }
 const recovery=useRecovery({ready,busy,editorOccupied:false,selection,captureLock:lock,setBusy,setReady:value=>{if(!value){setFailure('The board could not be read again.');setPhase('failed');}},setMessage:notify,refresh,refreshDrafts,saved:()=>analytics.counted({files:1}),failed:()=>analytics.failed('files')});

 const resume=useCallback((draft:CaptureCheckpoint)=>{
  const target=checkpointTarget(draft,latest.current);
  edit({memo:target.kind==='edit'?target.memo:null,draft:draft.draft,checkpoint:draft,detached:target.kind==='conflict'});
 },[edit]);
 const removeDraft=(draft:CaptureCheckpoint)=>setQuestion({title:'Delete this draft?',body:'Saved memos are not affected.',action:'Delete draft',danger:true,run:()=>void commit(async()=>{await storage.removeDraft(draft);await refreshDrafts();},'Draft deleted')});

 // Pasting onto the board starts a memo with what was copied.
 useEffect(()=>{
  const blocked=()=>!!document.querySelector('dialog[open]')||route.view==='settings'||!usable;
  const typing=(target:EventTarget|null)=>target instanceof HTMLElement&&(target.isContentEditable||(target.matches('input,textarea,select')&&!target.matches('input[type=checkbox]')));
  const paste=(event:ClipboardEvent)=>{if(blocked()||typing(event.target))return;const value=event.clipboardData?.getData('text/plain').trim();if(value){event.preventDefault();create('body',value.slice(0,100_000));}};
  const keys=(event:KeyboardEvent)=>{
   if(event.ctrlKey||event.metaKey||event.altKey||document.querySelector('dialog[open]')||menu||typing(event.target))return;
   if(event.key==='?'){event.preventDefault();setHelp(true);return;}
   if(blocked())return;
   if(event.key==='Escape'&&selection.length){setSelection([]);return;}
   if(event.key==='/'){event.preventDefault();search.current?.focus();return;}
   const key=event.key.toLowerCase();
   if(key==='c'||key==='l'){event.preventDefault();create(key==='l'?'items':'body');return;}
   const tiles=[...document.querySelectorAll<HTMLElement>('.tile-open')],at=tiles.indexOf(document.activeElement as HTMLElement);
   if((key==='j'||key==='k')&&tiles.length){event.preventDefault();focusTile(tiles[at<0?0:Math.max(0,Math.min(tiles.length-1,at+(key==='j'?1:-1)))]);return;}
   if(at<0)return;
   const memo=byId.current.get(tiles[at].dataset.memo!);if(!memo)return;
   if(event.key.startsWith('Arrow')){const next=neighbour(tiles,tiles[at],event.key);if(next){event.preventDefault();focusTile(next);}}
   else if(key==='x')toggle(memo);
   else if(key==='p'&&memo.status==='active')actions.pin(memo);
   else if(key==='e'){if(memo.status==='active')actions.archive(memo);else actions.restore(memo);}
   else if(event.key==='Delete'){if(memo.status==='trashed')remove([{id:memo.id,revision:memo.revision}]);else void patch(memo,{status:'trashed'},'Moved to the trash');}
   else if((event.key==='F10'&&event.shiftKey)||event.key==='ContextMenu'){event.preventDefault();const box=tiles[at].getBoundingClientRect();actions.menu(memo,{x:box.left+24,y:box.top+24},tiles[at]);}
  };
  document.addEventListener('paste',paste);document.addEventListener('keydown',keys);
  return ()=>{document.removeEventListener('paste',paste);document.removeEventListener('keydown',keys);};
 },[actions,create,menu,patch,usable,remove,route.view,selection.length,toggle]);

 const lines=previewLines[preferences.preview],minTile=(width:number)=>minimumTileFor(preferences.tileSize,width);
 const board=(list:readonly Memo[],label:string)=><MasonryBoard memos={list} label={label} minTile={minTile} layoutKey={preferences.tileSize+preferences.preview+preferences.tickedLast} estimate={(memo,width)=>estimate(memo,width,lines)}
  render={memo=><MemoTile memo={memo} query={shownQuery} selected={selected.has(memo.id)} selecting={selecting} lines={lines} unfolded={unfolded.has(memo.id)} tickedLast={preferences.tickedLast} actions={actions}/>}/>;
 useEffect(()=>{
  if(route.view==='settings'&&!route.page&&wasOn.current){const section=document.getElementById('settings-'+wasOn.current);section?.scrollIntoView({block:'center'});section?.querySelector('summary')?.focus({preventScroll:true});}
  wasOn.current=route.page;
 },[route]);
 const heading=route.label||(route.view==='archived'?'Archive':route.view==='trashed'?'Trash':'Memos');
 const early=!ready&&usable&&route.view==='active'&&!route.label&&!query;
 const nav:[string,string,IconName,boolean,number][]=[['','Memos','memo',route.view==='active'&&!route.label,counts.active],['archive','Archive','archive',route.view==='archived',counts.archived],['trash','Trash','trash',route.view==='trashed',counts.trashed]];
 const boardIdle=ready&&route.view==='active'&&!query&&!editor&&!menu&&!selecting&&!reading&&!question&&!help&&naming===null&&!exporting&&!welcome;
 const boardTip:TipId|null=guide.open('pin')&&counts.active>1?'pin':guide.open('search')&&counts.active>7?'search':null;
 const interrupted=drafts.filter(draft=>draft.automatic);

 const painting=useMemo(()=>({recent:preferences.recentColors,used:(color:Color)=>change({recentColors:remember(color,kept.current.recentColors)})}),[preferences.recentColors,change]);
 return <Recent value={painting}><div className="shell">
  <a className="skip" href="#board" onClick={event=>{event.preventDefault();document.getElementById('board')?.focus();}}>Skip to memos</a>
  <aside className="rail"><div className="wordmark"><strong>Memos</strong><span>GoreeCloud</span></div>
   <button type="button" className="button primary new-memo" disabled={!usable} onClick={()=>create()}><Icon name="plus"/>New memo</button>
   <nav aria-label="Main">{nav.map(([path,label,icon,on,count])=><a key={path} href={'#/'+path} aria-current={on?'page':undefined}><Icon name={icon}/><span>{label}</span>{ready&&count>0&&<small>{count}</small>}</a>)}</nav>
   {ready&&counts.labels.length>0&&<nav aria-label="Labels" className="rail-labels"><h2>Labels</h2>{counts.labels.map(([label,count])=><a key={label} href={'#/label/'+encodeURIComponent(label)} aria-current={route.label===label?'page':undefined} onContextMenu={event=>{event.preventDefault();labelMenu(label,{x:event.clientX,y:event.clientY},event.currentTarget);}}><Icon name="tag" size={18}/><span>{label}</span><small>{count}</small></a>)}</nav>}
   <nav aria-label="App" className="rail-foot"><a href="#/settings" aria-current={route.view==='settings'?'page':undefined}><Icon name="settings"/><span>Settings</span></a></nav></aside>

  <main id="board" tabIndex={-1}>
   {route.page==='analytics'?<AnalyticsPage notify={notify} ask={setQuestion}/>:route.view==='settings'?<Settings opened={wasOn.current} preferences={preferences} change={change} memos={memos} drafts={drafts} recovery={recovery} ready={ready} busy={busy} commit={commit} exportAll={()=>setExporting({heading:'Memos',memos:latest.current.filter(memo=>memo.status!=='trashed'),everything:true})} resume={resume} removeDraft={removeDraft} showWelcome={()=>{change({setupStep:0});setWelcome(true);}} showTips={()=>{later.current=false;setQuiet(false);change({tipsDone:[],tipsOff:false,tipsAgain:true});notify('Tips are on again. They appear when they are useful.');}} notify={notify}/>:<>
    <div className="top-fade" aria-hidden="true"/><header className="topbar lens"><label className="search-box"><Icon name="search"/><input ref={search} type="search" aria-label={'Search '+heading} placeholder={'Search '+(route.label||heading.toLowerCase())} value={query} onChange={event=>{typed.current=performance.now();setQuery(event.target.value);setSelection([]);window.scrollTo(0,0);}} onKeyDown={event=>{if(event.key==='Escape'){setQuery('');event.currentTarget.blur();}}}/>{!query&&<kbd>/</kbd>}</label>
     <button type="button" className="icon-button" aria-label={dark?'Use the light theme':'Use the dark theme'} title={dark?'Light theme':'Dark theme'} onClick={()=>change({theme:dark?'light':'dark'})}><Icon name={dark?'sun':'moon'}/></button></header>
    {counts.labels.length>0&&route.view==='active'&&<nav className="label-strip" aria-label="Filter by label"><a href="#/" aria-current={!route.label?'page':undefined}>All</a>{counts.labels.map(([label])=><a key={label} href={'#/label/'+encodeURIComponent(label)} aria-current={route.label===label?'page':undefined}>{label}</a>)}</nav>}
    {newVersion&&<div className="banner"><Icon name="sparkle"/><p><strong>A new version of Memos is ready.</strong> <span>Your memos and drafts stay as they are.</span></p><button type="button" className="button" onClick={openNewVersion}>Reload</button></div>}
    {interrupted.length>0&&ready&&!editor&&<div className="banner"><Icon name="edit"/><p><strong>{interrupted.length===1?'You left a memo unfinished.':interrupted.length+' memos were left unfinished.'}</strong> <span>{(plainNames(interrupted[0].draft.title||interrupted[0].draft.body||interrupted[0].draft.items[0]?.text||'',memoTitle)).slice(0,80)}</span></p>{interrupted.length>1&&<a className="button quiet" href="#/settings">See all</a>}<button type="button" className="button" onClick={()=>resume(interrupted[0])}>Continue</button></div>}
    <div className="view-head"><div className="view-name"><h1>{heading}</h1>{route.label&&ready&&counts.has(route.label)&&<button type="button" className="icon-button" aria-haspopup="menu" aria-label={'Actions for the label '+route.label} title="Label actions" onClick={event=>{const box=event.currentTarget.getBoundingClientRect();labelMenu(route.label,{x:box.left-20,y:box.bottom+6},event.currentTarget);}}><Icon name="more"/></button>}</div>
     {route.view==='trashed'&&groups.regular.length>0&&<button type="button" className="button quiet danger" onClick={()=>remove(selectVisible(groups.regular))}>{query?'Delete these forever':groups.regular.length>MAX_BULK_MEMOS?`Delete the first ${MAX_BULK_MEMOS} forever`:'Empty trash'}</button>}
     {route.view==='active'&&(ready||early)&&!query&&<div className="composer"><button type="button" onClick={()=>create()}>Write a memo…</button><button type="button" className="icon-button" aria-label="New checklist" title="New checklist" onClick={()=>create('items')}><Icon name="checklist"/></button></div>}</div>

    {early&&<p className="unseen" role="status">Your newest memos are here. The rest is opening.</p>}
    {phase==='loading'&&!early&&<div className="skeleton" role="status" aria-label="Opening your memos">{[150,92,210,120,176,98].map((height,i)=><i key={i} style={{height}}/>)}</div>}
    {phase==='failed'&&<Empty art="search" title="Your memos could not be opened" body={failure+' Nothing was deleted. Close other Memos tabs, then try again.'}><button type="button" className="button primary" onClick={start}>Try again</button></Empty>}
    {(ready||early)&&groups.pinned.length>0&&<section aria-label="Pinned"><h2 className="group"><button type="button" aria-expanded={!collapsed} onClick={()=>{setCollapsed(!collapsed);setSelection([]);}}>Pinned{ready&&<small>{groups.pinned.length}</small>}<Icon name="chevronDown" size={16}/></button></h2>{!collapsed&&board(groups.pinned,'Pinned memos')}</section>}
    {(ready||early)&&groups.regular.length>0&&<section aria-label={heading}>{groups.pinned.length>0&&<h2 className="group plain">Everything else</h2>}{board(groups.regular,heading)}</section>}
    {ready&&rows.length===0&&(shownQuery?<Empty art="search" title={'Nothing matches “'+shownQuery+'”'} body={'Search looks at titles, text, checklists and labels in '+heading+'.'}><button type="button" className="button" onClick={()=>setQuery('')}>Clear search</button></Empty>:
     route.view==='archived'?<Empty art="archive" title="Nothing archived" body="Archive a memo to clear it from the board and still find it here."/>:
     route.view==='trashed'?<Empty art="trash" title="The trash is empty" body="Memos stay here until you delete them forever."/>:
     route.label?<Empty art="board" title={'No memos labeled “'+route.label+'”'} body="Add this label to a memo and it will show up here."/>:
     <Empty art="board" title="Your board is ready" body="Write your first memo, or paste something here to keep it."><button type="button" className="button primary" onClick={()=>create()}><Icon name="plus"/>New memo</button></Empty>)}
   </>}
  </main>

  <nav className="dock lens" aria-label="Main navigation">{nav.slice(0,2).map(([path,label,icon,on])=><a key={path} href={'#/'+path} aria-current={on||(path===''&&route.label)?'page':undefined}><Icon name={icon}/><span>{label}</span></a>)}<button type="button" className="dock-new" aria-label="New memo" disabled={!usable} onClick={()=>create()}><Icon name="plus" size={24}/></button><a href="#/trash" aria-current={route.view==='trashed'?'page':undefined}><Icon name="trash"/><span>Trash</span></a><a href="#/settings" aria-current={route.view==='settings'?'page':undefined}><Icon name="settings"/><span>Settings</span></a></nav>

  {selecting&&<SelectionBar count={selection.length} status={status} busy={busy} all={Math.min(MAX_BULK_MEMOS,groups.visible.length)} labels={counts.labels.map(([label])=>label)} onAll={()=>setSelection(selectVisible(groups.visible))} onClear={()=>setSelection([])} onExport={()=>{const ids=new Set(selection.map(x=>x.id));setExporting({heading:'Memos',memos:memos.filter(memo=>ids.has(memo.id))});}} onDelete={()=>remove(selection)} onBulk={bulk}
   allPinned={selection.every(({id})=>memos.find(memo=>memo.id===id)?.pinned)}/>}
  <Tip when={boardIdle&&boardTip==='pin'} guide={guide} title="Keep it on top" target={()=>[...document.querySelectorAll('.tile-pin[aria-pressed=false]')].find(pin=>{const box=pin.getBoundingClientRect(),bar=document.querySelector('.topbar')?.getBoundingClientRect();return box.top>(bar?.bottom??0)&&box.bottom<innerHeight-110;})} around={pin=>pin.closest('.tile')}>{press()} the pin on a memo that matters. It stays first on your board.</Tip>
  <Tip when={boardIdle&&boardTip==='search'} guide={guide} title="Find anything" target={()=>document.querySelector('.topbar .search-box')} around={()=>{const labels=document.querySelector<HTMLElement>('.label-strip');return labels?.offsetHeight?labels:null;}}>Search looks inside your text, lists and labels. Try a word.</Tip>
  {editor&&<Editor guide={guide} key={editor.key} start={editor.start} graph={graph} allLabels={counts.labels.map(([label])=>label)} onClose={()=>{setEditor(null);void refreshDrafts().catch(()=>{});}} notify={notify} openMemo={memo=>open(byId.current.get(memo.id)??memo)} onRestored={()=>settle(false)} onSaved={async from=>{began.current=from;await settle();notify('Saved');}}/>}
  {reading&&<Dialog label={'Memo in the trash: '+nameOf(reading)} {...paper(reading.color,'editor reader')} onDismiss={()=>setReading(null)}><div className="editor-form"><div className="editor-scroll">{reading.title&&<h2><Highlight text={reading.title} query={shownQuery}/></h2>}<RichText source={reading.body} query={shownQuery} memoTitle={actions.memoTitle} openMemo={()=>{}}/><ul className="tile-items">{orderItems(reading.items,false).map(item=><li key={item.id}><div className={item.done?'item done':'item'}><label><input type="checkbox" aria-label={plainNames(item.text,memoTitle)} checked={item.done} disabled/></label><span aria-hidden="true"><Highlight text={plainNames(item.text,memoTitle)} query={shownQuery}/></span></div></li>)}</ul></div><footer className="editor-foot"><p className="editor-status">In the trash. Restore it to make changes.</p><button type="button" className="button quiet danger" onClick={()=>remove([{id:reading.id,revision:reading.revision}])}>Delete forever</button><button type="button" className="button primary" data-autofocus onClick={()=>{actions.restore(reading);setReading(null);}}>Restore</button></footer></div></Dialog>}
  {menu&&<ContextMenu menu={menu} onClose={()=>setMenu(null)}/>}
  {naming!==null&&<LabelDialog from={naming} memos={memos} onCancel={()=>setNaming(null)} onApply={(to,merge,count)=>{setNaming(null);void changeLabel(naming,to,merge?`Merged into “${to}”`:`Renamed on ${count} ${count===1?'memo':'memos'}`);}}/>}
  {exporting&&<ExportDialog scope={exporting} busy={busy} onExport={kind=>void runExport(kind)} onCancel={()=>setExporting(null)}/>}
  {question&&<Confirm {...question} onCancel={()=>setQuestion(null)} onConfirm={()=>{const {run}=question;setQuestion(null);run();}}/>}
  {help&&<Dialog label="Keyboard shortcuts" className="confirm" onDismiss={()=>setHelp(false)}><div className="confirm-body"><h2>Keyboard shortcuts</h2><dl className="shortcuts">{shortcuts.map(([keys,what])=><div key={keys}><dt>{what}</dt><dd><kbd>{keys}</kbd></dd></div>)}</dl><div className="row end"><button type="button" className="button primary" data-autofocus onClick={()=>setHelp(false)}>Close</button></div></div></Dialog>}
  {welcome&&<Welcome preferences={preferences} change={change} onDone={()=>{setWelcome(false);change({welcomed:true,setupStep:0});}} openKeep={()=>{setWelcome(false);change({welcomed:true,setupStep:0});go('settings');requestAnimationFrame(()=>requestAnimationFrame(()=>{const section=document.getElementById('settings-keep') as HTMLDetailsElement|null;if(section){section.open=true;section.scrollIntoView({block:'center'});section.querySelector('summary')?.focus();}}));}}/>}
  <div className="toast-region" role="status" aria-live="polite">{toast&&<div className="toast" key={toast.id}><span>{toast.text}</span>{toast.undo&&<button type="button" onClick={()=>{const {undo}=toast;setToast(null);undo!();}}>Undo</button>}</div>}</div>
 </div></Recent>;
}

function Empty({art,title,body,children}:{art:'board'|'archive'|'trash'|'search';title:string;body:string;children?:React.ReactNode}){
 return <div className="empty"><BoardArt kind={art}/><h2>{title}</h2><p>{body}</p>{children}</div>;
}

function focusTile(tile:HTMLElement){tile.focus({preventScroll:true});tile.scrollIntoView({block:'nearest'});}
// Arrow keys follow what is on screen, because a masonry board has no rows.
function neighbour(tiles:HTMLElement[],from:HTMLElement,key:string):HTMLElement|undefined{
 const origin=from.getBoundingClientRect(),across=key==='ArrowLeft'||key==='ArrowRight',sign=key==='ArrowRight'||key==='ArrowDown'?1:-1;
 let best:HTMLElement|undefined,score=Infinity;
 for(const tile of tiles){
  if(tile===from)continue;
  const box=tile.getBoundingClientRect();
  const forward=sign*(across?box.left-origin.left:box.top-origin.top),side=Math.abs(across?box.top+24-(origin.top+24):box.left-origin.left);
  if(forward<=4)continue;
  const value=across?forward*3+side:forward+side*4;
  if(value<score){score=value;best=tile;}
 }
 return best;
}

function SelectionBar({count,status,busy,all,labels,allPinned,onAll,onClear,onExport,onDelete,onBulk}:{count:number;status:Status;busy:boolean;all:number;labels:string[];allPinned:boolean;onAll:()=>void;onClear:()=>void;onExport:()=>void;onDelete:()=>void;onBulk:(action:BulkAction,done:(count:number)=>string)=>void}){
 const [panel,setPanel]=useState<'none'|'label'|'color'>('none'),[label,setLabel]=useState('');
 const memos=(n:number)=>n+(n===1?' memo':' memos'),button=(name:string,icon:IconName,run:()=>void,pressed?:boolean)=><button type="button" className="icon-button" aria-label={name} title={name} aria-pressed={pressed} disabled={busy} onClick={run}><Icon name={icon}/></button>;
 return <div className="selection lens" role="region" aria-label="Selected memos">
  {panel==='label'&&<form className="selection-panel" onSubmit={event=>{event.preventDefault();if(label.trim())onBulk({kind:'add-label',label},n=>'Label added to '+memos(n));}}><input type="text" autoFocus list="bulk-labels" aria-label="Label" placeholder="Label" maxLength={80} value={label} onChange={event=>setLabel(event.target.value)}/><datalist id="bulk-labels">{labels.map(name=><option key={name} value={name}/>)}</datalist><button type="submit" className="button primary" disabled={busy||!label.trim()}>Add</button><button type="button" className="button" disabled={busy||!label.trim()} onClick={()=>onBulk({kind:'remove-label',label},n=>'Label removed from '+memos(n))}>Remove</button></form>}
  {panel==='color'&&<div className="selection-panel"><Swatches value={null} disabled={busy} onPick={color=>onBulk({kind:'color',color},n=>'Color changed on '+memos(n))}/></div>}
  <div className="selection-row">{button('Clear selection','close',onClear)}<strong aria-live="polite">{count} selected</strong>{count<all&&<button type="button" className="button quiet" onClick={onAll}>Select all{all===MAX_BULK_MEMOS?' '+MAX_BULK_MEMOS:''}</button>}<span className="spacer"/>
   {status!=='trashed'&&<>{button('Labels','tag',()=>setPanel(panel==='label'?'none':'label'),panel==='label')}{button('Color','palette',()=>setPanel(panel==='color'?'none':'color'),panel==='color')}</>}
   {status==='active'&&button(allPinned?'Unpin':'Pin','pin',()=>onBulk({kind:'pin',pinned:!allPinned},n=>memos(n)+(allPinned?' unpinned':' pinned')))}
   {button('Export','download',onExport)}
   {status==='active'?button('Archive','archive',()=>onBulk({kind:'archive'},n=>memos(n)+' archived')):button('Restore','restore',()=>onBulk({kind:'restore'},n=>memos(n)+' restored'))}
   {status==='trashed'?button('Delete forever','trash',onDelete):button('Move to trash','trash',()=>onBulk({kind:'trash'},n=>memos(n)+' moved to the trash'))}</div></div>;
}
