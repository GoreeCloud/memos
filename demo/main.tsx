import {useEffect,useState} from 'react';
import {createRoot} from 'react-dom/client';
import '@goreecloud/ui/tokens.css';
import '../apps/web/style.css';
import './style.css';
import {MasonryBoard} from '../apps/web/masonry-board.tsx';
import {Highlight} from '../apps/web/rich-text.tsx';
import {visible,type Memo,type Status} from '../core/model.ts';
import {addSample,changeSample,sampleMemos} from './model.ts';

function Demo(){
 const [rows,setRows]=useState(sampleMemos),[query,setQuery]=useState(''),[view,setView]=useState<Status>('active');
 const [title,setTitle]=useState(''),[body,setBody]=useState(''),[editing,setEditing]=useState<Memo|null>(null);
 const [message,setMessage]=useState(''),[dark,setDark]=useState(()=>matchMedia('(prefers-color-scheme: dark)').matches);
 useEffect(()=>{document.documentElement.dataset.gcTheme=dark?'dark':'light';},[dark]);
 const clear=()=>{setEditing(null);setTitle('');setBody('');};
 const reset=()=>{setRows(sampleMemos());setQuery('');setView('active');clear();setMessage('Sample workspace reset.');};
 const change=(memo:Memo,patch:Parameters<typeof changeSample>[3])=>{
  try{setRows(changeSample(rows,memo.id,memo.revision,patch,new Date().toISOString()));setMessage('Sample memo updated.');}catch(error){setMessage(String(error));}
 };
 const save=()=>{
  try{const now=new Date().toISOString();setRows(editing?changeSample(rows,editing.id,editing.revision,{title,body},now):addSample(rows,title,body,crypto.randomUUID(),now));clear();setMessage('Sample memo saved.');}catch(error){setMessage(error instanceof Error?error.message:String(error));}
 };
 const edit=(memo:Memo)=>{setEditing(memo);setTitle(memo.title);setBody(memo.body);document.getElementById('demo-title')?.focus();};
 return <main className="demo-shell">
  <header className="demo-header"><div><p className="soft">Interactive development preview</p><h1>Memos <span>Demo</span></h1></div><div className="row wrap"><button className="button" onClick={()=>setDark(!dark)}>{dark?'Light theme':'Dark theme'}</button><button className="button" onClick={reset}>Reset demo</button></div></header>
  <p className="demo-notice">Explore fictional notes, checklists and pinning. No account, no real workspace, no sync or persistent memo storage. Changes disappear on reload. Use invented text only. This preview is not the complete Memos app.</p>
  <section aria-label="Create or edit sample memo" className="demo-editor"><h2>{editing?'Edit sample memo':'New sample memo'}</h2>
   <form onSubmit={e=>{e.preventDefault();save();}}><label htmlFor="demo-title">Title</label><input id="demo-title" maxLength={240} value={title} onChange={e=>setTitle(e.target.value)}/><label htmlFor="demo-body">Note</label><textarea id="demo-body" maxLength={2000} rows={3} value={body} onChange={e=>setBody(e.target.value)}/><div className="row wrap"><button className="button primary" type="submit">Save sample</button>{editing&&<button className="button" type="button" onClick={clear}>Cancel edit</button>}</div></form>
  </section>
  <div className="demo-tools"><label>Search sample memos<input type="search" maxLength={120} value={query} onChange={e=>setQuery(e.target.value)}/></label><div className="row wrap" role="group" aria-label="Board view"><button className="button" aria-pressed={view==='active'} onClick={()=>setView('active')}>Board</button><button className="button" aria-pressed={view==='archived'} onClick={()=>setView('archived')}>Archive</button></div></div>
  <p role="status" className="demo-status">{message}</p>
  {visible(rows,query,view).length===0?<p>No matching sample memos.</p>:<MasonryBoard memos={visible(rows,query,view)} label="Sample memos" minTile={()=>245} layoutKey="demo" estimate={()=>220} render={memo=><article className={'tile paper-'+memo.color+' demo-tile'}><h3><Highlight text={memo.title||'Untitled memo'} query={query}/></h3><p className="demo-body"><Highlight text={memo.body} query={query}/></p>{memo.items.map(item=><label className="row" key={item.id}><input type="checkbox" checked={item.done} disabled={memo.status!=='active'} onChange={()=>change(memo,{items:memo.items.map(x=>x.id===item.id?{...x,done:!x.done}:x)})}/>{item.text}</label>)}<div className="row wrap">{memo.status==='active'?<><button className="button quiet" onClick={()=>edit(memo)}>Edit</button><button className="button quiet" aria-pressed={memo.pinned} onClick={()=>change(memo,{pinned:!memo.pinned})}>{memo.pinned?'Unpin':'Pin'}</button><button className="button quiet" onClick={()=>change(memo,{status:'archived'})}>Archive</button></>:<button className="button quiet" onClick={()=>change(memo,{status:'active'})}>Restore</button>}</div></article>}/>}
 </main>;
}
createRoot(document.getElementById('root')!).render(<Demo/>);
// Only a loopback-root preview may install the development worker. Public registration
// requires a separately approved, explicitly bound origin; do not install on production.
if(import.meta.env.PROD&&location.hostname==='127.0.0.1'&&location.pathname==='/'&&'serviceWorker' in navigator){
 void navigator.serviceWorker.register('./sw.js',{scope:'./',updateViaCache:'none'}).catch(()=>{/* the online preview still works */});
}
