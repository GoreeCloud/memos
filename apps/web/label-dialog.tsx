import {useMemo,useState} from 'react';
import type {Memo} from '../../core/model.ts';
import {labelCounts,planLabel} from '../../core/labels.ts';
import {Dialog} from './dialog.tsx';
import {Icon} from './icons.tsx';

const count=(n:number)=>n+(n===1?' memo':' memos');
export function LabelDialog({from,memos,onApply,onCancel}:{from:string;memos:readonly Memo[];onApply:(to:string,merge:boolean,memos:number)=>void;onCancel:()=>void}){
 const [typed,setTyped]=useState(from),plan=useMemo(()=>planLabel(memos,from,typed),[memos,from,typed]);
 const all=useMemo(()=>labelCounts(memos),[memos]),others=all.filter(label=>label.name!==from),affected=plan.kind==='none'?all.find(label=>label.name===from)?.count??0:plan.memos;
 const aside=plan.kind!=='none'&&plan.aside?', '+(plan.aside===affected?'all':plan.aside)+' of them in the archive or the trash':'';
 return <Dialog label={`Rename or merge “${from}”`} className="confirm" onDismiss={onCancel}><form className="confirm-body" onSubmit={event=>{event.preventDefault();if(plan.kind!=='none')onApply(plan.to,plan.kind==='merge',plan.memos);}}>
  <h2>Rename or merge “{from}”</h2>
  <input className="name-field" type="text" aria-label="Name of the label" data-autofocus maxLength={80} autoComplete="off" value={typed} onFocus={event=>event.target.select()} onChange={event=>setTyped(event.target.value)}/>
  {others.length>0&&<fieldset className="merge-into"><legend>Or merge into</legend><div>{others.map(label=>{const on=plan.kind==='merge'&&plan.to===label.name;return <button key={label.name} type="button" aria-pressed={on} onClick={()=>setTyped(on?from:label.name)}><span>{label.name}</span><small aria-label={count(label.count)}>{label.count}</small></button>;})}</div></fieldset>}
  <p className={'dialog-note'+(plan.kind==='merge'?' marked':'')} role="status"><Icon name="info" size={plan.kind==='merge'?20:18}/><span>{plan.kind==='merge'?`You already have “${plan.to}”. Both become one label, on ${count(affected)}${aside}.`:affected===1?'1 memo changes'+aside+'.':count(affected)+' change together'+aside+'.'}</span></p>
  <div className="row end"><button type="button" className="button" onClick={onCancel}>Cancel</button><button type="submit" className="button primary" disabled={plan.kind==='none'}>{plan.kind==='merge'?'Merge':'Rename'}</button></div>
 </form></Dialog>;
}
