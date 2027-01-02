// Runs the built app in a real browser, Chrome unless MEMOS_BROWSER says firefox or webkit. Usage: npm run build && npm run e2e
import {test,before,after,beforeEach,afterEach} from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {createRequire} from 'node:module';
import {mkdir,readFile} from 'node:fs/promises';
import {extname,join,normalize} from 'node:path';
import {contextOptions,isChrome,isHarmless,isWebKit,launch} from './browser.mjs';

const require=createRequire(import.meta.url);
// In WebKit the screenshot tool adds a style of its own, which the page rightly refuses.
const root=process.env.MEMOS_DIST??'dist',shots=isWebKit?undefined:process.env.MEMOS_SHOTS;
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml','.png':'image/png','.ico':'image/x-icon','.webmanifest':'application/manifest+json'};
let server,browser,origin,context,page,problems,requests;

before(async()=>{
 server=http.createServer(async(request,response)=>{
  const path=normalize(new URL(request.url,'http://local').pathname).replace(/^(\.\.[/\\])+/,'');
  try{const body=await readFile(join(root,path==='/'?'index.html':path));response.writeHead(200,{'content-type':types[extname(path)||'.html']??'application/octet-stream'}).end(body);}
  catch{response.writeHead(404).end();}
 });
 await new Promise(done=>server.listen(0,'127.0.0.1',done));
 origin=`http://127.0.0.1:${server.address().port}/`;
 browser=await launch();
 if(shots)await mkdir(shots,{recursive:true});
});
after(async()=>{await browser?.close();server?.close();});
beforeEach(async()=>open());
afterEach(async()=>{
 await context.close();
 assert.deepEqual(problems,[],'the page reported errors');
 assert.deepEqual(requests.filter(url=>!url.startsWith(origin)&&!/^(blob|data):/.test(url)),[],'the app contacted another site');
});

