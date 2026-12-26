import {useMemo,useState,type KeyboardEvent,type PointerEvent} from 'react';
import {dateOf,dayOf,summarize,toTable,type Bar,type Feature,type Period,type Problem,type Speed} from '../../core/analytics.ts';
import {deleteNumbers,setCounting,useAnalytics} from './analytics.ts';
import {saveFile} from './export-dialog.tsx';
import {Icon} from './icons.tsx';

const short=new Intl.DateTimeFormat('en-US',{month:'short',day:'numeric'}),dated=new Intl.DateTimeFormat('en-US',{month:'short',day:'numeric',year:'numeric'}),long=new Intl.DateTimeFormat('en-US',{weekday:'long',month:'long',day:'numeric'}),full=new Intl.DateTimeFormat('en-US',{dateStyle:'long'});
const number=(value:number)=>value.toLocaleString('en-US'),memos=(count:number)=>number(count)+(count===1?' memo':' memos');
const periods:[Period,string,string][]=[['week','Week','in the last 7 days'],['month','4 weeks','in the last 4 weeks'],['year','Year','in the last 52 weeks']];
const uses:[Feature,string][]=[['ticked','Items ticked off'],['searches','Searches'],['checklists','Checklists made'],['pinned','Memos pinned'],['links','Links added'],['files','Exports and backups']];
const speedNames:[Speed,string][]=[['opening','Opening'],['saving','Saving'],['searching','Searching']];
const problemNames:Record<Problem,string>={saving:'while saving',opening:'while opening your memos',files:'with an export or backup',other:'elsewhere in the app'};
const meanings:[string,string][]=[
 ['Memos written','New memos. Changes to a memo, imported notes and restored backups are not counted.'],
 ['Items ticked off','Checklist items marked as done. Taking a tick back changes nothing.'],
 ['Searches','Times you searched your memos. Typing and correcting is one search. The words are never kept.'],
 ['Checklists made','Memos that got their first checklist items.'],
 ['Memos pinned','Times a memo was pinned, one by one or several at once.'],
 ['Links added','Links to another memo that were saved.'],
 ['Exports and backups','Exports and backups that were made. The numbers are not part of them.'],
 ['Opening','From opening the page until your first memos are there.'],
 ['Saving','From saving or changing a memo until the board shows it.'],
 ['Searching','From the last letter until the matches are there.'],
 ['Problems','Times a save, an opening, an export or something else failed. Only the kind is kept.'],
];
const says=(ms:number|null,seconds:boolean):[string,string]=>ms===null?['–','']:ms>=(seconds?95:1000)?[(ms/1000).toFixed(1),'s']:ms>=100?[String(Math.round(ms/10)*10),'ms']:[String(Math.max(1,Math.round(ms))),'ms'];

export function CountingSwitch({notify}:{notify:(message:string)=>void}){
 const {consent}=useAnalytics();
 return <label className="setting switch counting"><span>Count how I use Memos</span><input type="checkbox" role="switch" checked={consent.on} onChange={event=>{const on=event.target.checked;notify(!setCounting(on)?'The browser did not keep this choice.':on?'Counting is on':'Counting is off');}}/></label>;
}

export function AnalyticsSetting({notify}:{notify:(message:string)=>void}){
 const {consent,days}=useAnalytics(),list=(title:string,icon:'check'|'close',lines:string[])=><div><h3>{title}</h3><ul>{lines.map(line=><li key={line}><Icon name={icon} size={18}/><span>{line}</span></li>)}</ul></div>;
 return <><CountingSwitch notify={notify}/>
  {(consent.on||days.length>0)&&<a className="button" href="#/settings/analytics"><Icon name="chart" size={18}/>See your numbers</a>}
  <p>See which features you use and how quick Memos is. {!consent.on&&'It is off, and nothing is counted until you turn it on.'}</p>
  <div className="numbers-rules">{list('Counted each day','check',['Memos, checklists and links you make','Items ticked off, searches and pins','Exports and backups','How long opening, saving and searching take','Problems, by kind'])}
   {list('Never kept','close',['Titles, text, labels or search words','Which memo, or the time of day','Anything that says who you are'])}</div>
  <p className="soft">The numbers stay in this browser for one year and are never sent. Turn it off or delete them at any time.</p></>;
}

