import {useMemo,useState,type ReactNode} from 'react';
import type {Preferences} from '../../core/preferences.ts';
import {readKeepFiles,MAX_KEEP_FILE_BYTES,type KeepReport} from '../../core/keep-import.ts';
import {encodeRecoveryBundle} from '../../core/recovery.ts';
import {checkpointTarget,MAX_DRAFTS,type CaptureCheckpoint} from '../../core/capture.ts';
import type {Memo} from '../../core/model.ts';
import {plainNames} from '../../core/names.ts';
import {nameOf} from './memo-tile.tsx';
import {build,repository} from './build.ts';
import {AnalyticsSetting} from './analytics-page.tsx';
import {useAnalytics} from './analytics.ts';
import {Icon,type IconName} from './icons.tsx';
import {BackupPanel,type useRecovery} from './recovery-panel.tsx';
import {fullDate} from './dates.ts';
import {checkForUpdate,openNewVersion,useOffline} from './offline.ts';
import * as storage from './store.ts';

type Props={
 preferences:Preferences;change:(patch:Partial<Preferences>)=>void;memos:readonly Memo[];drafts:readonly CaptureCheckpoint[];
 recovery:ReturnType<typeof useRecovery>;ready:boolean;busy:boolean;
 commit:(write:()=>Promise<unknown>,done:string)=>Promise<boolean>;resume:(draft:CaptureCheckpoint)=>void;removeDraft:(draft:CaptureCheckpoint)=>void;
 exportAll:()=>void;showWelcome:()=>void;showTips:()=>void;notify:(message:string)=>void;
 /** The section to open, when coming back from a page of its own. */
 opened?:string;
};
type Section={id:string;group:string;title:string;icon:IconName;words:string;body:ReactNode};
export const shortcuts:[string,string][]=[['C','New memo'],['L','New checklist'],['/','Search'],['Arrow keys, J or K','Move between memos'],['Enter','Open the memo'],['P','Pin or unpin'],['E','Archive or restore'],['X','Select'],['Delete','Move to the trash'],['Shift F10','Open the memo menu'],['Ctrl or ⌘ + Enter','Save and close'],['Ctrl or ⌘ + B, I','Bold, italic'],['Ctrl or ⌘ + Z, Shift Z','Undo, redo'],['Ctrl or ⌘ + F','Find in the memo'],['[[','Link another memo'],['Alt + Up or Down','Move a checklist item'],['?','Show these shortcuts']];

function Choice<T extends string>({label,hint,value,options,onChange}:{label:string;hint?:string;value:T;options:[T,string][];onChange:(value:T)=>void}){
 return <fieldset className="setting choice"><legend>{label}</legend>{hint&&<p className="soft">{hint}</p>}<div className="segments">{options.map(([option,name])=><label key={option}><input type="radio" name={label} checked={value===option} onChange={()=>onChange(option)}/><span>{name}</span></label>)}</div></fieldset>;
}

