import {Fragment,type ReactNode} from 'react';
import {parseMarkdown,splitMatches,type Inline} from '../../core/markdown.ts';

type Props={source:string;query?:string;memoTitle:(id:string)=>string|null;openMemo:(id:string)=>void};

export function Highlight({text,query=''}:{text:string;query?:string}){
 return <>{splitMatches(text,query).map((part,i)=>part.match?<mark key={i}>{part.text}</mark>:<Fragment key={i}>{part.text}</Fragment>)}</>;
}

export function RichText({source,query,memoTitle,openMemo}:Props){
 const inline=(nodes:readonly Inline[]):ReactNode=>nodes.map((node,i)=>{
  switch(node.kind){
   case 'text':return <Highlight key={i} text={node.text} query={query}/>;
   case 'code':return <code key={i}><Highlight text={node.text} query={query}/></code>;
   case 'strong':return <strong key={i}>{inline(node.children)}</strong>;
   case 'em':return <em key={i}>{inline(node.children)}</em>;
   case 'strike':return <s key={i}>{inline(node.children)}</s>;
   case 'link':return <a key={i} href={node.href} target="_blank" rel="noopener noreferrer">{inline(node.children)}</a>;
   case 'memo':{
    const title=memoTitle(node.id);
    return title===null?<span key={i} className="memo-link missing">Memo not available</span>:
     <a key={i} href={'#memo-'+node.id} className="memo-link" onClick={event=>{event.preventDefault();openMemo(node.id);}}>{title}</a>;
   }
  }
 });
 const lines=(rows:readonly Inline[][])=>rows.map((row,i)=><Fragment key={i}>{i>0&&<br/>}{inline(row)}</Fragment>);
 return <div className="rich">{parseMarkdown(source).map((block,i)=>{
  switch(block.kind){
   // Memo headings sit below the page and memo titles in the document outline.
   case 'heading':return <p key={i} role="heading" aria-level={block.level+3} className={'h'+block.level}>{inline(block.children)}</p>;
   case 'paragraph':return <p key={i}>{lines(block.lines)}</p>;
   case 'quote':return <blockquote key={i}>{lines(block.lines)}</blockquote>;
   case 'code':return <pre key={i}><code>{block.text}</code></pre>;
   case 'rule':return <hr key={i}/>;
   case 'list':{
    const items=block.items.map((item,j)=><li key={j} data-depth={item.depth}>{inline(item.children)}</li>);
    return block.ordered?<ol key={i} start={block.start}>{items}</ol>:<ul key={i}>{items}</ul>;
   }
  }
 })}</div>;
}
