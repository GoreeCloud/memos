// Measures the built app in a real Chrome with many made-up memos.
// Usage: npm run build && node e2e/speed.mjs [memos] [samples] [slower]   "slower" slows the processor, 4 is close to a mid-range phone.
import http from 'node:http';
import {createRequire} from 'node:module';
import {readFile} from 'node:fs/promises';
import {cpus} from 'node:os';
import {extname,join,normalize} from 'node:path';

const [count=50_000,samples=40,slower=1]=process.argv.slice(2).map(Number),root=process.env.MEMOS_DIST??'dist';
const {chromium}=createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE??'playwright-core');
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml','.png':'image/png','.ico':'image/x-icon','.webmanifest':'application/manifest+json'};
const server=http.createServer(async(request,response)=>{
 const path=normalize(new URL(request.url,'http://local').pathname).replace(/^(\.\.[/\\])+/,'');
 try{const body=await readFile(join(root,path==='/'?'index.html':path));response.writeHead(200,{'content-type':types[extname(path)||'.html']??'application/octet-stream'}).end(body);}catch{response.writeHead(404).end();}
});
await new Promise(done=>server.listen(0,'127.0.0.1',done));
const browser=await chromium.launch(process.env.CHROME_PATH?{executablePath:process.env.CHROME_PATH}:{channel:'chrome'}),context=await browser.newContext({viewport:{width:1280,height:860}});
context.setDefaultTimeout(120_000);const page=await context.newPage(),origin=`http://127.0.0.1:${server.address().port}/`;
await page.addInitScript(()=>localStorage.setItem('goreecloud-memos-preferences',JSON.stringify({welcomed:true,tipsOff:true})));
await page.goto(origin);await page.locator('.empty,.tile').first().waitFor();
await page.evaluate(async count=>{
 const words='amber basket candle desert ember forest garden harbor island jacket kettle ladder meadow needle orchard pepper quarry ribbon saddle timber umbrella velvet window yellow zipper'.split(' ');
 const db=await new Promise(done=>{const request=indexedDB.open('goreecloud-memos-development');request.onsuccess=()=>done(request.result);});
 for(let from=0;from<count;from+=5000){
  const tx=db.transaction(['memos','history'],'readwrite'),memos=tx.objectStore('memos'),history=tx.objectStore('history');
  for(let i=from;i<Math.min(count,from+5000);i++){
   const word=n=>words[(i*7+n*n*3+n)%words.length],text=length=>Array.from({length},(_,n)=>word(n)).join(' ');
   const row={id:'m-'+i,title:`Memo ${i} ${word(1)}`,body:i%3?text(8+i%60)+(i%10?'':` [[memo:m-${(i*13)%count}]]`):'',items:i%3?[]:Array.from({length:3+i%6},(_,n)=>({id:'i'+n,text:word(n)+' '+n,done:n%2===0})),labels:i%2?['group '+i%40]:[],color:['neutral','iris','moss','sand','sky','rose'][i%6],pinned:i<2,status:i%25===24?'archived':'active',revision:1,updatedAt:new Date(Date.UTC(2026,10,1)-i*600_000).toISOString()};
   memos.put(row);history.put(row);
  }
  await new Promise((done,failed)=>{tx.oncomplete=done;tx.onabort=()=>failed(tx.error);});
 }
 db.close();
},count);
if(slower>1)await (await context.newCDPSession(page)).send('Emulation.setCPUThrottlingRate',{rate:slower});
const results={},add=(name,ms)=>(results[name]??=[]).push(ms);
// Times in the page itself: from the action until the wanted state has been painted.
await page.addInitScript(()=>{window.timed=async(act,ready)=>{const start=performance.now();await act();while(!ready())await new Promise(requestAnimationFrame);await new Promise(done=>requestAnimationFrame(()=>setTimeout(done)));return performance.now()-start;};
 window.type=(input,value)=>{Object.getOwnPropertyDescriptor(Object.getPrototypeOf(input),'value').set.call(input,value);input.dispatchEvent(new Event('input',{bubbles:true}));};});
// The first opening after so many memos came in does not know yet which ones to show first. The counts in the menu come with the last memo.
for(let i=0;i<6;i++){const start=Date.now(),once=i?'':', first time';await page.goto(origin+'?'+i);await page.locator('.tile').first().waitFor();add('open the board'+once,Date.now()-start);await page.locator('.rail small').first().waitFor();add('whole board there'+once,Date.now()-start);}
await page.waitForTimeout(500);
const terms=['forest','kettle meadow','memo 4','zipper','no such words','garden harbor','e','ribbon','group 7','memo 1234'];
for(let i=0;i<samples;i++)add('search',await page.evaluate(async term=>{
 const input=document.querySelector('.topbar input'),wanted=term.toLowerCase();
 const ms=await timed(()=>type(input,term),()=>document.querySelector('.empty')||[...document.querySelectorAll('.tile')].every(tile=>tile.textContent.toLowerCase().includes(wanted))&&document.querySelector('.tile mark'));
 await timed(()=>type(input,''),()=>!document.querySelector('.tile mark')&&document.querySelector('.tile'));return ms;
},terms[i%terms.length]));
for(let i=0;i<samples;i++)add('tick an item',await page.evaluate(async()=>{const box=document.querySelector('.tile-items input:not(:disabled)'),name=box.closest('.tile').querySelector('.tile-open').dataset.memo,meta=()=>document.querySelector(`[data-memo="${name}"]`).closest('.tile').querySelector('.tile-meta span')?.textContent,before=meta();return timed(()=>box.click(),()=>meta()!==before);}));
for(let i=0;i<samples;i++){
 const mark='Edited '+i+' ',title=page.locator('.tile-open').nth(2);
 add('open a memo',await page.evaluate(()=>timed(()=>document.querySelectorAll('.tile-open')[2].click(),()=>document.querySelector('.editor-body'))));
 add('type a letter',await page.evaluate(mark=>timed(()=>type(document.querySelector('.editor-body'),mark+'text'),()=>document.querySelector('.editor-status').textContent.includes('draft')),mark));
 add('save a memo',await page.evaluate(mark=>timed(()=>document.querySelector('.editor .primary').click(),()=>!document.querySelector('.editor')&&[...document.querySelectorAll('.tile-body')].some(body=>body.textContent.includes(mark))),mark));
 void title;
}
const at=(rows,p)=>Math.round(rows[Math.min(rows.length-1,Math.ceil(rows.length*p)-1)]);
console.log(JSON.stringify({memos:count,samples,slower,processor:cpus()[0].model+' × '+cpus().length,browser:browser.version(),ms:Object.fromEntries(Object.entries(results).map(([name,rows])=>{rows.sort((a,b)=>a-b);return [name,{median:at(rows,.5),p95:at(rows,.95),worst:Math.round(rows.at(-1))}];}))},null,1));
await browser.close();server.close();