export function Settings(props:Props){
 const {preferences,change,memos,drafts,ready,busy}=props,[query,setQuery]=useState(''),[opened]=useState(props.opened);
 const memoTitle=(id:string)=>{const found=memos.find(memo=>memo.id===id&&memo.status!=='trashed');return found?nameOf(found):null;};
 const sections:Section[]=[
  {id:'appearance',group:'Look',title:'Appearance',icon:'sun',words:'theme dark light color system',body:<Choice label="Theme" value={preferences.theme} options={[['system','Match device'],['light','Light'],['dark','Dark']]} onChange={theme=>change({theme})}/>},
  {id:'board',group:'Look',title:'Board',icon:'grid',words:'masonry columns density size preview length collapse checklist ticked',body:<>
   <Choice label="Memo width" hint="Narrower memos fit more columns." value={preferences.tileSize} options={[['compact','Narrow'],['comfortable','Medium'],['wide','Wide']]} onChange={tileSize=>change({tileSize})}/>
   <Choice label="How much of a memo to show" value={preferences.preview} options={[['short','A few lines'],['medium','More lines'],['full','Everything']]} onChange={preview=>change({preview})}/>
   <label className="setting switch"><span>Move finished checklist items to the end</span><input type="checkbox" role="switch" checked={preferences.tickedLast} onChange={event=>change({tickedLast:event.target.checked})}/></label></>},
  {id:'backup',group:'Your memos',title:'Backup and restore',icon:'shield',words:'export import recovery encrypted passphrase download json file set parts',body:<BackupPanel recovery={props.recovery} ready={ready} busy={busy}/>},
  {id:'keep',group:'Your memos',title:'Import from Google Keep',icon:'upload',words:'takeout google keep migrate json',body:<KeepImport {...props}/>},
  {id:'export',group:'Your memos',title:'Export',icon:'download',words:'markdown web page html print zip text other apps leave take out',body:<><p className="soft">Save every memo as Markdown or as one web page, for other apps or for printing. Archived memos come along in their own section. The trash stays out.</p><button type="button" className="button" disabled={!ready||busy||!memos.some(memo=>memo.status!=='trashed')} onClick={props.exportAll}><Icon name="download" size={18}/>Export all memos</button></>},
  {id:'drafts',group:'Your memos',title:'Kept drafts',icon:'edit',words:'draft autosave recover unsaved',body:drafts.length?<ul className="versions">{drafts.map(draft=><li key={draft.id}><div><strong>{draft.draft.title||plainNames(draft.draft.body,memoTitle).slice(0,60)||'Untitled draft'}</strong><p>{fullDate(draft.createdAt)} · {!draft.target?'new memo':checkpointTarget(draft,[...memos]).kind==='conflict'?'the memo has changed since; opens as a new memo':'changes to a memo'}</p></div><span className="row"><button type="button" className="button" disabled={busy} onClick={()=>props.resume(draft)}>Continue</button><button type="button" className="button quiet" disabled={busy} onClick={()=>props.removeDraft(draft)}>Delete</button></span></li>)}</ul>:<p className="soft">No unsaved work. Up to {MAX_DRAFTS} drafts are kept when you leave a memo without saving it.</p>},
  {id:'privacy',group:'Privacy',title:'Privacy and storage',icon:'lock',words:'offline connection internet tracking ads data network persistent encryption local account sync',body:<Storage notify={props.notify}/>},
  {id:'analytics',group:'Privacy',title:'Analytics',icon:'chart',words:'statistics numbers count usage telemetry tracking features speed problems consent',body:<AnalyticsSetting notify={props.notify}/>},
  {id:'ai',group:'Privacy',title:'AI',icon:'sparkle',words:'artificial intelligence assistant openrouter goreecloud ai key',body:<p>Memos has no AI features yet, and nothing you write is sent to one. When they arrive they will be optional, off until you connect your own GoreeCloud AI server or OpenRouter key, and every memo feature will keep working without them.</p>},
  {id:'shortcuts',group:'Help',title:'Keyboard shortcuts',icon:'keyboard',words:'keys hotkeys',body:<dl className="shortcuts">{shortcuts.map(([keys,what])=><div key={keys}><dt>{what}</dt><dd><kbd>{keys}</kbd></dd></div>)}</dl>},
  {id:'help',group:'Help',title:'Help and answers',icon:'help',words:'support faq troubleshooting questions markdown formatting setup introduction tips hints',body:<Help showWelcome={props.showWelcome} showTips={props.showTips}/>},
  {id:'feedback',group:'Help',title:'Report a problem or suggest a feature',icon:'info',words:'bug report feature request feedback issue github contact',body:<><p>Reports are public on GitHub. Please leave out anything private from your memos.</p><div className="row wrap"><a className="button" href={repository+'/issues/new?title=Bug%3A%20'} target="_blank" rel="noopener noreferrer">Report a problem<Icon name="external" size={16}/></a><a className="button" href={repository+'/issues/new?title=Idea%3A%20'} target="_blank" rel="noopener noreferrer">Suggest a feature<Icon name="external" size={16}/></a></div></>},
  {id:'about',group:'Help',title:'About',icon:'memo',words:'version build channel date revision license changelog known issues acknowledgments github source updates',body:<About notify={props.notify}/>},
 ];
 const q=query.trim().toLowerCase(),shown=sections.filter(s=>!q||(s.title+' '+s.words+' '+s.group).toLowerCase().includes(q)),groups=[...new Set(shown.map(s=>s.group))];
 return <div className="settings"><header className="settings-head"><h1>Settings</h1><label className="search-box small"><Icon name="search" size={18}/><input type="search" aria-label="Search settings" placeholder="Search settings" value={query} onChange={event=>setQuery(event.target.value)}/></label></header>
  {groups.map(group=><section key={group} className="settings-group" aria-label={group}><h2>{group}</h2>{shown.filter(s=>s.group===group).map(s=><details key={s.id} id={'settings-'+s.id} open={!!q||s.id==='appearance'||s.id==='board'||s.id===opened||undefined}><summary><Icon name={s.icon}/><span>{s.title}</span><Icon name="chevronDown" size={18}/></summary><div className="details-body">{s.body}</div></details>)}</section>)}
  {!shown.length&&<p className="soft">No setting matches “{query}”.</p>}</div>;
}

