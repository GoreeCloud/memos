import {useLayoutEffect,useRef,type ReactNode} from 'react';
// A native modal dialog: the browser provides the focus trap, Escape and the inert page behind it.
export function Dialog({label,className,onDismiss,children}:{label:string;className?:string;onDismiss:()=>void;children:ReactNode}){
 const ref=useRef<HTMLDialogElement>(null),pressed=useRef(false);
 // Opened before the owner's own layout effects run, so they can measure what is inside.
 useLayoutEffect(()=>{
  const dialog=ref.current!,before=document.activeElement as HTMLElement|null;
  dialog.showModal();
  dialog.querySelector<HTMLElement>('[data-autofocus]')?.focus();
  return ()=>{dialog.close();if(before?.isConnected)before.focus({preventScroll:true});};
 },[]);
 return <dialog ref={ref} className={className} aria-label={label} onCancel={event=>{if(event.target!==event.currentTarget)return;/* a file picker inside that was closed */event.preventDefault();onDismiss();}}
  onPointerDown={event=>{pressed.current=event.target===ref.current;}} onClick={event=>{if(pressed.current&&event.target===ref.current)onDismiss();}}>{children}</dialog>;
}
export function Confirm({title,body,action,danger,onConfirm,onCancel}:{title:string;body:string;action:string;danger?:boolean;onConfirm:()=>void;onCancel:()=>void}){
 return <Dialog label={title} className="confirm" onDismiss={onCancel}><div className="confirm-body"><h2>{title}</h2><p>{body}</p><div className="row end"><button type="button" className="button" onClick={onCancel} data-autofocus>Cancel</button><button type="button" className={'button '+(danger?'danger':'primary')} onClick={onConfirm}>{action}</button></div></div></Dialog>;
}
