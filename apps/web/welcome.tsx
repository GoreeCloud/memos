import {useState} from 'react';
import type {Preferences} from '../../core/preferences.ts';
import {Dialog} from './dialog.tsx';
import {BoardArt} from './art.tsx';

export function Welcome({preferences,change,onDone,openKeep}:{preferences:Preferences;change:(patch:Partial<Preferences>)=>void;onDone:()=>void;openKeep:()=>void}){
 const [step,setStep]=useState(0);
 const pick=<K extends 'theme'|'tileSize'>(key:K,options:[Preferences[K],string][],label:string)=><fieldset className="setting choice"><legend>{label}</legend><div className="segments">{options.map(([value,name])=><label key={value}><input type="radio" name={'welcome-'+key} checked={preferences[key]===value} onChange={()=>change({[key]:value} as Partial<Preferences>)}/><span>{name}</span></label>)}</div></fieldset>;
 return <Dialog label="Welcome to Memos" className="welcome" onDismiss={onDone}><div className="welcome-body">
  {step===0&&<><BoardArt kind="board"/><h2>Capture everything.<br/>Remember effortlessly.</h2><p>Write a thought, a list or a link, and it takes its place on your board.</p></>}
  {step===1&&<><h2>Make it yours</h2><p>The board behind this window changes as you choose. You can change it again in Settings.</p>{pick('theme',[['system','Match device'],['light','Light'],['dark','Dark']],'Theme')}{pick('tileSize',[['compact','Narrow'],['comfortable','Medium'],['wide','Wide']],'Memo width')}</>}
  {step===2&&<><h2>Your memos stay here</h2><p>They are kept in this browser on this device. There is no account, and nothing is sent anywhere.</p><p>They do not sync yet, and clearing your browser data removes them, so make a backup now and then in Settings.</p><button type="button" className="button" onClick={openKeep}>Import from Google Keep</button></>}
  <div className="welcome-foot"><span className="steps-dots" role="img" aria-label={`Step ${step+1} of 3`}>{[0,1,2].map(i=><i key={i} data-on={i===step}/>)}</span><span className="row">{step>0?<button type="button" className="button quiet" onClick={()=>setStep(step-1)}>Back</button>:<button type="button" className="button quiet" onClick={onDone}>Skip</button>}<button type="button" className="button primary" data-autofocus onClick={()=>step<2?setStep(step+1):onDone()}>{step<2?'Next':'Start writing'}</button></span></div>
 </div></Dialog>;
}