function KeepImport({memos,commit,busy,ready,notify}:Props){
 const [report,setReport]=useState<KeepReport|null>(null),[reading,setReading]=useState(false);
 async function read(files:File[]){
  if(!files.length)return;setReading(true);setReport(null);
  try{
   const notes=files.filter(file=>file.name.toLowerCase().endsWith('.json')),large=notes.filter(file=>file.size>MAX_KEEP_FILE_BYTES);
   if(!notes.length)throw Error('Choose the .json files from the Keep folder of your Google Takeout.');
   const sources=await Promise.all(notes.filter(file=>!large.includes(file)).map(async file=>({name:file.name,source:await file.text()})));
   const result=readKeepFiles(sources,new Set(memos.map(memo=>memo.id)));
   result.skipped.push(...large.map(file=>({name:file.name,reason:'File is too large'})));setReport(result);
  }catch(problem){notify(problem instanceof Error?problem.message:String(problem));}finally{setReading(false);}
 }
 const count=report?.memos.length??0;
 return <><ol className="steps"><li>At takeout.google.com, export only Keep, then unpack the archive.</li><li>Choose every .json file in its Keep folder. The files are read on this device and are not uploaded.</li></ol>
  <label className="button file"><Icon name="upload" size={18}/>{reading?'Reading…':'Choose Keep files'}<input type="file" multiple accept=".json,application/json" disabled={!ready||busy||reading} onChange={event=>{const files=[...event.currentTarget.files??[]];event.currentTarget.value='';void read(files);}}/></label>
  {report&&<div className="callout" role="status"><p><strong>{count?count+(count===1?' note is':' notes are')+' ready to import.':'There is nothing new to import.'}</strong></p>
   {report.alreadyHere>0&&<p>{report.alreadyHere} already here.</p>}{report.withoutAttachments>0&&<p>{report.withoutAttachments} will come without their pictures or recordings, which Memos cannot store yet.</p>}
   {report.skipped.length>0&&<details><summary>{report.skipped.length} skipped</summary><ul>{report.skipped.slice(0,200).map(item=><li key={item.name}>{item.name}: {item.reason}</li>)}</ul></details>}
   <div className="row">{count>0&&<button type="button" className="button primary" disabled={busy} onClick={async()=>{const list=report.memos;if(await commit(()=>storage.restoreBackup(encodeRecoveryBundle({memos:list,history:list,drafts:[]})),count+(count===1?' note':' notes')+' imported from Google Keep'))setReport(null);}}>Import</button>}<button type="button" className="button quiet" onClick={()=>setReport(null)}>Close</button></div></div>}</>;
}

function Storage({notify}:{notify:(message:string)=>void}){
 const {copy}=useOffline(),{consent}=useAnalytics();
 const offline={ready:'Memos opens without a connection in this browser.',saving:'Memos is getting ready to open without a connection.',failed:'Memos could not get ready to open without a connection. It tries again the next time you open it.',unavailable:'Memos needs a connection to open here. This browser, or the way the page was opened, does not allow keeping a copy.'}[copy];
 const [persisted,setPersisted]=useState<boolean|null>(null),[used,setUsed]=useState('');
 useMemo(()=>{void navigator.storage?.persisted?.().then(setPersisted,()=>{});void navigator.storage?.estimate?.().then(({usage})=>usage!==undefined&&setUsed(usage<1_048_576?Math.max(1,Math.round(usage/1024))+' KB':(usage/1_048_576).toFixed(1)+' MB'),()=>{});},[]);
 return <><ul className="facts"><li><Icon name="check" size={18}/>Memos are kept in this browser on this device{used&&`, using ${used}`}. They are not on a server and do not sync yet.</li><li><Icon name={copy==='ready'?'check':copy==='saving'?'clock':'alert'} size={18}/>{offline}</li><li><Icon name="check" size={18}/>The app cannot contact other sites. Released builds tell the browser to block it.</li><li><Icon name="check" size={18}/>There are no ads and no tracking. Analytics are {consent.on?'on, because you turned them on, and stay in this browser':'off until you turn them on, and would stay in this browser'}.</li><li><Icon name="alert" size={18}/>Memos in this browser are not encrypted. Anyone who can use this browser profile can read them.</li></ul>
  <div className="setting switch"><span>{persisted?'The browser has promised not to clear your memos to save space.':'The browser may clear stored data when the device runs low on space.'}</span>{!persisted&&navigator.storage?.persist&&<button type="button" className="button" onClick={async()=>{const kept=await navigator.storage.persist();setPersisted(kept);notify(kept?'Storage is now protected':'The browser declined. Keep a backup file.');}}>Protect storage</button>}</div></>;
}

