import {useSyncExternalStore} from 'react';

export type OfflineState={
 // 'unavailable' covers the development server, old browsers and pages without HTTPS.
 copy:'unavailable'|'saving'|'ready'|'failed';
 newVersion:boolean;
};
let state:OfflineState={copy:'unavailable',newVersion:false},registration:ServiceWorkerRegistration|undefined,asked=false,checked=0;
const listeners=new Set<()=>void>();
const set=(patch:Partial<OfflineState>)=>{state={...state,...patch};listeners.forEach(listener=>listener());};
const HOUR=3_600_000;

export function startOffline():void{
 if(!import.meta.env.PROD||!('serviceWorker' in navigator))return;
 set({copy:'saving'});
 // Another tab may switch this page to the new version. It keeps running until it is reloaded.
 let controlled=!!navigator.serviceWorker.controller;
 navigator.serviceWorker.addEventListener('controllerchange',()=>{
  if(asked)location.reload();else if(controlled)set({newVersion:true});
  controlled=true;
 });
 navigator.serviceWorker.register('./sw.js',{updateViaCache:'none'}).then(found=>{
  registration=found;checked=Date.now();
  if(found.active)set({copy:'ready',newVersion:state.newVersion||!!found.waiting});
  watch(found.installing);found.addEventListener('updatefound',()=>watch(found.installing));
 },()=>set({copy:'failed'}));
 void navigator.serviceWorker.ready.then(()=>set({copy:'ready'}));
 document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='visible'&&Date.now()-checked>HOUR)void checkForUpdate();});
}

function watch(worker:ServiceWorker|null):void{
 worker?.addEventListener('statechange',()=>{
  if(worker.state==='installed'&&registration?.active&&registration.active!==worker)set({newVersion:true});
  else if(worker.state==='activated')set({copy:'ready'});
  else if(worker.state==='redundant'&&!registration?.active)set({copy:'failed'});
 });
}

export async function checkForUpdate():Promise<'new'|'current'|'offline'>{
 if(!registration)return 'offline';
 checked=Date.now();
 try{
  const found=await registration.update(),worker=found.installing;
  if(worker)await new Promise<void>(resolve=>{const done=()=>{if(worker.state!=='installing'){worker.removeEventListener('statechange',done);resolve();}};worker.addEventListener('statechange',done);done();});
  return found.waiting||state.newVersion?'new':'current';
 }catch{return 'offline';}
}

export function openNewVersion():void{
 asked=true;
 if(registration?.waiting)registration.waiting.postMessage('use-new-version');else location.reload();
}

export const useOffline=():OfflineState=>useSyncExternalStore(listener=>{listeners.add(listener);return ()=>listeners.delete(listener);},()=>state);
