// Opens the built app without a server, and moves between versions of it.
import {test,before,after,beforeEach,afterEach} from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {cp,mkdtemp,readdir,readFile,rm,writeFile,mkdir} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {extname,join,normalize} from 'node:path';
import {writeServiceWorker} from '../scripts/offline.js';
import {launch} from './browser.mjs';

const dist=process.env.MEMOS_DIST??'dist',shots=process.env.MEMOS_SHOTS;
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml','.png':'image/png','.ico':'image/x-icon','.webmanifest':'application/manifest+json'};
let browser,context,page,server,port,folder,served,problems;

before(async()=>{browser=await launch();if(shots)await mkdir(shots,{recursive:true});});
after(()=>browser?.close());
beforeEach(async()=>{
 folder=await mkdtemp(join(tmpdir(),'memos-'));await cp(dist,folder,{recursive:true});port=0;served=[];problems=[];await online();
 context=await browser.newContext({viewport:{width:1280,height:860}});context.setDefaultTimeout(8_000);
 await context.addInitScript(()=>{const key='goreecloud-memos-preferences';if(!localStorage.getItem(key))localStorage.setItem(key,'{"welcomed":true,"tipsOff":true}');});
 page=await visit();
});
afterEach(async()=>{await context.close();await offline();await rm(folder,{recursive:true,force:true});assert.deepEqual(problems,[]);});

// Going offline closes the server and its connections, so nothing can answer but the browser.
async function online(){
 server=http.createServer(async(request,response)=>{
  const path=normalize(new URL(request.url,'http://local').pathname);served.push(path);
  try{const body=await readFile(join(folder,path==='/'?'index.html':path));response.writeHead(200,{'content-type':types[extname(path)||'.html']??'application/octet-stream','cache-control':'max-age=600'}).end(body);}
  catch{response.writeHead(404).end('missing');}
 });
 await new Promise((done,fail)=>{server.once('error',fail);server.listen(port,'127.0.0.1',done);});port=server.address().port;
}
async function offline(){if(!server)return;const closing=new Promise(done=>server.close(done));server.closeAllConnections();await closing;server=undefined;}
async function visit(){const tab=await context.newPage();tab.on('pageerror',error=>problems.push(String(error)));await tab.goto(`http://127.0.0.1:${port}/`);await tab.locator('.empty,.tile').first().waitFor();return tab;}
const kept=tab=>tab.evaluate(async()=>{const {active}=await navigator.serviceWorker.ready;if(active.state!=='activated')await new Promise(done=>active.addEventListener('statechange',()=>active.state==='activated'&&done()));});
const caches=tab=>tab.evaluate(()=>window.caches.keys());
async function write(tab,title){await tab.keyboard.press('c');await tab.getByLabel('Title').fill(title);await tab.getByRole('button',{name:'Done'}).click();await tab.getByRole('button',{name:'Open: '+title}).waitFor();}
// A new version of the app: the same build with another page title.
async function publish(title){const file=join(folder,'index.html');await writeFile(file,(await readFile(file,'utf8')).replace(/<title>.*<\/title>/,`<title>${title}</title>`));return writeServiceWorker(folder);}
const update=tab=>tab.evaluate(async()=>{const registration=await navigator.serviceWorker.getRegistration();await registration.update().catch(()=>{});});
const banner=tab=>tab.getByText('A new version of Memos is ready.');