function Help({showWelcome,showTips}:{showWelcome:()=>void;showTips:()=>void}){
 const answers:[string,ReactNode][]=[
  ['Where did my memo go?','Check the archive and the trash, then search. Search looks through titles, text, checklists and labels in the view you are in. If you closed the tab while writing, look in Kept drafts.'],
  ['How do I format text?',<>Use the buttons in the editor or type Markdown: <code>**bold**</code>, <code>*italic*</code>, <code>~~struck~~</code>, <code>`code`</code>, <code># Heading</code>, <code>- list</code> and <code>&gt; quote</code>.</>],
  ['Can I get an earlier version back?','Yes. Open the memo, choose Version history and restore the version you want. The current one is kept too.'],
  ['Can I use Memos without a connection?','Yes. After the first visit the app is kept in this browser, and Settings, Privacy and storage says when it is ready. Memos never needed a connection to save.'],
  ['Why do I not see my memos on another device?','Memos does not sync yet. Make a backup here and restore it in the other browser.'],
  ['What happens if I clear my browser data?','Your memos are removed with it. Keep a backup file, ideally an encrypted one.'],
  ['It says the memo was changed in another tab.','Two tabs edited the same memo. Your text stays in the editor, and you can save it as a new memo so that neither is lost.'],
 ];
 return <>{answers.map(([question,answer])=><details key={question} className="answer"><summary>{question}</summary><p>{answer}</p></details>)}<p className="soft">Both can be seen again at any time. Your memos and settings stay as they are.</p><div className="row wrap"><button type="button" className="button" onClick={showWelcome}>Show the setup again</button><button type="button" className="button" onClick={showTips}>Show the tips again</button></div></>;
}

function About({notify}:{notify:(message:string)=>void}){
 const {copy,newVersion}=useOffline(),[checking,setChecking]=useState(false);
 async function check(){
  setChecking(true);const found=await checkForUpdate();setChecking(false);
  if(found!=='new')notify(found==='current'?'You have the newest version':'Memos could not check for a new version. Try again when you are online.');
 }
 const link=(path:string,label:string)=><a href={repository+path} target="_blank" rel="noopener noreferrer">{label}</a>;
 return <><div className="about-head"><img src="./favicon.svg" width="64" height="64" alt=""/><div><p className="about-name">GoreeCloud Memos</p><p className="soft">Capture everything. Remember effortlessly.</p></div></div>
  <dl className="facts-table"><div><dt>Version</dt><dd>{build.version}</dd></div><div><dt>Channel</dt><dd>{build.channel}</dd></div><div><dt>Build</dt><dd>{build.revision}</dd></div>{build.date&&<div><dt>Built</dt><dd>{build.date}</dd></div>}<div><dt>License</dt><dd>Apache-2.0</dd></div></dl>
  <p>This is a development version. It has not been released.</p>
  {newVersion?<div className="row"><strong>A new version is ready.</strong><button type="button" className="button primary" onClick={openNewVersion}>Reload</button></div>:copy==='ready'&&<button type="button" className="button" disabled={checking} onClick={()=>void check()}>{checking?'Checking…':'Check for a new version'}</button>}
  <p className="link-row">{link('','Source on GitHub')}{link('/blob/main/docs/CHANGELOGS.md','Changes')}{link('/issues','Known issues')}{link('/releases','Updates')}{link('/blob/main/LICENSE','License')}</p>
  <p className="soft">Built with React (MIT), GoreeCloud UI (MIT) and Tesseract (Apache-2.0), which reads photos. Google Keep and Use Memos inspired features. No code or artwork from either is included, and Memos is not connected with them.</p></>;
}