async function open(options={},preferences={welcomed:true,tipsOff:true}){
 await context?.close();problems=[];requests=[];
 context=await browser.newContext(contextOptions({viewport:{width:1280,height:860},acceptDownloads:true,...options}));
 context.setDefaultTimeout(8_000);page=await context.newPage();
 page.on('pageerror',error=>problems.push(String(error)));
 page.on('console',message=>{if(message.type()==='error'&&!isHarmless(message.text()))problems.push(message.text());});
 page.on('request',request=>requests.push(request.url()));
 await page.addInitScript(value=>{const key='goreecloud-memos-preferences';if(!localStorage.getItem(key))localStorage.setItem(key,JSON.stringify(value));},preferences);
 await page.goto(origin);await page.locator('.empty,.tile').first().waitFor();
}
async function fill(memos){
 await page.locator('.empty').waitFor();
 await page.evaluate(async rows=>{
  const db=await new Promise((resolve,reject)=>{const request=indexedDB.open('goreecloud-memos-development');request.onsuccess=()=>resolve(request.result);request.onerror=()=>reject(request.error);});
  const tx=db.transaction(['memos','history'],'readwrite');
  for(const row of rows){tx.objectStore('memos').put(row);tx.objectStore('history').put(row);}
  await new Promise((resolve,reject)=>{tx.oncomplete=resolve;tx.onabort=()=>reject(tx.error);});db.close();
 },memos);
 await page.reload();await page.locator('.tile').first().waitFor();await page.waitForTimeout(450);
}
const memo=(n,extra={})=>({id:'m-'+n,title:'Memo '+n,body:'',labels:[],items:[],color:'neutral',pinned:false,status:'active',revision:1,updatedAt:new Date(Date.UTC(2026,10,1)-n*60_000).toISOString(),...extra});
const varied=count=>Array.from({length:count},(_,i)=>memo(i,{color:['neutral','iris','moss','sand','sky','rose'][i%6],body:'Words that fill a line. '.repeat(1+(i*7)%14),items:i%4?[]:Array.from({length:1+i%5},(_,j)=>({id:'i'+j,text:'Item '+j,done:j===0}))}));
const boxes=()=>page.locator('[data-tile]').evaluateAll(nodes=>nodes.map(node=>{const {left,top,width,height}=node.getBoundingClientRect();return {id:node.dataset.tile,left,top,right:left+width,bottom:top+height};}));
// Memos slide to their places. How long that takes depends on the browser and the computer, and WebKit
// reports the old places until the slide is over. So the browser is asked whether anything still moves.
const still=async()=>{let before='';for(let i=0;i<80;i++){await page.waitForTimeout(120);const now=await page.evaluate(()=>[...document.querySelectorAll('.slot')].some(slot=>slot.getAnimations().length)?'':'at rest')&&JSON.stringify(await boxes());if(now&&now===before&&now!=='[]')return;before=now;}throw Error('the board never came to rest');};
// The columns together fill the board of this window, so the new width has been applied.
const fitted=width=>page.waitForFunction(width=>{const board=document.querySelector('.board'),slots=[...board.children],columns=new Set(slots.map(slot=>slot.style.transform.split('px')[0])).size,gap=board.clientWidth<560?10:16;return innerWidth===width&&Math.abs(columns*parseFloat(slots[0].style.width)+(columns-1)*gap-board.clientWidth)<2;},width);
const tile=name=>page.getByRole('article').filter({has:page.getByRole('button',{name:'Open: '+name,exact:true})});
const toast=text=>page.locator('.toast').filter({hasText:text}).waitFor();
async function write(title,body){await page.keyboard.press('c');await page.getByLabel('Title').fill(title);await page.getByRole('textbox',{name:'Memo'}).fill(body);await page.getByRole('button',{name:'Done'}).click();await toast('Saved');}
async function accessible(name){
 let source;try{source=await readFile(require.resolve('axe-core/axe.min.js'),'utf8');}catch{assert.ok(!process.env.CI,'axe-core is required in CI');return;}
 await page.waitForTimeout(450);await page.evaluate(source);
 const found=await page.evaluate(()=>window.axe.run(document,{runOnly:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']}));
 assert.deepEqual(found.violations.map(v=>v.id+': '+v.nodes.map(n=>n.target.join(' ')+' '+(n.any[0]?.message??'')).slice(0,4).join(' | ')),[],name);
}
const shoot=async name=>{if(shots)await page.screenshot({path:join(shots,name+'.png')});};

test('masonry packs tiles without overlap and at every width',async()=>{
 await fill(varied(60));
 for(const [width,columns] of [[1600,5],[1280,3],[700,2],[390,2],[340,2]]){
  await page.setViewportSize({width,height:860});await fitted(width);await still();
  const all=await boxes(),lefts=[...new Set(all.map(b=>Math.round(b.left)))].sort((a,b)=>a-b);
  assert.ok(lefts.length>=Math.min(columns,2),`${width}px shows ${lefts.length} columns`);
  if(width===1600)assert.ok(lefts.length>=4);
  for(const left of lefts){
   const stack=all.filter(b=>Math.round(b.left)===left).sort((a,b)=>a.top-b.top);
   stack.slice(1).forEach((b,i)=>{const gap=b.top-stack[i].bottom;assert.ok(gap>=8&&gap<=18,`${width}px: gap ${gap} between ${stack[i].id} and ${b.id}`);});
  }
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),width+'px scrolls sideways');
 }
});
const columnsOf=async()=>new Map((await boxes()).map(b=>[b.id,Math.round(b.left)]));
const sameColumns=(before,after)=>{
 const shared=[...before.keys()].filter(id=>after.has(id));assert.ok(shared.length>=12,'too few memos to compare');
 for(const id of shared)assert.equal(after.get(id),before.get(id),id+' moved sideways');
};
test('two quick ticks are both kept and no memo changes column',async()=>{
 await fill(varied(24));const before=await columnsOf();
 await page.evaluate(()=>{const inputs=[...document.querySelector('[data-tile="m-4"]').querySelectorAll('input:not(:checked)')];inputs[0].click();inputs[1].click();});
 await tile('Memo 4').getByText('3 of 5 done').waitFor();await tile('Memo 4').getByText('Item 2',{exact:true}).click({force:true});await page.getByRole('dialog',{name:'Edit memo'}).waitFor();await page.keyboard.press('Escape');await page.waitForTimeout(450);sameColumns(before,await columnsOf());
});
test('a memo that grows does not push its neighbours sideways',async()=>{
 await fill(varied(24));const before=await columnsOf();
 await page.evaluate(()=>{document.querySelector('[data-tile="m-1"] .tile').style.paddingBottom='260px';});await page.waitForTimeout(500);
 sameColumns(before,await columnsOf());
});
test('a board of 5,000 memos draws only what is near the screen',async()=>{
 await fill(varied(5_000));
 assert.ok(await page.locator('.tile').count()<80);
 await page.evaluate(()=>window.scrollTo(0,document.body.scrollHeight/2));await page.waitForTimeout(600);
 const count=await page.locator('.tile').count();assert.ok(count>4&&count<80,'drew '+count);
 assert.ok((await boxes()).some(b=>b.top<860&&b.bottom>0),'nothing on screen after a jump');
});
test('a memo is written, formatted, kept after a reload and changed again',async()=>{
 await write('Trip','**Leave early** and see https://example.com/map.');
 await page.reload();await tile('Trip').getByText('Leave early').waitFor();
 assert.equal(await tile('Trip').locator('strong').textContent(),'Leave early');
 assert.equal(await tile('Trip').getByRole('link').getAttribute('href'),'https://example.com/map');
 await tile('Trip').getByRole('button',{name:'Open: Trip'}).click({position:{x:24,y:24}});
 const body=page.getByRole('textbox',{name:'Memo'});
 assert.ok((await body.boundingBox()).height>80,'the memo text is not visible in the editor');
 await body.fill('Leave at noon');await page.keyboard.press('Escape');await toast('Saved');
 await tile('Trip').getByText('Leave at noon').waitFor();
 await tile('Trip').getByRole('button',{name:'Open: Trip'}).click({position:{x:24,y:24}});await page.getByRole('button',{name:'Version history'}).click();
 await page.getByRole('button',{name:'Restore'}).click();await toast('Earlier version restored');await tile('Trip').getByText('Leave early').waitFor();
});
test('keyboard focus is never hidden behind the floating bars',async()=>{
 await open({viewport:{width:390,height:700}});await fill(varied(30));
 for(let i=0;i<16;i++){
  await page.keyboard.press('j');await page.waitForTimeout(60);
  const seen=await page.evaluate(()=>{const tile=document.activeElement.getBoundingClientRect(),bar=document.querySelector('.topbar').getBoundingClientRect(),dock=document.querySelector('.dock').getBoundingClientRect();return Math.min(tile.bottom,dock.top)-Math.max(tile.top,bar.bottom)>=Math.min(60,tile.height-2);});
  assert.ok(seen,'memo '+i+' is hidden');
 }
});
test('the approved icon is found by browsers, phones and password managers',async()=>{
 const read=async path=>{const response=await fetch(new URL(path,origin));assert.equal(response.status,200,path);return {type:response.headers.get('content-type'),body:Buffer.from(await response.arrayBuffer())};};
 const png=body=>{assert.equal(body.subarray(1,4).toString(),'PNG');return [body.readUInt32BE(16),body.readUInt32BE(20)];};
 const ico=await read('favicon.ico');assert.deepEqual([...ico.body.subarray(0,4)],[0,0,1,0]);assert.equal(ico.type,'image/x-icon');
 for(const link of await page.locator('link[rel~=icon],link[rel=apple-touch-icon],link[rel=manifest]').evaluateAll(all=>all.map(a=>a.href)))await read(link);
 assert.deepEqual(png((await read('apple-touch-icon.png')).body),[180,180]);
 const manifest=JSON.parse((await read('manifest.webmanifest')).body);assert.equal(manifest.name,'Memos');for(const purpose of ['maskable','monochrome'])assert.ok(manifest.icons.some(icon=>icon.purpose===purpose),purpose);
 for(const icon of manifest.icons)assert.equal(png((await read(icon.src)).body).join('x'),icon.sizes);
 if(isChrome){const session=await context.newCDPSession(page),seen=await session.send('Page.getAppManifest');assert.deepEqual(seen.errors,[]);assert.ok(seen.data,'the browser could not load the manifest');}
 await page.goto(origin+'#/settings');await page.locator('#settings-about>summary').click();
 assert.ok(await page.locator('.about-head img').evaluate(async img=>{await img.decode();return img.naturalWidth>0;}));
});
test('memo text can never become markup or script',async()=>{
 await write('Hostile','<img src=x onerror="document.title=1"> [x](javascript:alert(1)) <script>document.title=2</script>');
 assert.equal(await page.title(),'Memos');assert.equal(await page.locator('.tile :is(img,script)').count(),0);assert.equal(await tile('Hostile').getByRole('link').count(),0);
});
test('checklists work from the keyboard',async()=>{
 await page.keyboard.press('l');await page.getByLabel('Checklist item 1').pressSequentially('Milk');await page.keyboard.press('Enter');await page.keyboard.type('Bread');
 await page.keyboard.press('Alt+ArrowUp');await page.getByLabel('Title').fill('Shop');await page.keyboard.press('Control+Enter');await toast('Saved');
 assert.deepEqual(await tile('Shop').locator('.tile-items span').allTextContents(),['Bread','Milk']);
 await tile('Shop').getByRole('checkbox').first().click();await tile('Shop').getByText('1 of 2 done').waitFor();
});
test('unfinished writing survives a closed tab',async()=>{
 await page.keyboard.press('c');await page.getByRole('textbox',{name:'Memo'}).fill('Half a thought');await page.getByText('Draft kept in this browser').waitFor();
 await page.reload();await page.getByText('You left a memo unfinished.').waitFor();await page.getByRole('button',{name:'Continue'}).click();
 assert.equal(await page.getByRole('textbox',{name:'Memo'}).inputValue(),'Half a thought');
 await page.getByRole('button',{name:'Done'}).click();await tile('Half a thought').waitFor();await page.reload();await tile('Half a thought').waitFor();
 assert.equal(await page.locator('.banner').count(),0);
});
test('two tabs cannot overwrite each other',async()=>{
 await fill([memo(1,{body:'first'})]);const other=await context.newPage();await other.goto(origin);
 await tile('Memo 1').getByRole('button',{name:/^Open/}).click();await page.getByRole('textbox',{name:'Memo'}).fill('from tab one');
 await other.getByRole('button',{name:'Pin: Memo 1'}).click();await other.locator('.toast').waitFor();
 await page.getByRole('button',{name:'Done'}).click();await page.getByText('changed in another tab').waitFor();
 await page.getByRole('button',{name:'Save as a new memo'}).click();await toast('Saved');
 assert.equal(await page.locator('.tile').count(),2);
});
const board=()=>page.evaluate(()=>JSON.stringify([[...document.querySelectorAll('.board .slot')].filter(slot=>{const box=slot.getBoundingClientRect();return box.bottom>0&&box.top<innerHeight;}).map(slot=>[slot.getAttribute('aria-posinset'),slot.getAttribute('aria-setsize'),slot.style.transform,slot.textContent]),[...document.querySelectorAll('.rail a')].map(link=>link.textContent)]));
test('after many changes the board is exactly what a fresh start shows, without reading all memos again',async()=>{
 await fill(varied(30).map((m,i)=>({...m,labels:i%2?['Home']:['Work'],pinned:i%11===0})));await page.evaluate(()=>{window.reads=0;const all=IDBObjectStore.prototype.getAll;IDBObjectStore.prototype.getAll=function(...input){if(this.name==='memos')window.reads++;return all.apply(this,input);};});
 await page.getByRole('button',{name:'Pin: Memo 3',exact:true}).click();await toast('Pinned');await page.getByRole('button',{name:'Unpin: Memo 0',exact:true}).click();await toast('Unpinned');
 await openMemo('Memo 5');await page.getByRole('textbox',{name:'Memo'}).fill('Changed words');await page.getByRole('button',{name:'Done'}).click();await toast('Saved');await write('Brand new','First');
 await tile('Memo 7').hover();await page.getByRole('button',{name:'Archive: Memo 7',exact:true}).click();await toast('Archived');await page.getByRole('button',{name:'Undo'}).click();await toast('Undone');await tile('Memo 9').hover();await page.getByRole('button',{name:'Archive: Memo 9',exact:true}).click();await toast('Archived');
 for(const name of [/^(Open|Select): Memo 1$/,/^(Open|Select): Memo 2$/])await page.getByRole('button',{name}).click({modifiers:['Control'],position:{x:24,y:24}});await page.getByRole('button',{name:'Move to trash'}).click();await toast('2 memos moved to the trash');
 await tile('Memo 4').getByRole('checkbox').first().click();await page.waitForTimeout(300);assert.equal(await page.evaluate(()=>window.reads),0,'a change read every memo again');
 const look=async()=>{const seen=[];for(const end of [0,1e6]){await page.evaluate(y=>scrollTo(0,y),end);await still();await page.evaluate(y=>scrollTo(0,y),end);await still();seen.push(await board());}return seen;};
 const before=await look();assert.ok(JSON.parse(before[0])[0].length>8);await page.reload();await page.locator('.tile').first().waitFor();await page.waitForTimeout(500);assert.deepEqual(await look(),before);
});
test('another open tab shows a change by itself',async()=>{
 await fill([memo(1,{body:'first'}),memo(2)]);const other=await context.newPage();await other.goto(origin);await other.getByText('first').waitFor();
 await openMemo('Memo 1');await page.getByRole('textbox',{name:'Memo'}).fill('second');await page.getByRole('button',{name:'Done'}).click();await other.getByText('second').waitFor();
 await other.getByRole('button',{name:'Pin: Memo 2'}).click();await page.getByRole('button',{name:'Unpin: Memo 2'}).waitFor();
 await openMemo('Memo 1');await page.getByRole('textbox',{name:'Memo'}).fill('kept');await other.getByRole('button',{name:'Pin: Memo 1'}).click();await page.waitForTimeout(300);assert.equal(await page.getByRole('textbox',{name:'Memo'}).inputValue(),'kept','writing was replaced');await other.close();
});
test('a save during a slow full read is not hidden by the older read',async()=>{
 await fill([memo(1,{body:'first'}),memo(2),memo(3)]);
 await page.evaluate(()=>{const open=IDBDatabase.prototype.transaction;IDBDatabase.prototype.transaction=function(names,mode,...rest){const tx=open.call(this,names,mode,...rest);if(names==='memos'&&mode==='readonly')Object.defineProperty(tx,'oncomplete',{set(run){tx.addEventListener('complete',()=>setTimeout(run,700));}});return tx;};});
 const again=()=>page.evaluate(()=>window.dispatchEvent(new StorageEvent('storage',{key:'goreecloud-memos-changed',newValue:'x'})));
 await again();await page.getByRole('button',{name:'Pin: Memo 2',exact:true}).click();await page.getByRole('button',{name:'Unpin: Memo 2',exact:true}).waitFor();
 await page.waitForTimeout(1800);assert.equal(await page.getByRole('button',{name:'Unpin: Memo 2',exact:true}).count(),1,'the pin was hidden');
 await openMemo('Memo 1');await page.getByRole('textbox',{name:'Memo'}).fill('second');await again();await page.getByRole('button',{name:'Done'}).click();await toast('Saved');await tile('Memo 1').getByText('second').waitFor();
 await page.waitForTimeout(1800);assert.equal(await tile('Memo 1').getByText('second').count(),1,'the save was hidden');
});
// Holds back every read of the whole board until the test lets it in. Other reads go on.
const holdRest=()=>context.addInitScript(()=>{
 const getAll=IDBObjectStore.prototype.getAll,transaction=IDBDatabase.prototype.transaction,whole=new WeakSet(),held=[];let open=false;
 window.letRestIn=()=>{open=true;for(const run of held.splice(0))run();};
 IDBObjectStore.prototype.getAll=function(...input){if(this.name==='memos')whole.add(this.transaction);return getAll.apply(this,input);};
 IDBDatabase.prototype.transaction=function(...input){const tx=transaction.apply(this,input);Object.defineProperty(tx,'oncomplete',{set(run){tx.addEventListener('complete',()=>whole.has(tx)&&!open?held.push(run):run());}});return tx;};
}),letRestIn=()=>page.evaluate(()=>window.letRestIn());
const FIRST='goreecloud-memos-first',opening=()=>page.getByText('The rest is opening.'),slots=()=>page.locator('.slot').evaluateAll(all=>Object.fromEntries(all.map(slot=>[slot.dataset.tile,slot.style.transform])));
test('the first screen is there before the rest of the board, and nothing on it moves, waits or lies',async()=>{
 const rows=Array.from({length:300},(_,i)=>memo(i,{title:'Memo '+i,body:i===2?'See [[memo:m-290]]':'Secret words '.repeat(1+i%6),labels:i%2?['Home']:['Work'],pinned:i%40===0,status:i%30===7?'archived':'active'}));
 await fill(rows);const ids=await page.evaluate(key=>localStorage.getItem(key),FIRST);
 assert.equal(JSON.parse(ids).length,120);assert.match(ids,/^\["m-0","m-40"/);assert.ok(!/Memo|Secret|Home/.test(ids),'more than ids was kept');assert.ok(!JSON.parse(ids).includes('m-7'));
 await holdRest();await page.reload();await opening().waitFor({state:'attached'});await tile('Memo 1').waitFor();
 // No count and no label page that would be wrong, and links have names already.
 assert.equal(await page.locator('.rail small').count(),0);assert.equal(await page.locator('.group small').count(),0);await tile('Memo 2').getByText('Memo 290').waitFor();
 const early=await slots();assert.ok(Object.keys(early).length>8);
 const search=page.getByRole('searchbox',{name:/^Search memos/i});await search.fill('Memo 299');await page.getByRole('status',{name:'Opening your memos'}).waitFor();assert.equal(await page.getByText('Nothing matches').count(),0,'it said that nothing matches before it looked at everything');await letRestIn();
 await tile('Memo 299').waitFor();await search.fill('');assert.equal(await opening().count(),0);await still();
 const late=await slots();for(const id in early)if(late[id])assert.equal(late[id],early[id],id+' moved when the rest arrived');
 assert.equal(await page.locator('.rail nav a').first().textContent(),'Memos290');assert.equal(await page.locator('.group small').first().textContent(),'8');
});
test('what is done on the first screen is still there when the rest has arrived',async()=>{
 await fill(Array.from({length:200},(_,i)=>memo(i,{items:i===3?[{id:'a',text:'Tick me',done:false}]:[]})));await holdRest();await page.reload();await opening().waitFor({state:'attached'});
 await page.getByRole('button',{name:'Pin: Memo 2',exact:true}).click();await toast('Pinned');await tile('Memo 3').getByRole('checkbox').click();await tile('Memo 3').getByText('1 of 1 done').waitFor();
 await tile('Memo 5').hover();await page.getByRole('button',{name:'Archive: Memo 5',exact:true}).click();await toast('Archived');
 await write('Written early','at once');await tile('Written early').waitFor();assert.equal(await opening().count(),1);
 await letRestIn();await opening().waitFor({state:'detached'});await still();
 const right=async when=>{assert.equal(await page.getByRole('button',{name:'Unpin: Memo 2',exact:true}).count(),1,when);assert.equal(await tile('Written early').count(),1,when);assert.equal(await tile('Memo 5').count(),0,when);await tile('Memo 3').getByText('1 of 1 done').waitFor();assert.equal(await page.locator('.rail nav a').first().textContent(),'Memos200',when);};
 await right('after the rest arrived');await page.reload();await opening().waitFor({state:'attached'});await letRestIn();await opening().waitFor({state:'detached'});await still();await right('after a new start');
});
test('on a phone, labels that only old memos have do not come late and push the board down',async()=>{
 await open({viewport:{width:390,height:844}});await fill(Array.from({length:200},(_,i)=>memo(i,{labels:i===190?['Old']:[]})));await holdRest();await page.reload();await opening().waitFor({state:'attached'});await tile('Memo 1').waitFor();await still();
 const top=async()=>(await tile('Memo 1').boundingBox()).y,early=await top();await page.locator('.label-strip').getByText('Old').waitFor();assert.equal(await opening().count(),1);
 await letRestIn();await opening().waitFor({state:'detached'});await still();assert.equal(await top(),early,'the board moved');
});
test('memos below many pinned ones are there without a scroll',async()=>{
 const below=()=>page.getByRole('list',{name:'Memos',exact:true}).locator('.slot').count();
 for(const options of [{},{viewport:{width:390,height:844}}])for(const pins of [3,8,12]){
  await open(options);await fill(Array.from({length:90},(_,i)=>memo(i,{body:'Some words '.repeat(1+i%6),pinned:i<pins})));
  for(const when of ['at once','after a new start']){
   await still();const list=await page.getByRole('list',{name:'Memos',exact:true}).boundingBox(),{height}=page.viewportSize();
   if(list.y<height+800)assert.ok(await below()>0,`${pins} pinned, ${when}: nothing was drawn ${Math.round(list.y)}px down`);
   await page.reload();await page.locator('.tile').first().waitFor();
  }
 }
});
test('an old or damaged list of first memos never shows anything wrong',async()=>{
 const keep=value=>page.evaluate(([key,value])=>value===null?localStorage.removeItem(key):localStorage.setItem(key,value),[FIRST,value]);
 await fill([memo(1),memo(2),memo(3,{status:'archived'}),memo(4,{status:'trashed'}),memo(5)]);
 for(const list of ['["m-3","m-4","gone","m-5"]','["gone"]','{"a":1','[1,2]','[]',null]){
  await keep(list);await page.reload();await tile('Memo 1').waitFor();await still();
  assert.deepEqual(await page.locator('.tile h3').allTextContents(),['Memo 1','Memo 2','Memo 5'],String(list));assert.equal(await page.evaluate(key=>localStorage.getItem(key),FIRST),'["m-1","m-2","m-5"]');
 }
 // A start on another page waits for everything, as before.
 await holdRest();await page.goto(origin+'#/archive');await page.reload();await page.getByRole('status',{name:'Opening your memos'}).waitFor();await letRestIn();await tile('Memo 3').waitFor();assert.equal(await page.locator('.tile').count(),1);
});
test('the button for light and dark always shows the other one, and one tap is enough',async()=>{
 const theme=()=>page.evaluate(()=>document.documentElement.dataset.gcTheme),shows=async(now,other)=>{await page.getByRole('button',{name:`Use the ${other} theme`}).waitFor({timeout:5_000});assert.equal(await theme(),now);};
 await page.emulateMedia({colorScheme:'light'});await shows('light','dark');await page.emulateMedia({colorScheme:'dark'});await shows('dark','light');
 await page.getByRole('button',{name:'Use the light theme'}).click();await shows('light','dark');await page.getByRole('button',{name:'Use the dark theme'}).click();await shows('dark','light');
 await page.reload();await shows('dark','light');await page.emulateMedia({colorScheme:'light'});await shows('dark','light');
});
const long=(n,extra)=>memo(n,{body:Array.from({length:20},(_,i)=>`Part ${i+1}. `+'Words that fill a line. '.repeat(6)).join('\n\n')+'\n\nThe very end.',...extra});
test('a long memo stops with See more, opens in place, and no memo changes its column',async()=>{
 const many=varied(24);many[2]=long(2,{color:'yellow'});many[4]=memo(4,{title:'Packing',items:Array.from({length:14},(_,i)=>({id:'i'+i,text:'Thing '+(i+1),done:false}))});many[5]=memo(5,{title:'Nearly',items:Array.from({length:10},(_,i)=>({id:'i'+i,text:'Near '+(i+1),done:false}))});
 for(const width of [1280,390]){
  await page.setViewportSize({width,height:860});if(width===1280)await fill(many);else await fitted(width);await still();
  const one=tile('Memo 2'),more=one.getByRole('button',{name:'See more: Memo 2'}),before=await columnsOf(),short=(await one.boundingBox()).height;
  assert.equal(await more.textContent(),'See more');assert.equal(await one.getByText('The very end.').count(),0);assert.ok(short<560,`${width}px: a shortened memo is ${short}px high`);
  await shoot('see-more-'+width);if(width===390)await accessible('see more');
  await more.click();await one.getByText('The very end.').waitFor();await still();
  const after=await columnsOf();for(const [id,left] of before)if(after.has(id))assert.equal(after.get(id),left,`${width}px: ${id} changed its column`);
  assert.ok((await one.boundingBox()).height>short+200);await shoot('see-less-'+width);
  await one.getByRole('button',{name:'See less: Memo 2'}).click();await more.waitFor();await still();assert.ok(Math.abs((await one.boundingBox()).height-short)<2);
  assert.ok((await one.boundingBox()).y>=0,'the memo went out of sight');await page.evaluate(()=>scrollTo(0,0));
 }
 const list=tile('Packing');assert.equal(await list.getByRole('checkbox').count(),8);await list.getByRole('button',{name:'See 6 more: Packing'}).click();assert.equal(await list.getByRole('checkbox').count(),14);
 assert.equal(await tile('Nearly').getByRole('checkbox').count(),10,'two items more need no button');assert.equal(await tile('Nearly').getByRole('button',{name:/^See/}).count(),0);
 assert.equal(await tile('Memo 7').getByRole('button',{name:/^See/}).count(),0,'a short memo has the button');
});
test('undo and redo take back words, ticks, lists, labels and colors, one step at a time',async()=>{
 await fill([memo(1,{title:'Packing',body:'Map',labels:['Travel']}),memo(2)]);await openMemo('Packing');
 const body=page.getByRole('textbox',{name:'Memo'}),undo=page.getByRole('button',{name:'Undo',exact:true}),redo=page.getByRole('button',{name:'Redo',exact:true});
 assert.ok(await undo.isDisabled()&&await redo.isDisabled());
 await body.press('End');await page.keyboard.type(' and tent');await page.getByRole('button',{name:'Sky'}).click();await page.getByRole('button',{name:'Turn text into checklist'}).click();
 const first=page.getByRole('textbox',{name:'Checklist item 1'});assert.equal(await first.inputValue(),'Map and tent');await page.getByRole('checkbox',{name:'Done: Map and tent'}).check();await page.getByRole('button',{name:'Remove label Travel'}).click();await shoot('undo');
 await undo.click();await page.getByRole('button',{name:'Remove label Travel'}).waitFor();await undo.click();assert.equal(await page.getByRole('checkbox',{name:'Done: Map and tent'}).isChecked(),false);
 await undo.click();assert.equal(await body.inputValue(),'Map and tent');assert.equal(await first.count(),0);await undo.click();await page.locator('.editor.paper-neutral').waitFor();
 await body.click();await page.keyboard.press('Control+z');assert.equal(await body.inputValue(),'Map');assert.ok(await undo.isDisabled());
 // Everything is as it was, so nothing unfinished may stay behind.
 await page.waitForTimeout(1_500);assert.equal(await page.evaluate(()=>new Promise(done=>{const q=indexedDB.open('goreecloud-memos-development');q.onsuccess=()=>{const n=q.result.transaction('drafts').objectStore('drafts').count();n.onsuccess=()=>{done(n.result);q.result.close();};};})),0);
 await page.keyboard.press('Control+y');assert.equal(await body.inputValue(),'Map and tent');for(let i=0;i<4;i++)await redo.click();assert.ok(await redo.isDisabled());
 await page.getByRole('button',{name:'Done'}).click();await toast('Saved');const now=await stored('m-1');assert.deepEqual([now.body,now.color,now.labels,now.items.map(item=>[item.text,item.done])],['','sky',[],[['Map and tent',true]]]);
 // The label field keeps its own undo.
 await openMemo('Packing');const label=page.getByLabel('Add a label');await label.click();await page.keyboard.type('Ca');await page.keyboard.press('Control+z');assert.ok(await undo.isDisabled());
});
test('a board that has just left is not measured any more',async()=>{
 // Lets the screen change at the worst moment: right after a board left the page and before it could clean up.
 await context.addInitScript(()=>{
  const frame=window.requestAnimationFrame;let now=false;window.left=0;window.requestAnimationFrame=run=>now?(run(performance.now()),0):frame.call(window,run);
  new MutationObserver(all=>{if(!all.some(({removedNodes})=>[...removedNodes].some(node=>node.nodeType===1&&(node.matches('.board')||node.querySelector('.board')))))return;window.left++;now=true;window.dispatchEvent(new Event('resize'));now=false;}).observe(document,{childList:true,subtree:true});
 });
 await page.reload();await fill([memo(1,{labels:['Home']})]);
 await tile('Memo 1').hover();await page.getByRole('button',{name:'Archive: Memo 1',exact:true}).click();await tile('Memo 1').waitFor({state:'detached'});await toast('Archived');
 assert.ok(await page.evaluate(()=>window.left)>0,'no board left, so nothing was tested');assert.deepEqual(problems,[],'the app measured a board that was gone');
});
test('archive can be undone, and the trash deletes for good only after a question',async()=>{
 await fill([memo(1),memo(2)]);
 await tile('Memo 1').hover();await tile('Memo 1').getByRole('button',{name:'Archive: Memo 1'}).click();await toast('Archived');
 await page.getByRole('button',{name:'Undo'}).click();await toast('Undone');await tile('Memo 1').waitFor();
 await page.getByRole('button',{name:'Open: Memo 2'}).focus();await page.keyboard.press('Delete');await toast('Moved to the trash');
 await page.goto(origin+'#/trash');await page.getByRole('button',{name:'Empty trash'}).click();
 await page.getByRole('dialog').getByRole('button',{name:'Cancel'}).click();assert.equal(await page.locator('.tile').count(),1);
 await page.getByRole('button',{name:'Empty trash'}).click();await page.getByRole('button',{name:'Delete forever'}).click();await page.getByText('The trash is empty').waitFor();
});
test('several memos can be labeled at once and found by label and search',async()=>{
 await fill([memo(1),memo(2,{body:'Oranges'}),memo(3)]);
 await page.getByRole('button',{name:'Open: Memo 1'}).focus();await page.keyboard.press('x');await page.getByRole('button',{name:'Select: Memo 2'}).click();
 await page.getByText('2 selected').waitFor();await page.getByRole('button',{name:'Labels'}).click();await page.getByRole('combobox',{name:'Label'}).fill('Fruit');await page.keyboard.press('Enter');await toast('Label added to 2 memos');
 await page.getByRole('navigation',{name:'Labels'}).getByRole('link',{name:/Fruit/}).click();await page.getByRole('heading',{level:1,name:'Fruit'}).waitFor();assert.equal(await page.locator('.tile').count(),2);
 await page.getByRole('searchbox').fill('orang');await page.waitForFunction(()=>document.querySelectorAll('.tile').length===1);assert.equal(await page.locator('mark').textContent(),'Orang');
 await page.getByRole('searchbox').fill('nothing here');await page.getByText('Nothing matches').waitFor();
});
const openMemo=name=>tile(name).getByRole('button',{name:'Open: '+name,exact:true}).click({position:{x:24,y:24}});
const stored=id=>page.evaluate(async id=>{const db=await new Promise(done=>{const request=indexedDB.open('goreecloud-memos-development');request.onsuccess=()=>done(request.result);});const row=await new Promise(done=>{const request=db.transaction('memos').objectStore('memos').get(id);request.onsuccess=()=>done(request.result);});db.close();return row;},id);
const linked=()=>[
 memo(1,{title:'Cabin weekend',color:'sky',body:'Leave Friday by 4 pm.\n\nDinner on Saturday is [[memo:m-2]].\n',labels:['Travel']}),memo(2,{title:'Soup that worked',labels:['Recipes'],body:'Roast two squash.'}),
 memo(3,{title:'Packing',color:'sky',labels:['Travel'],items:['Boots','First aid kit','Cards','Coffee kit'].map((text,i)=>({id:'i'+i,text,done:i===0}))}),memo(4,{title:'Podcast idea',color:'iris',labels:['Ideas'],body:'One object, ten minutes.'}),memo(5,{title:'Learning piano',body:'Scales first.'})];
// The painted copy has to sit exactly behind the letters of the text box.
const aligned=()=>page.evaluate(()=>{const box=document.querySelector('.editor-body'),paint=document.querySelector('.editor-text>.paint'),a=getComputedStyle(box),b=getComputedStyle(paint);return {same:['fontFamily','fontSize','fontWeight','lineHeight','letterSpacing','paddingLeft','paddingTop','tabSize'].every(key=>a[key]===b[key]),text:paint.textContent.replace(/\u200b/g,'')===box.value,width:box.clientWidth-paint.clientWidth,height:Math.abs(box.scrollHeight-paint.scrollHeight)};});
test('a memo is linked by its name, and the code never shows',async()=>{
 await fill(linked());await openMemo('Cabin weekend');const body=page.getByRole('textbox',{name:'Memo'}),list=page.getByRole('listbox',{name:'Memos to link'});
 assert.equal(await body.inputValue(),'Leave Friday by 4 pm.\n\nDinner on Saturday is [[Soup that worked]].\n');
 await body.press('Control+End');await page.keyboard.type('Things to bring: [[p');await list.waitFor();
 assert.deepEqual(await list.getByRole('option').locator('span').allTextContents(),['Packing','Podcast idea','Learning piano']);
 assert.deepEqual(await aligned(),{same:true,text:true,width:0,height:0});await accessible('link list');await shoot('link-list');
 const box=await page.locator('.picker').boundingBox();assert.ok(box.x>=0&&box.y>=0&&box.x+box.width<=1280&&box.y+box.height<=860,JSON.stringify(box));
 await page.keyboard.press('ArrowDown');await page.keyboard.press('ArrowUp');assert.equal(await body.getAttribute('aria-activedescendant'),await list.getByRole('option',{selected:true}).getAttribute('id'));
 await page.keyboard.press('Enter');await list.waitFor({state:'detached'});await page.keyboard.type(' today');
 assert.match(await body.inputValue(),/Things to bring: \[\[Packing\]\] today$/);
 const written=await body.inputValue();let undone=0;while(/Packing/.test(await body.inputValue())&&undone<4){await page.keyboard.press('Control+z');undone++;}
 assert.ok(undone<4,'undo goes letter by letter');assert.match(await body.inputValue(),/\[\[Soup that worked\]\]/);for(let i=0;i<undone;i++)await page.keyboard.press('Control+Shift+z');assert.equal(await body.inputValue(),written);
 await page.getByRole('button',{name:'Done'}).click();await toast('Saved');
 assert.match((await stored('m-1')).body,/Things to bring: \[\[memo:m-3\]\] today$/);
 await openMemo('Packing');await page.getByLabel('Title').fill('Bags');await page.getByRole('button',{name:'Done'}).click();
 await tile('Cabin weekend').getByRole('link',{name:'Bags'}).waitFor();assert.doesNotMatch(await page.locator('body').innerText(),/memo:/);
 await openMemo('Cabin weekend');assert.match(await body.inputValue(),/\[\[Bags\]\] today$/);
 await page.getByRole('button',{name:'Version history'}).click();await page.getByText('Current version').waitFor();assert.doesNotMatch(await page.getByRole('dialog').innerText(),/memo:/);
});
test('Escape closes only the link list, and typing a whole name links it too',async()=>{
 await fill(linked());await page.keyboard.press('c');const body=page.getByRole('textbox',{name:'Memo'});await page.keyboard.type('See [[pod');await page.getByRole('listbox').waitFor();
 await page.keyboard.press('Escape');await page.getByRole('listbox').waitFor({state:'detached'});assert.equal(await page.getByRole('dialog').count(),1);
 await page.keyboard.type('x');await page.waitForTimeout(80);assert.equal(await page.getByRole('listbox').count(),0,'the list came back');
 await body.fill('See ');await page.keyboard.type('[[zzz');await page.getByText('No memo has “zzz” in its name.').waitFor();
 await body.fill('');await page.keyboard.type('[[Podcast idea]] and [[memo:m-3]] then [[Nobody]]!');
 assert.equal(await body.inputValue(),'[[Podcast idea]] and [[Packing]] then [[Nobody]]!');
 await page.getByLabel('Title').fill('Plan');await page.getByRole('button',{name:'Turn text into checklist'}).click();assert.equal(await page.getByLabel('Checklist item 1').inputValue(),'[[Podcast idea]] and [[Packing]] then [[Nobody]]!');
 await page.getByRole('button',{name:'Done'}).click();await tile('Plan').getByText('Podcast idea and Packing then [[Nobody]]!').waitFor();
});
test('typing right after a pick, a format or find never lands in the wrong place',async()=>{
 await fill(linked());
 // Every frame comes late here, as on a busy phone. Work left for the next frame would arrive between two letters.
 await page.evaluate(()=>{const real=window.requestAnimationFrame.bind(window);window.requestAnimationFrame=run=>setTimeout(()=>real(run),120);});
 await page.keyboard.press('c');const body=page.getByRole('textbox',{name:'Memo'}),slowly={delay:40};
 await page.keyboard.type('Bring [[pac');await page.getByRole('listbox').waitFor();await page.keyboard.press('Enter');await page.keyboard.type(' today, ',slowly);
 assert.equal(await body.inputValue(),'Bring [[Packing]] today, ');
 await page.keyboard.press('Control+b');await page.keyboard.type('really',slowly);assert.equal(await body.inputValue(),'Bring [[Packing]] today, **really**');
 await page.keyboard.press('Control+f');await page.keyboard.type('today',slowly);
 assert.equal(await page.getByRole('searchbox',{name:'Find in this memo'}).inputValue(),'today');assert.equal(await body.inputValue(),'Bring [[Packing]] today, **really**');
 await page.keyboard.press('Escape');await page.keyboard.type('tomorrow',slowly);assert.equal(await body.inputValue(),'Bring [[Packing]] tomorrow, **really**');
});
test('find goes through the text and the checklist and leaves the memo as it was',async()=>{
 const long=Array.from({length:60},(_,i)=>'Line '+(i+1)+(i===50?' with a kit':'')).join('\n');
 await fill([memo(1,{title:'Long',body:'A Kit first\n'+long,items:[{id:'a',text:'First aid kit',done:false},{id:'b',text:'Rope',done:false}]})]);await openMemo('Long');
 await page.keyboard.press('Control+f');const field=page.getByRole('searchbox',{name:'Find in this memo'}),count=page.locator('.find-count'),inView=()=>page.evaluate(()=>{const hit=document.querySelector('.hit.now').getBoundingClientRect(),area=document.querySelector('.editor-scroll').getBoundingClientRect();return hit.top>=area.top&&hit.bottom<=area.bottom;});
 await field.fill('kit');assert.equal(await count.textContent(),'1 of 3');assert.ok(await inView());assert.deepEqual(await aligned(),{same:true,text:true,width:0,height:0});
 await field.press('Enter');assert.equal(await count.textContent(),'2 of 3');assert.ok(await inView(),'the second match is out of sight');
 await field.press('Enter');assert.equal(await count.textContent(),'3 of 3');assert.equal(await page.locator('.item-text .hit.now').textContent(),'kit');assert.ok(await inView());await accessible('find');
 await page.getByRole('button',{name:'Next match'}).click();assert.equal(await count.textContent(),'1 of 3');await page.getByRole('button',{name:'Previous match'}).click();assert.equal(await count.textContent(),'3 of 3');
 await field.fill('nowhere');assert.equal(await count.textContent(),'No matches');assert.ok(await page.getByRole('button',{name:'Next match'}).isDisabled());
 await field.fill('with a');await field.press('Escape');assert.equal(await page.getByRole('dialog').count(),1,'Escape closed the memo');assert.equal(await field.count(),0);
 await page.waitForFunction(()=>document.activeElement?.className.includes('editor-body'));assert.equal(await page.evaluate(()=>{const box=document.activeElement;return box.value.slice(box.selectionStart,box.selectionEnd);}),'with a');
 await page.keyboard.press('Escape');await page.getByRole('dialog').waitFor({state:'detached'});assert.equal((await stored('m-1')).revision,1,'looking changed the memo');
});
test('a memo opened from a search shows the words that were searched',async()=>{
 await fill(linked());const search=page.getByRole('searchbox',{name:'Search Memos'});await search.fill('kit');await tile('Soup that worked').waitFor({state:'detached'});
 await openMemo('Packing');assert.equal(await page.locator('.find-count').textContent(),'1 of 2');assert.equal(await page.locator('.hit.now').textContent(),'kit');await shoot('find');
 await page.keyboard.press('Enter');assert.equal(await page.locator('.find-count').textContent(),'2 of 2');
 await page.getByRole('button',{name:'Done'}).click();await search.fill('soup');await openMemo('Soup that worked');await page.getByRole('dialog').waitFor();assert.equal(await page.locator('.find').count(),0,'a word that is only in the title opens nothing');
 await page.keyboard.press('Escape');await search.fill('memo:');await page.getByText('Nothing matches').waitFor();
});
const labeled=()=>[memo(1,{title:'Groceries',labels:['Home']}),memo(2,{title:'Garden plan',body:'Beds',labels:['Garden','Home']}),memo(3,{title:'Bike',labels:['Home']}),memo(4,{title:'Cabin',labels:['Travel']}),memo(5,{title:'Lease',labels:['Home'],status:'archived'}),memo(6,{title:'Old',labels:['Home'],status:'trashed'})];
const labelsOf=async()=>Object.fromEntries(await Promise.all([1,2,3,4,5,6].map(async n=>[n,(await stored('m-'+n)).labels])));
const labelMenu=async(from,item)=>{await page.getByRole('button',{name:'Actions for the label '+from}).click();await page.getByRole('menuitem',{name:item}).click();};
test('a label is renamed on every memo at once and can be taken back',async()=>{
 await fill(labeled());await page.goto(origin+'#/label/Home');await labelMenu('Home','Rename or merge');const dialog=page.getByRole('dialog'),name=page.getByLabel('Name of the label');
 assert.ok(await page.getByRole('button',{name:'Rename',exact:true}).isDisabled());await page.keyboard.type('House');await dialog.getByText('5 memos change together, 2 of them in the archive or the trash.').waitFor();await accessible('rename');await shoot('label-rename');
 await page.keyboard.press('Enter');await toast('Renamed on 5 memos');await page.getByRole('heading',{name:'House',level:1}).waitFor();
 assert.deepEqual(await labelsOf(),{1:['House'],2:['Garden','House'],3:['House'],4:['Travel'],5:['House'],6:['House']});assert.equal((await stored('m-1')).updatedAt,memo(1).updatedAt,'a label change moved a memo');
 await page.getByRole('button',{name:'Undo'}).click();await toast('Undone');await page.getByRole('heading',{name:'Home',level:1}).waitFor();assert.deepEqual(await labelsOf(),{1:['Home'],2:['Garden','Home'],3:['Home'],4:['Travel'],5:['Home'],6:['Home']});
 await labelMenu('Home','Rename or merge');await name.fill('garden');await dialog.getByText('You already have “Garden”. Both become one label, on 5 memos').waitFor();assert.equal(await dialog.getByRole('button',{name:'Garden'}).getAttribute('aria-pressed'),'true');await accessible('merge');
 await dialog.getByRole('button',{name:/^Travel/}).click();await dialog.getByText('You already have “Travel”').waitFor();await dialog.getByRole('button',{name:/^Garden/}).click();await shoot('label-merge');
 await dialog.getByRole('button',{name:'Merge',exact:true}).click();await toast('Merged into “Garden”');await page.getByRole('heading',{name:'Garden',level:1}).waitFor();assert.deepEqual(await labelsOf(),{1:['Garden'],2:['Garden'],3:['Garden'],4:['Travel'],5:['Garden'],6:['Garden']});
 await page.getByRole('button',{name:'Undo'}).click();await toast('Undone');assert.deepEqual((await labelsOf())[2],['Garden','Home']);
});
test('removing a label keeps the memos, and unfinished writing follows a new name',async()=>{
 await fill(labeled());await openMemo('Groceries');await page.getByRole('textbox',{name:'Memo'}).fill('Half a list');await page.getByText('Draft kept in this browser').waitFor();await page.reload();await page.locator('.tile').first().waitFor();
 await page.getByRole('navigation',{name:'Labels',exact:true}).getByRole('link',{name:/Home/}).click({button:'right'});await page.getByRole('menuitem',{name:'Rename or merge'}).click();await page.keyboard.type('House');await page.keyboard.press('Enter');await toast('Renamed');
 assert.equal(await page.evaluate(()=>location.hash),'','the board moved');await page.getByRole('button',{name:'Continue'}).click();await page.getByRole('dialog',{name:'Edit memo'}).waitFor();await page.getByRole('button',{name:'Remove label House'}).waitFor();await page.getByRole('button',{name:'Done'}).click();await toast('Saved');
 assert.deepEqual([(await stored('m-1')).body,(await stored('m-1')).labels],['Half a list',['House']]);
 await page.goto(origin+'#/label/House');await labelMenu('House','Remove this label');await page.getByText('It is on 5 memos. The memos stay.').waitFor();await page.getByRole('button',{name:'Remove label',exact:true}).click();await toast('Label removed');
 await page.getByRole('heading',{name:'Memos',level:1}).waitFor();assert.equal(await page.locator('.tile').count(),4);assert.deepEqual((await labelsOf())[1],[]);
 await page.getByRole('button',{name:'Undo'}).click();await toast('Undone');await page.getByRole('heading',{name:'House',level:1}).waitFor();assert.deepEqual((await labelsOf())[2],['Garden','House']);
});
// WebKit reports spaces in the name of a file as underscores.
const saved=async run=>{const [file]=await Promise.all([page.waitForEvent('download'),run()]);return {name:isWebKit?file.suggestedFilename().replaceAll('_',' '):file.suggestedFilename(),path:await file.path(),body:await readFile(await file.path())};};
const save=()=>page.getByRole('dialog').getByRole('button',{name:'Save'}).click();
test('everything is exported as Markdown files, a web page and a backup',async()=>{
 const bad='<img src=x onerror="document.title=1"><script>document.title=2</script>';
 await fill([memo(1,{title:'Cabin / weekend',pinned:true,color:'sky',labels:['Travel'],body:'**Leave** with [[memo:m-2]].\n'+bad}),memo(2,{title:'Packing',items:[{id:'a',text:'Boots',done:true},{id:'b',text:'Rope',done:false}]}),memo(3,{title:'Lease',status:'archived',body:'See [[memo:m-1]]'}),memo(4,{title:'Never',status:'trashed'})]);
 await page.goto(origin+'#/settings');await page.locator('#settings-export>summary').click();const open=()=>page.getByRole('button',{name:'Export all memos'}).click();
 await open();await page.getByRole('heading',{name:'Export 3 memos'}).waitFor();await accessible('export');await shoot('export');
 const zipped=await saved(save);await toast('3 memos exported');assert.match(zipped.name,/^Memos \d{4}-\d\d-\d\d\.zip$/);
 const {execFileSync}=await import('node:child_process'),python=(code,...args)=>execFileSync('python3',['-I','-c',code,...args],{encoding:'utf8'});
 const files=JSON.parse(python('import json,sys,zipfile\nz=zipfile.ZipFile(sys.argv[1])\nassert z.testzip() is None\nprint(json.dumps({n:z.read(n).decode() for n in z.namelist()}))',zipped.path));
 assert.deepEqual(Object.keys(files).sort(),['Archive/Lease.md','Cabin weekend.md','Packing.md']);assert.match(files['Cabin weekend.md'],/# Cabin \/ weekend\n\n\*\*Leave\*\* with \[Packing\]\(Packing\.md\)\./);assert.match(files['Packing.md'],/- \[x\] Boots\n- \[ \] Rope/);assert.match(files['Archive/Lease.md'],/\(\.\.\/Cabin%20weekend\.md\)/);
 await open();await page.getByRole('radio',{name:/^Web page/}).check();const web=await saved(save);assert.match(web.name,/^Memos .*\.html$/);
 const copy=await context.newPage(),errors=[],asked=[];copy.on('pageerror',error=>errors.push(String(error)));copy.on('request',request=>asked.push(request.url()));await copy.setContent(web.body.toString());
 assert.equal(await copy.title(),'Memos');assert.equal(await copy.locator('article').count(),3);assert.equal(await copy.locator('article :is(img,script)').count(),0);assert.equal(await copy.getByText('Never').count(),0);
 assert.deepEqual(await copy.locator('h2').allTextContents(),['Pinned 1','Everything else','Archive 1']);await copy.getByRole('link',{name:'Packing'}).waitFor();await copy.waitForTimeout(150);if(shots)await copy.screenshot({path:join(shots,'export-page.png')});assert.deepEqual([errors,asked],[[],[]]);
 let axe;try{axe=await readFile(require.resolve('axe-core/axe.min.js'),'utf8');}catch{assert.ok(!process.env.CI);}
 if(axe&&isChrome){const session=await context.newCDPSession(copy);await session.send('Page.setBypassCSP',{enabled:true});await copy.evaluate(axe);const found=await copy.evaluate(()=>window.axe.run(document,{runOnly:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']}));assert.deepEqual(found.violations.map(v=>v.id+': '+v.nodes.map(n=>n.target.join(' ')).slice(0,3).join(' | ')),[]);}
 await copy.close();await open();await page.getByRole('radio',{name:/^Memos backup/}).check();const backup=await saved(save);assert.match(backup.name,/\.json$/);assert.equal(JSON.parse(backup.body.toString()).memos.length,4);
});
test('selected memos and the memos of a label are exported on their own',async()=>{
 await fill(labeled());await page.goto(origin+'#/label/Home');await labelMenu('Home','Export these memos');await page.getByRole('heading',{name:'Export 4 memos'}).waitFor();await page.getByRole('radio',{name:/^Web page/}).check();const page1=await saved(save);assert.match(page1.name,/^Home .*\.html$/);
 await page.goto(origin+'#/');await tile('Bike').getByRole('button',{name:'Open: Bike'}).click({modifiers:['Control'],position:{x:24,y:24}});await page.getByRole('button',{name:'Export'}).click();await page.getByText('One text file. Opens in any notes app.').waitFor();await page.getByText('This file is not encrypted.').waitFor();
 const single=await saved(save);assert.equal(single.name,'Bike.md');assert.match(single.body.toString(),/labels: \["Home"\]\n---\n\n# Bike\n$/);
 await page.getByRole('button',{name:'Export'}).click();await page.keyboard.press('ArrowDown');await page.keyboard.press('ArrowDown');assert.ok(await page.getByRole('radio',{name:/^Memos backup/}).isChecked());const some=await saved(save);assert.equal(JSON.parse(some.body.toString()).memos.length,1);
 await page.getByRole('button',{name:'Export'}).click();await page.keyboard.press('Escape');await page.getByRole('dialog').waitFor({state:'detached'});await page.getByText('1 selected').waitFor();
});
test('labels and export fit a phone, also with many labels',async()=>{
 await open({viewport:{width:360,height:640},hasTouch:true,isMobile:true,deviceScaleFactor:2});await fill([memo(1,{title:'One',labels:['Home']}),...Array.from({length:40},(_,i)=>memo(10+i,{title:'T'+i,labels:['A label with quite a long name '+i]}))]);
 await page.goto(origin+'#/label/Home');await page.getByRole('button',{name:'Actions for the label Home'}).tap();await page.getByRole('menuitem',{name:'Rename or merge'}).tap();await page.waitForTimeout(350);
 const fits=()=>page.evaluate(()=>{const box=document.querySelector('dialog[open]').getBoundingClientRect(),button=document.querySelector('dialog[open] .primary').getBoundingClientRect();return box.left>=0&&box.right<=innerWidth&&box.top>=0&&box.bottom<=innerHeight&&button.bottom<=box.bottom&&document.documentElement.scrollWidth<=innerWidth;});
 assert.ok(await fits(),'the label window does not fit');await page.keyboard.press('Escape');await page.getByRole('button',{name:'Actions for the label Home'}).tap();await page.getByRole('menuitem',{name:'Export these memos'}).tap();await page.waitForTimeout(350);assert.ok(await fits(),'the export window does not fit');
});
test('links and find work on a phone, also with little room',async()=>{
 await open({viewport:{width:390,height:844},hasTouch:true,isMobile:true,deviceScaleFactor:2});await fill(linked());
 await tile('Cabin weekend').getByRole('button',{name:/^Open/}).tap({position:{x:24,y:24}});await page.waitForTimeout(350);const body=page.getByRole('textbox',{name:'Memo'});await body.press('Control+End');await page.keyboard.type('Things to bring: [[p');
 await page.getByRole('listbox').waitFor();await page.waitForTimeout(250);assert.deepEqual(await aligned(),{same:true,text:true,width:0,height:0});await shoot('phone-link-list');
 for(const row of await page.getByRole('option').all())assert.ok((await row.boundingBox()).height>=44);
 const clear=()=>page.evaluate(()=>{const text=document.querySelector('.editor-text').getBoundingClientRect(),list=document.querySelector('.picker').getBoundingClientRect(),area=document.querySelector('.editor-scroll').getBoundingClientRect();return list.top>=area.bottom-1&&text.bottom<=area.bottom+30&&list.bottom<=innerHeight&&area.height>60;});
 assert.ok(await clear());await page.setViewportSize({width:390,height:420});await page.waitForTimeout(200);assert.ok(await clear(),'no room beside the keyboard');await page.setViewportSize({width:390,height:844});
 await page.getByRole('option',{name:'Packing'}).tap();assert.match(await body.inputValue(),/\[\[Packing\]\]$/);
 await page.getByRole('button',{name:'Find in this memo'}).tap();await page.getByRole('searchbox',{name:'Find in this memo'}).fill('is');await page.locator('.find-count').getByText('1 of').waitFor();
 for(const button of await page.locator('.find button').all()){const box=await button.boundingBox();assert.ok(box.width>=40&&box.height>=40&&box.x+box.width<=390);}
 const [discard,finish]=await Promise.all(['Discard','Done'].map(name=>page.getByRole('button',{name}).boundingBox()));assert.ok(Math.abs(discard.y-finish.y)<6&&finish.x>discard.x,'Done is not beside Discard');
 await shoot('phone-find');await accessible('phone find');
});
test('Google Keep notes are imported once',async()=>{
 const note=(title,extra={})=>({name:title+'.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify({title,textContent:'From Keep',color:'YELLOW',isPinned:false,isTrashed:false,isArchived:false,userEditedTimestampUsec:1_770_000_000_000_000,createdTimestampUsec:1_760_000_000_000_000,...extra}))});
 const files=[note('Kept'),note('Photo',{textContent:'',title:'',attachments:[{filePath:'a.jpg'}]})];
 await page.goto(origin+'#/settings');await page.getByText('Import from Google Keep').click();
 await page.getByLabel('Choose Keep files').setInputFiles(files);await page.getByText('1 note is ready to import.').waitFor();await page.getByText('1 skipped').waitFor();
 await page.getByRole('button',{name:'Import',exact:true}).click();await toast('1 note imported');
 await page.getByLabel('Choose Keep files').setInputFiles(files);await page.getByText('There is nothing new to import.').waitFor();
 await page.goto(origin+'#/');await tile('Kept').waitFor();
});
test('an encrypted backup restores into an empty browser and rejects a wrong passphrase',async()=>{
 await write('Precious','Keep this');const passphrase='synthetic browser test phrase';
 await page.goto(origin+'#/settings');await page.locator('#settings-backup>summary').click();
 await page.getByLabel('Passphrase for this backup').fill(passphrase);await page.getByLabel('Repeat the passphrase').fill(passphrase);
 const [download]=await Promise.all([page.waitForEvent('download'),page.getByRole('button',{name:'Save encrypted backup'}).click()]);
 const file=await readFile(await download.path());assert.ok(!file.includes('Precious'));
 await open();await page.goto(origin+'#/settings');await page.locator('#settings-backup>summary').click();
 const upload={name:'backup.gcmemo',mimeType:'application/octet-stream',buffer:file},secret=page.getByLabel('Passphrase, for encrypted backups'),input=page.getByLabel('Open encrypted backup');
 await secret.fill('not the right passphrase');await input.setInputFiles(upload);await toast('incorrect passphrase');
 await secret.fill(passphrase);await input.setInputFiles(upload);await page.getByText('1 memo ready to restore').waitFor();await page.getByRole('button',{name:'Restore',exact:true}).click();await toast('Backup restored');
 await page.goto(origin+'#/');await tile('Precious').getByText('Keep this').waitFor();
});
test('first run, the board, the editor and settings meet WCAG AA checks in both themes',async()=>{
 await open({},{});await page.getByRole('dialog',{name:'Welcome to Memos'}).waitFor();await accessible('welcome');
 await page.getByRole('button',{name:'Next'}).click();await page.getByRole('button',{name:'Next'}).click();await page.getByRole('button',{name:'Start writing'}).click();await accessible('empty board');
 for(const theme of ['light','dark']){
  await open({},{welcomed:true,tipsOff:true,theme});await fill(varied(18).map((m,i)=>({...m,labels:i%3?[]:['Home'],pinned:i<2})));
  await accessible(theme+' board');await shoot(theme+'-board');
  await page.getByRole('button',{name:'More actions: Memo 3'}).focus();await page.keyboard.press('Enter');await page.getByRole('menu').waitFor();await accessible(theme+' menu');await page.keyboard.press('Escape');
  await page.getByRole('button',{name:'Open: Memo 4'}).click({position:{x:24,y:24}});await accessible(theme+' editor');await shoot(theme+'-editor');await page.keyboard.press('Escape');
  await page.goto(origin+'#/settings');await page.evaluate(()=>document.querySelectorAll('details').forEach(d=>{d.open=true;}));await accessible(theme+' settings');
 }
});
const saidSo=()=>page.evaluate(()=>JSON.parse(localStorage.getItem('goreecloud-memos-preferences')));
test('setup fills the screen, goes on where it stopped and is never asked twice',async()=>{
 // Fonts differ between devices, so every size is also tried with wider letters.
 for(const wide of [false,true])for(const [width,height] of [[1280,860],[390,844],[360,600],[320,640],[844,390]]){
  await open({viewport:{width,height}},{});const setup=page.getByRole('dialog',{name:'Welcome to Memos'});await setup.waitFor();if(wide)await page.evaluate(()=>{const sheet=[...document.styleSheets].at(-1);sheet.insertRule('.setup *{letter-spacing:.05em!important}',sheet.cssRules.length);});await page.waitForTimeout(400);assert.deepEqual(await setup.boundingBox(),{x:0,y:0,width,height});
  for(const next of ['Next','Next','Start writing']){
   const button=page.getByRole('button',{name:next}),box=await button.boundingBox();assert.ok(box.x>=0&&box.y>=0&&box.x+box.width<=width&&box.y+box.height<=height,`${width}: ${next}`);assert.equal(await page.evaluate(wide=>{const text=document.querySelector('.setup-text'),edge=text.getBoundingClientRect().right-parseFloat(getComputedStyle(text).paddingRight)+1,main=document.querySelector('.setup-main');return [...text.querySelectorAll('.button,label,p')].filter(item=>item.getBoundingClientRect().right>edge).map(item=>item.textContent).join()+(!wide&&main.scrollHeight>main.clientHeight+1?'cut off':'');},wide),'',`${width}${wide?' with wide letters':''}: ${next} does not fit`);
   await accessible('setup '+width);await button.click();await page.waitForTimeout(80);
  }
  await setup.waitFor({state:'detached'});
 }
 await open({},{});const heading=name=>page.getByRole('heading',{name,level:1});await heading(/Capture everything/).waitFor();await page.waitForFunction(()=>document.activeElement?.textContent.startsWith('Capture'));await page.getByRole('button',{name:'Next'}).press('Enter');await heading('Make it yours').waitFor();assert.equal(await page.evaluate(()=>document.activeElement.textContent),'Make it yours');
 const columns=()=>page.locator('.setup-notes>div').count(),first=await columns();await page.getByRole('radio',{name:'Narrow'}).check();assert.ok(await columns()>first);await page.getByRole('radio',{name:'Wide'}).check();assert.ok(await columns()<first);await page.getByRole('radio',{name:'Dark'}).check();assert.equal(await page.evaluate(()=>document.documentElement.dataset.gcTheme),'dark');await accessible('setup dark');
 await page.getByRole('button',{name:'Next'}).click();await heading('Your memos stay with you').waitFor();await page.reload();await heading('Your memos stay with you').waitFor();await page.getByRole('button',{name:'Back'}).click();assert.ok(await page.getByRole('radio',{name:'Wide'}).isChecked());await page.getByRole('button',{name:'Next'}).click();
 await page.getByRole('button',{name:'Bring notes from Google Keep'}).click();await page.getByText('Choose Keep files').waitFor();await page.goto(origin+'#/');await page.reload();await page.locator('.empty').waitFor();assert.equal(await page.getByRole('dialog').count(),0,'setup was asked twice');
 await page.goto(origin+'#/settings');await page.locator('#settings-help>summary').click();await page.getByRole('button',{name:'Show the setup again'}).click();await heading(/Capture everything/).waitFor();await page.getByRole('button',{name:'Skip'}).click();const kept=await saidSo();assert.deepEqual([kept.theme,kept.tileSize,kept.welcomed],['dark','wide',true]);
});
const tip=title=>page.locator('.tip.shown').filter({hasText:title}),shown=async title=>{await tip(title).waitFor();await page.waitForTimeout(350);},noTip=async(ms=1500)=>{await page.waitForTimeout(ms);assert.equal(await page.locator('.tip.shown').count(),0);};
const overlaps=(a,b)=>page.evaluate(([a,b])=>{const x=document.querySelector(a).getBoundingClientRect(),y=document.querySelector(b).getBoundingClientRect();return x.left<y.right&&y.left<x.right&&x.top<y.bottom&&y.top<x.bottom;},[a,b]);
test('each tip points at the real control and leaves once that is done',async()=>{
 const fresh=tipsDone=>open({},{welcomed:true,tipsDone});
 await fresh([]);await page.keyboard.press('c');await page.getByLabel('Title').fill('Shop');await page.getByRole('textbox',{name:'Memo'}).fill('Eggs\nLemons\nOlive oil');await shown('Make it a checklist');assert.equal(await overlaps('.tip-note','.editor-body'),false);assert.equal(await overlaps('.tip-note','.editor-foot .primary'),false);await accessible('checklist tip');await shoot('tip-checklist');
 assert.equal(await page.evaluate(()=>document.activeElement.className.includes('editor-body')),true,'the tip took the focus');await page.getByRole('button',{name:'Turn text into checklist'}).click();await tip('Make it a checklist').waitFor({state:'detached'});assert.deepEqual((await saidSo()).tipsDone,['checklist']);await page.getByRole('button',{name:'Done'}).click();await toast('Saved');
 await fresh(['checklist']);await fill([memo(1),memo(2)]);await shown('Keep it on top');await accessible('pin tip');await shoot('tip-pin');await page.getByRole('button',{name:'Pin: Memo 1',exact:true}).click();await toast('Pinned');await tip('Keep it on top').waitFor({state:'detached'});assert.deepEqual((await saidSo()).tipsDone,['checklist','pin']);
 await fresh(['checklist','pin']);await fill(varied(12).map(m=>({...m,items:[]})));await shown('Find anything');await shoot('tip-search');await page.getByRole('searchbox',{name:'Search Memos'}).fill('words');await tip('Find anything').waitFor({state:'detached'});assert.ok((await saidSo()).tipsDone.includes('search'));
 await fresh(['checklist','pin','search']);await fill(varied(6).map(m=>({...m,items:[]})));await openMemo('Memo 2');await shown('Link your memos');assert.equal(await overlaps('.tip-note','.editor-body'),false,'the tip covers the text');await accessible('link tip');await shoot('tip-link');
 await page.getByRole('textbox',{name:'Memo'}).press('Control+End');await page.keyboard.type(' [[memo 4');await page.getByRole('listbox').waitFor();assert.equal(await page.locator('.tip.shown').count(),0);await page.keyboard.press('Enter');await page.getByRole('listbox').waitFor({state:'detached'});assert.ok((await saidSo()).tipsDone.includes('link'));
});
test('tips can wait, stop for good and come back, and never come for what is already used',async()=>{
 await open({},{welcomed:true,tipsDone:['checklist']});await fill([memo(1),memo(2)]);await shown('Keep it on top');await tip('Keep it on top').getByRole('button',{name:'Later'}).click();await noTip();await page.reload();await shown('Keep it on top');
 await page.getByRole('button',{name:'More actions: Memo 1'}).click();await noTip(200);await page.keyboard.press('Escape');await shown('Keep it on top');await tip('Keep it on top').getByRole('button',{name:'No more tips'}).click();await noTip();await page.reload();await page.locator('.tile').first().waitFor();await noTip();
 await page.goto(origin+'#/settings');await page.locator('#settings-help>summary').click();await page.getByRole('button',{name:'Show the tips again'}).click();await toast('Tips are on again');await page.goto(origin+'#/');await shown('Keep it on top');
 await open({},{welcomed:true});await fill([memo(1,{pinned:true,items:[{id:'a',text:'x',done:false}]}),memo(2,{body:'[[memo:m-1]]'}),memo(3),memo(4)]);await noTip();assert.deepEqual((await saidSo()).tipsDone.sort(),['checklist','link','pin']);
});
test('tips fit a phone and give way when there is no room',async()=>{
 await open({viewport:{width:390,height:844},hasTouch:true,isMobile:true,deviceScaleFactor:2},{welcomed:true});await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:'New memo'}).tap();await page.getByRole('textbox',{name:'Memo'}).fill('Eggs\nLemons\nOlive oil');await shown('Make it a checklist');
 const inside=()=>page.evaluate(()=>{const box=document.querySelector('.tip-note').getBoundingClientRect();return box.left>=0&&box.right<=innerWidth&&box.top>=0&&box.bottom<=innerHeight;});assert.ok(await inside());assert.ok(await page.locator('.tip-note').getByText('Tap here').isVisible());for(const button of await tip('checklist').getByRole('button').all())assert.ok((await button.boundingBox()).height>=44);await shoot('phone-tip');
 await page.setViewportSize({width:390,height:430});await noTip(700);await page.setViewportSize({width:390,height:844});await shown('Make it a checklist');
});
const NUMBERS='goreecloud-memos-analytics',numbers=(where=page)=>where.evaluate(name=>Object.fromEntries(Object.entries(localStorage).filter(([key])=>key.startsWith(name))),NUMBERS);
const counts=async()=>{const kept=await numbers(),days=Object.keys(kept).filter(key=>key!==NUMBERS);assert.ok(days.length<=1);return days.length?JSON.parse(kept[days[0]]).counts??{}:null;};
const daysAgo=(n,of)=>page.evaluate(([n,of,name])=>{const d=new Date(),x=new Date(d.getFullYear(),d.getMonth(),d.getDate()-n,12),day=[x.getFullYear(),String(x.getMonth()+1).padStart(2,'0'),String(x.getDate()).padStart(2,'0')].join('-');if(of)localStorage.setItem(name+'-'+day,JSON.stringify(of));return day;},[n,of??null,NUMBERS]);
const searchFor=async words=>{const box=page.getByRole('searchbox',{name:/^Search memos/i});await box.pressSequentially(words,{delay:60});await page.waitForTimeout(1_150);await box.fill('');await page.waitForTimeout(100);};
// Uses each feature once, some of them twice, and takes one of them back.
async function useEverything(mark){
 const closed=()=>page.locator('dialog[open]').waitFor({state:'detached'});await page.locator('.composer').waitFor();
 await write('Quokka '+mark,'Private words '+mark);await closed();await write('Zebra '+mark,'More');await closed();
 await page.keyboard.press('l');await page.getByLabel('Title').fill('Shopping '+mark);await page.locator('[data-item]').first().fill('Saffron');await page.getByRole('button',{name:'Done'}).click();await closed();
 await tile('Shopping '+mark).getByRole('checkbox').click();await tile('Shopping '+mark).getByText('1 of 1 done').waitFor();
 await page.getByRole('button',{name:'Open: Zebra '+mark,exact:true}).focus();await page.keyboard.press('p');await toast('Pinned');await page.getByRole('button',{name:'Undo'}).click();await toast('Undone');
 await page.getByRole('button',{name:'Open: Quokka '+mark,exact:true}).focus();await page.keyboard.press('p');await toast('Pinned');await page.keyboard.press('Escape');
 await page.getByRole('button',{name:'Open: Zebra '+mark,exact:true}).focus();await page.keyboard.press('Enter');await page.getByRole('textbox',{name:'Memo'}).press('End');await page.keyboard.type(' [[Quokka '+mark);await page.keyboard.press('Enter');await page.getByRole('button',{name:'Done'}).click();await closed();
 await searchFor('Quokka');
 await page.goto(origin+'#/settings');await page.locator('#settings-export>summary').click();await page.getByRole('button',{name:'Export all memos'}).click();await Promise.all([page.waitForEvent('download'),save()]);await toast('exported');await page.goto(origin+'#/');
}
const counting=()=>page.getByRole('switch',{name:'Count how I use Memos'});
// Coming from another page, a key that is pressed before the board is there does nothing.
const toBoard=async()=>{await page.goto(origin+'#/');await page.locator('.empty,.tile').first().waitFor();};
const openSetting=async()=>{await page.goto(origin+'#/settings');await page.locator('#settings-analytics').evaluate(section=>{section.open=true;});};
test('nothing at all is counted until it is turned on, and nothing after it is turned off',async()=>{
 await useEverything('one');assert.deepEqual(await numbers(),{},'something was kept without a yes');
 await openSetting();assert.ok(!await counting().isChecked());assert.equal(await page.getByRole('link',{name:'See your numbers'}).count(),0);
 await page.goto(origin+'#/settings/analytics');await page.getByText('Counting is off, and there are no numbers.').waitFor();assert.deepEqual(await numbers(),{});
 await openSetting();await counting().check();const only=await numbers();assert.deepEqual(Object.keys(only),[NUMBERS],'what happened before was counted');
 await toBoard();await useEverything('two');
 assert.deepEqual(await counts(),{memos:3,ticked:1,searches:1,checklists:1,pinned:2,links:1,files:1});
 const kept=JSON.stringify(await numbers());for(const word of ['Quokka','Private','Zebra','Shopping','Saffron','two','one'])assert.ok(!kept.includes(word),word+' was kept');
 const ids=await page.locator('[data-tile]').evaluateAll(all=>all.map(one=>one.dataset.tile));for(const id of ids)assert.ok(!kept.includes(id));
 assert.match(kept.replaceAll('\\',''),/^[{}\[\]":,.a-z0-9-]+$/);
 await openSetting();await counting().uncheck();const last=await numbers();await toBoard();await useEverything('three');
 const {[NUMBERS]:before,...rest}=last,{[NUMBERS]:after,...same}=await numbers();assert.deepEqual(same,rest);assert.equal(after,before);
});
test('a no in one tab stops the other at once, and damaged consent means no',async()=>{
 await openSetting();await counting().check();await toBoard();await write('First','a');assert.equal((await counts()).memos,1);
 const other=await context.newPage();await other.goto(origin+'#/settings/analytics');await other.getByRole('switch',{name:'Count how I use Memos'}).uncheck();await page.bringToFront();
 await write('Second','b');assert.equal((await counts()).memos,1,'the other tab went on counting');await other.close();
 for(const bad of ['{','{"on":true}','{"on":"true","since":"2026-12-01"}','null']){await page.evaluate(([name,bad])=>localStorage.setItem(name,bad),[NUMBERS,bad]);await page.reload();await page.locator('.tile').first().waitFor();await write('More '+bad.length,'c');assert.equal((await counts()).memos,1,bad);}
});
test('the numbers page shows, saves and deletes the numbers, and a year is enough',async()=>{
 await write('Kept memo','x');await page.evaluate(([name,since])=>localStorage.setItem(name,JSON.stringify({on:true,since})),[NUMBERS,await daysAgo(400)]);
 await daysAgo(0,{counts:{memos:2,ticked:5,title:'secret'},times:{saving:{26:3},opening:{43:50}}});await daysAgo(3,{counts:{memos:5,searches:9},problems:{files:1}});await daysAgo(20,{counts:{memos:1}});await daysAgo(200,{counts:{memos:30}});await daysAgo(364,{counts:{ticked:1}});await daysAgo(365,{counts:{memos:100}});await daysAgo(399,{counts:{memos:100}});
 await page.goto(origin+'#/settings');await page.reload();await page.locator('#settings-analytics>summary').click();await page.getByRole('link',{name:'See your numbers'}).click();
 const big=page.locator('.numbers-big strong'),row=name=>page.locator('.numbers-rows li').filter({hasText:name}).locator('b').textContent();
 await big.waitFor();assert.equal(await big.textContent(),'8');assert.equal(await row('Searches'),'9');assert.deepEqual(await page.locator('.numbers-rows span').first().textContent(),'Searches');
 assert.equal(await page.getByText('Problems: 1 with an export or backup.').count(),1);assert.match(await page.locator('.numbers-speed').textContent(),/Opening0\.4s/);
 await page.getByRole('radio',{name:'Week',exact:true}).check();assert.equal(await big.textContent(),'7');await page.getByRole('radio',{name:'Year'}).check();assert.equal(await big.textContent(),'38','old numbers stayed');assert.equal(await page.locator('.numbers-columns>span').count(),52);
 await page.getByRole('radio',{name:'4 weeks'}).check();const plot=page.locator('.numbers-columns');await plot.focus();await page.keyboard.press('ArrowLeft');await page.keyboard.press('ArrowLeft');await page.keyboard.press('ArrowLeft');await page.locator('.numbers-hint').filter({hasText:'5 memos'}).waitFor().catch(async()=>{throw Error('hint: '+await page.locator('.numbers-hint').textContent());});
 await page.keyboard.press('Escape');assert.equal(await page.locator('.numbers-hint').count(),0);const box=await plot.boundingBox();await page.mouse.move(box.x+box.width-3,box.y+40);await page.locator('.numbers-hint').filter({hasText:'2 memos'}).waitFor();await page.mouse.move(5,5);
 const file=await saved(()=>page.getByRole('button',{name:'Save as a file'}).click()),text=file.body.toString();assert.equal(file.name,'goreecloud-memos-analytics.csv');assert.equal(text.trim().split('\r\n').length,6);assert.ok(!text.includes('secret'));
 // A backup of the memos never carries the numbers.
 await page.getByRole('link',{name:'Back to Settings'}).click();await page.waitForFunction(()=>document.activeElement?.closest('#settings-analytics')?.open);await page.locator('#settings-export>summary').click();await page.getByRole('button',{name:'Export all memos'}).click();await page.getByRole('radio',{name:/^Memos backup/}).check();
 const backup=await saved(save);assert.ok(backup.body.includes('Kept memo'));assert.doesNotMatch(backup.body.toString(),/analytics|"counts"|"times"/);
 await page.goto(origin+'#/settings/analytics');await page.getByRole('button',{name:'Delete numbers'}).click();await page.getByRole('dialog').getByRole('button',{name:'Cancel'}).click();assert.equal(await big.textContent(),'8');
 await page.getByRole('button',{name:'Delete numbers'}).click();await page.getByRole('dialog').getByRole('button',{name:'Delete numbers'}).click();await toast('Numbers deleted');assert.equal(await big.textContent(),'0');
 const left=await numbers();assert.deepEqual(Object.keys(left),[NUMBERS]);assert.deepEqual(JSON.parse(left[NUMBERS]),{on:true,since:await daysAgo(0)});
 await counting().uncheck();assert.deepEqual(await numbers(),{},'a no without numbers left something behind');await page.goto(origin+'#/');await tile('Kept memo').waitFor();
});
test('the numbers fit every screen, are quiet when empty and can be read by everyone',async()=>{
 for(const wide of [false,true])for(const [width,height] of [[1280,860],[800,900],[390,844],[320,640],[844,390]]){
  await open({viewport:{width,height}});await openSetting();await counting().check();await page.goto(origin+'#/settings/analytics');await page.locator('.numbers').waitFor();
  assert.equal(await page.locator('.numbers-big strong').textContent(),'0');for(let i=0;i<28;i++)await daysAgo(i,{counts:{memos:(i*7)%5+1111*(i===9),ticked:96},times:{saving:{26:3},searching:{22:9},opening:{43:1}}});await page.reload();await page.locator('.numbers').waitFor();
  if(wide)await page.evaluate(()=>{const sheet=[...document.styleSheets].at(-1);sheet.insertRule('.numbers *{letter-spacing:.06em!important;font-family:Verdana,"DejaVu Sans",sans-serif!important}',sheet.cssRules.length);});
  const outside=await page.evaluate(()=>[document.documentElement.scrollWidth-innerWidth,...[...document.querySelectorAll('.numbers :is(h1,h2,strong,b,dd,dt,button,label,a,p,small,span,summary)')].filter(item=>!item.closest('.unseen')).filter(item=>{const box=item.getBoundingClientRect();return box.width&&(box.right>innerWidth+1||box.left<-1);}).map(item=>item.className+item.textContent.slice(0,30))]);assert.deepEqual(outside,[0],width+(wide?' with wide letters':'')+' is too narrow');if(wide)continue;
  await page.locator('.numbers-meaning>summary').click();
  for(const theme of ['light','dark']){await page.evaluate(theme=>{document.documentElement.dataset.gcTheme=theme;},theme);await accessible(`numbers ${width} ${theme}`);}
 }
 await openSetting();await accessible('analytics setting');
 await page.setViewportSize({width:320,height:640});await page.evaluate(()=>document.querySelectorAll('details').forEach(part=>{part.open=true;}));
 assert.deepEqual(await page.evaluate(()=>[...document.querySelectorAll('.settings :is(button,.button,label,p,h2,summary,dd)')].filter(item=>item.getBoundingClientRect().right>innerWidth+1).map(item=>item.textContent.slice(0,40))),[],'settings are too wide for a small phone');
});
test('on a real phone: a tapped button keeps its color, and words keep clear of the pin',async()=>{
 const phone={viewport:{width:390,height:844},hasTouch:true,isMobile:true,deviceScaleFactor:2};
 await open(phone,{});const next=page.getByRole('button',{name:'Next'});await next.waitFor();
 const color=()=>next.evaluate(button=>getComputedStyle(button).backgroundColor),fresh=await color();await next.tap();await page.getByRole('heading',{name:'Make it yours'}).waitFor();await page.waitForTimeout(500);
 if(await page.evaluate(()=>matchMedia('(hover:none)').matches))assert.equal(await color(),fresh,'the color of a mouse stayed after a tap');
 const words='Words that reach the edge of a memo with ease whatever its width may be';
 for(const options of [phone,{}]){
  await open(options);await fill([memo(1,{body:'I am writing on a blue memo'}),memo(2,{title:words,body:words}),memo(3,{items:[{id:'a',text:words,done:false}]}),memo(4,{body:words+'\n\n'+words+'\n\n'+words}),memo(5,{title:'Mmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmm',pinned:true}),memo(6,{body:'This is actually test help'})]);await still();
  // Measured from the room that words may fill, because no font can be trusted to fill it.
  assert.deepEqual(await page.locator('.tile').evaluateAll(tiles=>tiles.flatMap(tile=>{
   const pin=tile.querySelector('.tile-pin svg').getBoundingClientRect();
   return [...tile.querySelectorAll(':scope>:is(h3,.tile-body,.tile-items)')].filter(part=>part.getBoundingClientRect().top<pin.bottom).map(part=>pin.left-part.getBoundingClientRect().right+parseFloat(getComputedStyle(part).paddingRight)).filter(room=>room<7).map(room=>tile.textContent.slice(0,20)+' '+Math.round(room));})),[],'words can touch the pin');
 }
});
test('the phone layout shows two columns, large targets and the full-screen editor',async()=>{
 await open({viewport:{width:390,height:844},hasTouch:true,isMobile:true,deviceScaleFactor:2});await fill(varied(20));
 assert.equal(new Set((await boxes()).map(b=>Math.round(b.left))).size,2);
 for(const target of await page.locator('.dock a,.dock button,.tile-actions button:visible,.tile-pin').all()){const box=await target.boundingBox();if(box)assert.ok(box.width>=40&&box.height>=40,JSON.stringify(box));}
 await shoot('phone-board');await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:'New memo'}).tap();
 await page.waitForTimeout(400);const box=await page.getByRole('dialog').boundingBox();assert.deepEqual([box.width,box.height],[390,844]);await page.getByLabel('Title').fill('Phone');await page.getByRole('button',{name:'Done'}).tap();await tile('Phone').waitFor();await accessible('phone board');
});

const palette=()=>page.getByRole('dialog',{name:'All colors'}),ownColor=()=>page.getByRole('dialog',{name:'Your own color'}),circles=()=>page.getByRole('dialog',{name:/^(Edit|New) memo$/}).getByRole('group',{name:'Color'}).locator('>button');
const openFirst=async()=>{await page.getByRole('button',{name:'Open: Memo 1',exact:true}).click();await page.getByRole('dialog',{name:'Edit memo'}).waitFor();await page.waitForTimeout(350);};
const inView=target=>target.evaluate(node=>{const box=node.getBoundingClientRect();return box.left>=0&&box.top>=0&&box.right<=innerWidth+.5&&box.bottom<=innerHeight+.5&&[...node.querySelectorAll('button,input:not(.own-range input)')].every(one=>{const at=one.getBoundingClientRect();return at.left>=0&&at.right<=innerWidth+.5;});});
test('on a computer, the circles stay beside the tools and Done stays on the right',async()=>{
 await open();await page.keyboard.press('c');await page.getByLabel('Title').fill('Shop');await page.getByRole('button',{name:'Discard'}).waitFor();await page.waitForTimeout(400);
 const box=selector=>page.locator(selector).first().boundingBox(),[foot,tools,colors,done]=await Promise.all(['.editor-foot','.editor-tools','.editor-foot .swatches','.editor-foot .primary'].map(box));
 const right=one=>one.x+one.width;
 assert.ok(colors.x>right(tools)&&colors.y<tools.y+tools.height,'the circles left the row of the tools');
 assert.ok(right(foot)-right(done)<=17&&right(foot)-right(colors)<=17,'Done or the circles left the right side');
});
test('all twenty colors are behind the plus, with their names, and the last ones come to the front',async()=>{
 for(const colorScheme of ['light','dark']){
  await open({colorScheme});await fill([memo(1,{color:'moss'}),memo(2)]);await openFirst();
  assert.deepEqual(await circles().evaluateAll(all=>all.map(one=>one.getAttribute('aria-label'))),['Green','Plain','Coral','Sky','Lavender','All colors']);assert.equal(await circles().first().getAttribute('aria-pressed'),'true','Moss is shown as Green');
  await page.getByRole('button',{name:'All colors'}).click();await palette().waitFor();assert.equal(await palette().locator('.palette-grid button').count(),20);assert.ok(await inView(palette()));await accessible('all colors '+colorScheme);await shoot('colors-'+colorScheme);
  await page.keyboard.press('Escape');await palette().waitFor({state:'detached'});assert.ok(await page.getByRole('dialog',{name:'Edit memo'}).isVisible(),'Escape closed the memo too');
  assert.equal(await page.evaluate(()=>document.activeElement.getAttribute('aria-label')),'All colors');
 }
 // Open with the keyboard. The chosen swatch must actually receive focus before navigation.
 const plus=page.getByRole('button',{name:'All colors'});await plus.focus();await plus.press('Enter');
 const focused=name=>page.waitForFunction(name=>document.querySelector('.palette-grid button:focus')?.textContent?.trim()===name,name);
 await focused('Green');await page.keyboard.press('ArrowRight');await focused('Emerald');await page.keyboard.press('ArrowDown');await focused('Indigo');await page.keyboard.press('Enter');await palette().waitFor({state:'detached'});
 // Closing the palette is not itself proof that React has rendered the new selection.
 await circles().first().and(page.locator('[aria-label=Indigo][aria-pressed=true]')).waitFor();
 assert.equal(await circles().first().getAttribute('aria-label'),'Indigo','the arrow keys move through the colors');
 await page.getByRole('button',{name:'Done'}).click();await toast('Saved');assert.equal((await stored('m-1')).color,'indigo');assert.equal((await stored('m-1')).updatedAt,memo(1).updatedAt,'a new color gave the memo a new date');
 await page.reload();await page.locator('.tile.paper-indigo').waitFor();await page.getByRole('button',{name:'Open: Memo 2',exact:true}).click();await page.getByRole('dialog',{name:'Edit memo'}).waitFor();
 assert.deepEqual((await circles().evaluateAll(all=>all.map(one=>one.getAttribute('aria-label')))).slice(0,2),['Plain','Indigo']);
});
test('a color of your own: dragged, typed in three ways, readable in light and dark, and kept',async()=>{
 await open();await fill([memo(1),memo(2)]);await openFirst();await page.getByRole('button',{name:'All colors'}).click();await palette().getByRole('button',{name:'Your own color'}).click();await ownColor().waitFor();assert.ok(await inView(ownColor()));await accessible('own color');await shoot('colors-own');
 const text=ownColor().locator('.own-words input'),use=ownColor().getByRole('button',{name:'Use this color'});
 await text.fill('#12');assert.ok(await use.isDisabled());await ownColor().getByText('Write it like #3E8FB0').waitFor();
 await ownColor().getByRole('button',{name:'RGB'}).click();await text.fill('230, 107, 115');await ownColor().getByRole('button',{name:'HEX'}).click();assert.equal(await text.inputValue(),'#E66B73');
 const field=await ownColor().locator('.own-field').boundingBox();await page.mouse.move(field.x+10,field.y+10);await page.mouse.down();await page.mouse.move(field.x+field.width+40,field.y-40,{steps:4});await page.mouse.up();assert.match(await text.inputValue(),/^#FF00/,'dragging to the corner gives the full color');
 await ownColor().getByRole('button',{name:'HSL'}).click();await text.fill('197, 48%, 47%');await use.click();await ownColor().waitFor({state:'detached'});
 await page.getByRole('button',{name:'Done'}).click();await toast('Saved');assert.equal((await stored('m-1')).color,'#3e91b1');
 const back=()=>tile('Memo 1').evaluate(node=>getComputedStyle(node).backgroundColor),light=await back();assert.notEqual(light,await tile('Memo 2').evaluate(node=>getComputedStyle(node).backgroundColor));
 await page.emulateMedia({colorScheme:'dark'});await page.waitForTimeout(300);assert.notEqual(await back(),light);await accessible('a board with an own color, dark');
 await page.reload();await page.locator('.tile.paper-own').waitFor();
});
test('on a narrow phone the colors rise from the bottom, from the menu of a memo and for several at once',async()=>{
 await open({viewport:{width:340,height:740},hasTouch:true,isMobile:true});await fill([memo(1),memo(2)]);
 await page.getByRole('button',{name:'More actions: Memo 1'}).tap();await page.getByRole('menu').waitFor();assert.ok(await inView(page.getByRole('menu')));
 await page.getByRole('menuitem',{name:'All colors'}).tap();await palette().waitFor();await page.waitForTimeout(200);assert.ok(await inView(palette()));assert.ok(Math.abs((await palette().boundingBox()).y+(await palette().boundingBox()).height-740)<=1,'it is not at the bottom');await shoot('phone-colors');
 for(const button of await palette().locator('.palette-grid button').all())assert.ok((await button.boundingBox()).height>=48);
 await palette().getByRole('button',{name:'Slate'}).tap();await page.locator('.tile.paper-slate').waitFor();assert.equal(await page.getByRole('menu').count(),0);
});
test('a color that only a newer app knows is shown plain and stays with the memo',async()=>{
 for(const colorScheme of ['light','dark']){
  await open({colorScheme});await fill([memo(1,{color:'future-1'}),memo(2),memo(3,{color:'future-2'}),memo(4,{color:'moss'})]);
  const back=async n=>tile('Memo '+n).evaluate(node=>getComputedStyle(node).backgroundColor),plain=await back(2);
  assert.equal(await back(1),plain);assert.equal(await back(3),plain);assert.notEqual(await back(4),plain);
 }
 await openFirst();await page.getByLabel('Title').fill('Memo one');await page.getByRole('button',{name:'Done'}).click();await toast('Saved');
 assert.equal((await stored('m-1')).color,'future-1');assert.equal((await stored('m-1')).title,'Memo one');
});

// A page of a recipe as a camera would see it: on wood, a little askew, half in a shadow.
const paper=(lines,turns=0)=>page.evaluate(async({lines,turns})=>{
 const canvas=document.createElement('canvas');canvas.width=900;canvas.height=1100;const c=canvas.getContext('2d');c.translate(450,550);c.rotate(turns*Math.PI/2);
 const w=turns%2?1100:900,h=turns%2?900:1100;c.fillStyle='#7d5334';c.fillRect(-w/2,-h/2,w,h);c.rotate(-.03);c.fillStyle='#f6f0e2';c.fillRect(-340,-400,680,800);c.fillStyle='#2f2a20';
 lines.forEach((line,i)=>{c.font=(i?'30px':'bold 38px')+' serif';c.fillText(line,-280,-310+i*58);});
 const shade=c.createLinearGradient(-340,-400,340,400);shade.addColorStop(.45,'rgba(0,0,0,0)');shade.addColorStop(.6,'rgba(0,0,0,.5)');c.fillStyle=shade;c.fillRect(-340,-400,680,800);
 const blob=await new Promise(done=>canvas.toBlob(done,'image/png'));return [...new Uint8Array(await blob.arrayBuffer())];
},{lines,turns}).then(bytes=>({name:'photo.png',mimeType:'image/png',buffer:Buffer.from(bytes)}));
const cake=['LEMON CAKE','200 g flour','150 g sugar','3 eggs','2 lemons','120 g butter'];
const lineFields=()=>page.locator('.photo-rows input').evaluateAll(nodes=>nodes.map(node=>node.value));
const photo=()=>page.getByRole('dialog',{name:'Found in your photo'});
test('words from a photo are shown first and then go into the memo, without the photo',async()=>{
 const recipe=await paper(cake);await page.keyboard.press('c');await page.getByLabel('Title').fill('Lemon cake');await page.getByRole('textbox',{name:'Memo'}).fill('For Sunday, when Ana comes.');
 await page.getByRole('button',{name:'Text from a photo'}).click();await page.getByText('It is not sent anywhere.').waitFor();assert.equal(await page.getByText('Take a photo').count(),0,'a computer offers a camera');
 await accessible('choosing a photo');await shoot('photo-choose');
 await page.getByLabel('Choose a photo').setInputFiles({name:'notes.txt',mimeType:'text/plain',buffer:Buffer.from('words')});await page.getByText('This file cannot be opened as a picture.').waitFor();
 await page.getByLabel('Choose a photo').setInputFiles(recipe);await photo().waitFor({timeout:60_000});
 assert.deepEqual(await lineFields(),cake.slice(1),'the name of the memo is said twice, or a line is missing');await photo().getByText('5 of 6 lines').waitFor();assert.equal(await page.locator('.photo-picture rect').count(),6);
 await accessible('what was found');await shoot('photo-found');
 await photo().getByLabel('Line 3',{exact:true}).fill('4 eggs');await photo().getByRole('button',{name:'Leave out line 5'}).click();await photo().getByText('4 of 6 lines').waitFor();
 await photo().getByRole('radio',{name:'Text'}).check();assert.equal(await photo().getByRole('textbox',{name:'Text'}).inputValue(),'200 g flour\n150 g sugar\n4 eggs\n2 lemons');await photo().getByRole('radio',{name:'List'}).check();
 await photo().getByRole('button',{name:'Add to memo'}).click();await page.getByText('4 items added from your photo').waitFor();await shoot('photo-added');
 const items=()=>page.locator('.editor-item input[type=text]').evaluateAll(nodes=>nodes.map(node=>node.value));
 assert.deepEqual(await items(),['200 g flour','150 g sugar','4 eggs','2 lemons']);assert.equal(await page.getByRole('textbox',{name:'Memo'}).inputValue(),'For Sunday, when Ana comes.');
 await page.locator('.editor-note').getByRole('button',{name:'Undo'}).click();assert.deepEqual(await items(),[]);assert.equal(await page.getByText('added from your photo').count(),0);
 await page.getByRole('button',{name:'Redo'}).click();assert.equal((await items()).length,4);await page.getByRole('button',{name:'Done'}).click();await toast('Saved');
 const stored=await page.evaluate(async()=>{const db=await new Promise(done=>{const r=indexedDB.open('goreecloud-memos-development');r.onsuccess=()=>done(r.result);}),rows=await new Promise(done=>{const r=db.transaction('memos').objectStore('memos').getAll();r.onsuccess=()=>done(r.result);});db.close();return JSON.stringify(rows);});
 assert.ok(stored.includes('4 eggs')&&!/image|blob:|base64/.test(stored)&&stored.length<1500,'more than words was stored');
});
test('a photo on its side is turned, a pasted picture is read, and an empty one says so',async()=>{
 const side=await paper(cake,1),empty=await paper([]);await page.keyboard.press('c');
 const paste=file=>page.evaluate(bytes=>{const data=new DataTransfer();data.items.add(new File([new Uint8Array(bytes)],'picture.png',{type:'image/png'}));const event=new Event('paste',{bubbles:true,cancelable:true});Object.defineProperty(event,'clipboardData',{value:data});(document.querySelector('.photo-body')??document.querySelector('.editor-body')).dispatchEvent(event);},[...file.buffer]);
 await paste(side);await photo().waitFor({timeout:60_000});assert.deepEqual(await lineFields(),cake);await shoot('photo-side');
 await photo().getByLabel('Another photo').setInputFiles(empty);await page.getByText('No words were found in this photo.').waitFor({timeout:60_000});
 await page.keyboard.press('Escape');assert.equal(await page.getByRole('dialog',{name:'New memo'}).count(),1,'the memo closed too');
});
test('the part that reads photos is no way out of the browser',async()=>{
 const starting=page.waitForEvent('worker');
 const found=await page.evaluate(()=>new Promise((done,fail)=>{const worker=window.reading=new Worker(new URL('reader/reader.js',document.baseURI));worker.onmessage=event=>done(event.data);worker.onerror=()=>fail(Error('no reader'));worker.postMessage({pixels:new Uint8Array(10_000).fill(255),width:100,height:100});}));
 assert.deepEqual(found,{lines:[],turns:0});
 const open=await (await starting).evaluate(()=>['fetch','XMLHttpRequest','WebSocket','EventSource','WebTransport','BroadcastChannel','Worker','importScripts','indexedDB','caches'].filter(name=>typeof self[name]!=='undefined'));
 assert.deepEqual(open,[]);await page.evaluate(()=>window.reading.terminate());
});
test('a phone offers its camera for the photo, and everything fits',async()=>{
 await open({viewport:{width:390,height:844},isMobile:true,hasTouch:true,deviceScaleFactor:2});const recipe=await paper(cake);
 await page.getByRole('button',{name:'New memo'}).first().click();await page.getByRole('button',{name:'Text from a photo'}).click();await page.getByText('It is not sent anywhere.').waitFor();
 if(await page.evaluate(()=>matchMedia('(pointer:coarse)').matches)){assert.equal(await page.getByLabel('Take a photo').getAttribute('capture'),'environment');}
 await shoot('photo-phone-choose');await page.getByLabel('Choose a photo').setInputFiles(recipe);await photo().waitFor({timeout:60_000});await shoot('photo-phone-found');
 const box=await photo().getByRole('button',{name:'Add to memo'}).boundingBox();assert.ok(box.y+box.height<=844&&box.x+box.width<=390);assert.equal(await page.evaluate(()=>document.querySelector('.photo').scrollWidth<=innerWidth),true);
 await photo().getByRole('button',{name:'Add to memo'}).click();await page.getByText('6 items added from your photo').waitFor();await shoot('photo-phone-added');
});