test('the board opens and saves without a connection after one visit',async()=>{
 await kept(page);await write(page,'Before');await offline();
 await page.reload();await page.getByRole('button',{name:'Open: Before'}).waitFor();await write(page,'During');
 const second=await visit();await second.getByRole('button',{name:'Open: During'}).waitFor();
 assert.ok(await second.evaluate(()=>getComputedStyle(document.querySelector('.tile')).position==='relative'),'styles are missing');
 await second.goto(`http://127.0.0.1:${port}/#/settings`);await second.locator('#settings-privacy>summary').click();await second.getByText('Memos opens without a connection in this browser.').waitFor();
 await second.locator('#settings-about>summary').click();assert.ok(await second.locator('.about-head img').evaluate(async image=>{await image.decode();return image.naturalWidth>0;}));
 await second.getByRole('button',{name:'Check for a new version'}).click();await second.getByText('could not check for a new version').waitFor();
});
test('a new version waits, never touches open writing, and starts when asked',async()=>{
 await kept(page);const writing=await visit();await writing.keyboard.press('c');await writing.getByRole('textbox',{name:'Memo'}).fill('Half a sentence');
 await publish('Memos two');await update(page);await banner(page).waitFor();
 assert.equal(await page.title(),'Memos');if(shots)await page.screenshot({path:join(shots,'new-version.png')});
 await page.locator('.banner').filter({hasText:'new version'}).getByRole('button',{name:'Reload'}).click();await page.waitForFunction(()=>document.title==='Memos two');
 assert.equal(await writing.getByRole('textbox',{name:'Memo'}).inputValue(),'Half a sentence');assert.equal(await writing.title(),'Memos');
 await writing.getByRole('button',{name:'Done'}).click();await writing.getByRole('button',{name:'Open: Half a sentence'}).waitFor();await banner(writing).waitFor();
 assert.equal((await caches(page)).length,1,'the old copy was not removed');
 await offline();await writing.reload();await writing.getByRole('button',{name:'Open: Half a sentence'}).waitFor();assert.equal(await writing.title(),'Memos two');
});
test('a draft survives a change of version',async()=>{
 await kept(page);await page.keyboard.press('c');await page.getByRole('textbox',{name:'Memo'}).fill('Not finished');await page.getByText('Draft kept in this browser').waitFor();
 await page.reload();await page.getByText('You left a memo unfinished.').waitFor();
 await publish('Memos two');await update(page);await page.locator('.banner').filter({hasText:'new version'}).getByRole('button',{name:'Reload'}).click();
 await page.waitForFunction(()=>document.title==='Memos two');await page.getByRole('button',{name:'Continue'}).click();assert.equal(await page.getByRole('textbox',{name:'Memo'}).inputValue(),'Not finished');
});
test('a damaged or half-uploaded version is refused and the old one keeps working',async()=>{
 await kept(page);const before=await caches(page);
 for(const spoil of [file=>writeFile(file,'broken'),file=>rm(file)]){
  await publish('Memos '+Math.random());const asset=(await readdir(folder,{recursive:true})).find(name=>name.endsWith('.css')),file=join(folder,asset),good=await readFile(file);
  await spoil(file);await update(page);await page.waitForTimeout(700);
  assert.equal(await banner(page).count(),0);assert.deepEqual(await caches(page),before);await writeFile(file,good);
 }
 await offline();await page.reload();await page.locator('.empty').waitFor();assert.equal(await page.title(),'Memos');
});
test('the way back to an earlier version is an ordinary update',async()=>{
 const first=await readFile(join(folder,'index.html'));await kept(page);await write(page,'Stays');
 const move=async title=>{await update(page);await page.locator('.banner').filter({hasText:'new version'}).getByRole('button',{name:'Reload'}).click();await page.waitForFunction(expected=>document.title===expected,title);await page.getByRole('button',{name:'Open: Stays'}).waitFor();};
 await publish('Memos two');await move('Memos two');
 await writeFile(join(folder,'index.html'),first);writeServiceWorker(folder);await move('Memos');
});
test('the kept copy answers only for the files of the app',async()=>{
 await kept(page);
 const files=await page.evaluate(async()=>{const [name]=await window.caches.keys();return (await (await window.caches.open(name)).keys()).map(request=>new URL(request.url).pathname);});
 const built=(await readdir(folder,{recursive:true,withFileTypes:true})).filter(entry=>entry.isFile()&&entry.name!=='sw.js'&&!entry.parentPath.endsWith('reader')).length;
 assert.equal(files.length,built);assert.ok(!files.includes('/sw.js'));
 served.length=0;const other=await context.newPage(),response=await other.goto(`http://127.0.0.1:${port}/api/memos`);
 assert.equal(response.status(),404);assert.deepEqual(served.filter(path=>path.startsWith('/api')),['/api/memos']);
});
test('the part that reads photos is kept on first use, outlives a new version, and a changed file is refused',async()=>{
 const read=tab=>tab.evaluate(()=>new Promise(done=>{const worker=new Worker(new URL('reader/reader.js',document.baseURI));worker.onmessage=event=>done(event.data.failed?'failed':'read');worker.onerror=event=>{event.preventDefault();done('failed');};worker.postMessage({pixels:new Uint8Array(10_000).fill(255),width:100,height:100});}));
 await kept(page);await page.reload();await page.locator('.empty').waitFor();assert.equal(served.filter(path=>path.startsWith('/reader')).length,0,'it was fetched before anybody asked');
 const engine=join(folder,'reader','engine.js'),good=await readFile(engine);await writeFile(engine,good+'\n;');assert.equal(await read(page),'failed');await writeFile(engine,good);
 assert.equal(await read(page),'read');
 await publish('Memos two');await update(page);await page.locator('.banner').filter({hasText:'new version'}).getByRole('button',{name:'Reload'}).click();await page.waitForFunction(()=>document.title==='Memos two');
 await offline();await page.reload();await page.locator('.empty').waitFor();assert.equal(await read(page),'read');
});
