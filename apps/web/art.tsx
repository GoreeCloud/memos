// Original artwork: a small masonry board, drawn with the same paper colors as real memos.
export function BoardArt({kind}:{kind:'board'|'archive'|'trash'|'search'}){
 const line=(x:number,y:number,w:number)=><rect x={x} y={y} width={w} height="5" rx="2.5" className="art-line"/>;
 return <svg className={'art art-'+kind} viewBox="0 0 320 190" role="img" aria-hidden="true">
  <g className="art-back"><rect x="16" y="34" width="84" height="66" rx="14" className="art-sky"/><rect x="16" y="110" width="84" height="46" rx="14" className="art-plain"/><rect x="220" y="22" width="84" height="52" rx="14" className="art-moss"/><rect x="220" y="84" width="84" height="80" rx="14" className="art-iris"/>
   {line(30,52,40)}{line(30,66,54)}{line(30,80,30)}{line(30,128,48)}{line(234,42,36)}{line(234,102,52)}{line(234,116,40)}{line(234,130,50)}</g>
  <g className="art-front"><path d="M124 22h72a16 16 0 0 1 16 16v88l-34 34h-54a16 16 0 0 1-16-16V38a16 16 0 0 1 16-16z" className="art-main"/><path d="M212 126h-20a14 14 0 0 0-14 14v20z" className="art-fold"/>
   {kind==='archive'?<path d="M136 66h48v14h-48zM140 80v30h40V80M153 92h14" className="art-ink"/>:kind==='trash'?<path d="M138 68h44M152 68v-7h16v7M143 68l3 42h28l3-42M155 80v18M165 80v18" className="art-ink"/>:kind==='search'?<g className="art-ink"><circle cx="156" cy="82" r="17"/><path d="m169 95 14 14"/></g>:<><path d="m127 56 5 5 9-10M127 82l5 5 9-10" className="art-ink"/>{line(151,54,42)}{line(151,80,32)}{line(127,108,62)}{line(127,122,40)}</>}</g>
 </svg>;
}