const named=({from,to}:Bar)=>from===to?long.format(dateOf(from)):short.format(dateOf(from))+' to '+short.format(dateOf(to));
function Columns({bars,label}:{bars:readonly Bar[];label:string}){
 const [at,setAt]=useState<number|null>(null),most=Math.max(1,...bars.map(bar=>bar.count)),peak=bars.map(bar=>bar.count).lastIndexOf(most),shown=at===null?null:bars[at];
 const point=(event:PointerEvent<HTMLDivElement>)=>{const box=event.currentTarget.getBoundingClientRect();setAt(Math.max(0,Math.min(bars.length-1,Math.floor((event.clientX-box.left)/box.width*bars.length))));};
 const keys=(event:KeyboardEvent)=>{
  const now=at??bars.length-1,next={ArrowLeft:now-1,ArrowRight:now+1,Home:0,End:bars.length-1}[event.key];
  if(event.key==='Escape')setAt(null);if(next===undefined)return;event.preventDefault();setAt(Math.max(0,Math.min(bars.length-1,next)));
 };
 const middle=Math.floor((bars.length-1)/2),share=shown?(at!+.5)/bars.length*100:0;
 return <div className="numbers-plot">
  <div className="numbers-columns" role="img" aria-label={label} tabIndex={0} data-count={bars.length} onPointerMove={point} onPointerDown={point} onPointerLeave={event=>{if(event.pointerType==='mouse')setAt(null);}} onBlur={()=>setAt(null)} onKeyDown={keys}>
   {bars.map((bar,i)=><span key={bar.from} data-at={i===at||undefined}>{bar.count>0&&<i style={{height:bar.count/most*82+'%'}}/>}{i===peak&&bar.count>0&&!shown&&<b style={{bottom:`calc(${bar.count/most*82}% + 5px)`}}>{number(bar.count)}</b>}</span>)}</div>
  {shown&&<div className="numbers-hint" style={share>70?{right:`calc(${100-share}% + 14px)`}:{left:`calc(${share}% + 14px)`}}><strong>{memos(shown.count)}</strong>{named(shown)}</div>}
  <div className="numbers-axis" aria-hidden="true"><span>{(bars.length===52?dated:short).format(dateOf(bars[0].from))}</span><span>{short.format(dateOf(bars[middle].from))}</span><span>{bars.length===52?'This week':'Today'}</span></div>
  <div className="unseen"><table><caption>{label}</caption><thead><tr><th>When</th><th>Memos written</th></tr></thead><tbody>{bars.filter(bar=>bar.count>0).map(bar=><tr key={bar.from}><td>{named(bar)}</td><td>{bar.count}</td></tr>)}</tbody></table></div></div>;
}

export function AnalyticsPage({notify,ask}:{notify:(message:string)=>void;ask:(question:{title:string;body:string;action:string;danger:boolean;run:()=>void})=>void}){
 const {consent,days}=useAnalytics(),[period,setPeriod]=useState<Period>('month'),today=dayOf(new Date());
 const all=useMemo(()=>summarize(days,period,today),[days,period,today]),written=all.counts.memos,[,,span]=periods.find(([id])=>id===period)!;
 const since=consent.since&&consent.since>all.from?'since '+full.format(dateOf(consent.since)):span;
 const ranked=uses.map(([id,name])=>({id,name,count:all.counts[id]})).sort((a,b)=>b.count-a.count),most=Math.max(1,ranked[0].count);
 const begun=consent.since&&full.format(dateOf(consent.since)),failures=(Object.keys(problemNames) as Problem[]).filter(kind=>all.problems[kind]>0);
 return <div className="numbers">
  <header className="numbers-field"><div className="numbers-top"><a className="icon-button" href="#/settings" aria-label="Back to Settings" title="Back to Settings"><Icon name="arrowLeft" size={24}/></a><h1>Analytics</h1>
   <fieldset className="segments" aria-label="Period">{periods.map(([id,name])=><label key={id}><input type="radio" name="numbers-period" checked={period===id} onChange={()=>setPeriod(id)}/><span>{name}</span></label>)}</fieldset></div>
   <div className="numbers-main"><p className="numbers-big"><strong>{number(written)}</strong><span>{written===1?'memo written':'memos written'}<small>{since}</small></span></p>
    <Columns key={period} bars={all.bars} label={`${memos(written)} written ${since}, by ${period==='year'?'week':'day'}`}/></div></header>
  <div className="numbers-body"><section aria-labelledby="numbers-used"><h2 id="numbers-used">What you use</h2><ul className="numbers-rows">{ranked.map(({id,name,count})=><li key={id}><span>{name}</span><b>{number(count)}</b><i style={{width:count/most*100+'%'}} data-none={!count||undefined}/></li>)}</ul></section>
   <section aria-labelledby="numbers-speed"><h2 id="numbers-speed">How Memos is doing</h2><dl className="numbers-speed">{speedNames.map(([id,name])=>{const [value,unit]=says(all.typical[id],id==='opening');return <div key={id}><dt>{name}</dt><dd>{value}{unit&&<small>{unit}</small>}</dd></div>;})}<div><dt>Problems</dt><dd>{number(all.trouble)}</dd></div></dl>
    {failures.length>0&&<p className="soft">Problems: {failures.map(kind=>number(all.problems[kind])+' '+problemNames[kind]).join(', ')}.</p>}
    <p className="soft">Typical times: half were quicker, half were slower.</p>
    <details className="numbers-meaning"><summary>What each number means<Icon name="chevronDown" size={18}/></summary><dl>{meanings.map(([name,meaning])=><div key={name}><dt>{name}</dt><dd>{meaning}</dd></div>)}</dl></details></section>
   <section className="numbers-own" aria-label="Your numbers"><CountingSwitch notify={notify}/><div className="row wrap"><button type="button" className="button" disabled={!days.length} onClick={()=>{saveFile(toTable(days),'goreecloud-memos-analytics.csv','text/csv');notify('Numbers saved to a file');}}><Icon name="download" size={18}/>Save as a file</button>
    <button type="button" className="button" disabled={!days.length} onClick={()=>ask({title:'Delete these numbers?',body:`Everything counted since ${begun||'the start'} is removed. Your memos stay. This cannot be undone.`+(consent.on?' Counting stays on and starts again from zero.':''),action:'Delete numbers',danger:true,run:()=>{deleteNumbers();notify('Numbers deleted');}})}><Icon name="trash" size={18}/>Delete numbers</button></div>
    <p className="soft">{consent.on?`Counting since ${begun}.`:days.length?`Counting is off. The numbers up to ${full.format(dateOf(consent.until||days.at(-1)!.day))} are still here.`:'Counting is off, and there are no numbers.'} Kept in this browser for one year, never sent, and not part of your backups.</p></section></div></div>;
}
