import {performance} from 'node:perf_hooks';
import {blank,create,visible} from './model.ts';
import {buildLinkIndex,relatedMemos} from './links.ts';

// Synthetic in-memory domain benchmark. No browser, disk or network claims.
const count=50000;
const memos=Array.from({length:count},(_,i)=>create({...blank(),title:'Synthetic memo '+i,body:'Synthetic reference material '+(i%1000)+' '+(i?'[[memo:m-'+(i-1)+']]':''),labels:['group-'+(i%20),'topic-'+(i%100)]},'m-'+i,'2026-12-15T08:00:00Z'));
const measure=(fn:(i:number)=>unknown,n:number)=>{
 const samples:number[]=[];
 for(let i=0;i<5;i++)fn(i);
 for(let i=0;i<n;i++){const start=performance.now();fn(i);samples.push(performance.now()-start);}
 samples.sort((a,b)=>a-b);
 return {n,median_ms:+samples[Math.floor(n/2)].toFixed(2),p95_ms:+samples[Math.ceil(n*.95)-1].toFixed(2),max_ms:+samples[n-1].toFixed(2)};
};
const graph=buildLinkIndex(memos);
console.log(JSON.stringify({count,node:process.version,search:measure(i=>visible(memos,'material '+(i%1000),'active'),40),link_index:measure(()=>buildLinkIndex(memos),20),related:measure(i=>relatedMemos(graph,'m-'+(i*97)),40),broad_search:measure(()=>visible(memos,'synthetic','active'),20),scope:'in-memory synthetic Node; no browser or disk timing'},null,2));
