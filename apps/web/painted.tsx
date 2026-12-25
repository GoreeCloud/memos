import type {Run} from '../../core/names.ts';

// A text box can only show plain text. This is the same text drawn behind it, with links and
// matches marked, while the box itself stays an ordinary one: typing, undo and spelling are the browser's.
export function Painted({runs,current=-1}:{runs:readonly Run[];current?:number}){
 return <>{runs.map((run,i)=>{
  const names=[run.link&&'in-link '+run.link,run.typing&&'typing',run.match!==undefined&&(run.match===current?'hit now':'hit')].filter(Boolean).join(' ');
  return names?<span key={i} className={names}>{run.text}</span>:run.text;
 })}{'\u200b'}</>;
}
// Where a character of the painted text is on the screen.
export function boxAt(root:HTMLElement,offset:number):DOMRect{
 const walker=document.createTreeWalker(root,NodeFilter.SHOW_TEXT),range=document.createRange();let left=offset;
 for(let node=walker.nextNode() as Text|null;node;node=walker.nextNode() as Text|null){
  if(left<node.length){range.setStart(node,left);range.setEnd(node,left+1);return range.getBoundingClientRect();}
  left-=node.length;
 }
 return root.getBoundingClientRect();
}
