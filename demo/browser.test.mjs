import {test} from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {readFile,readdir} from 'node:fs/promises';
import {extname,join} from 'node:path';
import {launch,contextOptions} from '../e2e/browser.mjs';
import {createRequire} from 'node:module';
const require=createRequire(import.meta.url);

const dist='dist-demo',types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.png':'image/png','.webmanifest':'application/manifest+json'};
test('isolated demo exercises actual browser workflows without persistent state or external requests',async()=>{
 const files=new Set(await readdir(dist,{recursive:true,withFileTypes:true}).then(rows=>rows.filter(row=>row.isFile()).map(row=>join(row.parentPath,row.name).slice(dist.length+1))));
 const unexpected=[];
 const server=http.createServer(async(req,res)=>{
  const path=req.url==='/'?'index.html':req.url.slice(1);
  if(!files.has(path)){unexpected.push(req.url);res.writeHead(404).end();return;}
  res.writeHead(200,{'Content-Type':types[extname(path)]??'application/octet-stream','Cache-Control':'no-store','Content-Security-Policy':"frame-ancestors 'none'",'Permissions-Policy':'camera=(), microphone=(), geolocation=()'}).end(await readFile(join(dist,path)));
 });
 await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
 const origin='http://127.0.0.1:'+server.address().port;
 let browser;
 try{
  browser=await launch();
  const context=await browser.newContext(contextOptions({viewport:{width:1100,height:850}}));
  const errors=[],external=[];
  await context.route('**/*',route=>{if(new URL(route.request().url()).origin!==origin){external.push(route.request().url());return route.abort();}return route.continue();});
  await context.addInitScript(()=>{
   const calls=[];Object.defineProperty(window,'demoStorageCalls',{value:calls});
   for(const name of ['getItem','setItem','removeItem','clear']){const original=Storage.prototype[name];Storage.prototype[name]=function(...args){calls.push(name);return original.apply(this,args);};}
   const open=IDBFactory.prototype.open;IDBFactory.prototype.open=function(...args){calls.push('indexedDB.open');return open.apply(this,args);};
  });
  const page=await context.newPage();page.on('pageerror',error=>errors.push(String(error)));await page.goto(origin);
  await page.getByRole('heading',{name:'Weekend garden'}).waitFor();
  await page.waitForFunction(()=>!!navigator.serviceWorker.controller);
  // The CSP refuses even a same-origin connection; no request may reach the server.
  assert.equal(await page.evaluate(async()=>{try{await fetch('/api/private');return 'allowed';}catch{return 'denied';}}),'denied');
  const axe=await readFile(require.resolve('axe-core/axe.min.js'),'utf8');
  const audit=async()=>{await page.evaluate(axe);const found=await page.evaluate(()=>window.axe.run(document,{runOnly:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']}));assert.deepEqual(found.violations.map(v=>v.id+': '+v.nodes.map(n=>n.target.join(' ')).join('; ')),[]);};
  await audit();
  await page.getByRole('button',{name:'Save sample'}).click();await page.getByRole('status').filter({hasText:'Enter a title'}).waitFor();
  await page.getByLabel('Title',{exact:true}).fill('Fictional field notes');
  await page.getByLabel('Note',{exact:true}).fill('<img src="https://example.invalid/blocked">');
  await page.getByRole('button',{name:'Save sample'}).click();
  const tile=page.locator('article').filter({has:page.getByRole('heading',{name:'Fictional field notes'})});
  await tile.waitFor();assert.match(await tile.innerText(),/<img src=/);assert.equal(await tile.locator('img').count(),0);
  await tile.getByRole('button',{name:'Pin',exact:true}).click();await tile.getByRole('button',{name:'Unpin'}).waitFor();
  await tile.getByRole('button',{name:'Archive',exact:true}).click();
  await page.getByLabel('Board view').getByRole('button',{name:'Archive',exact:true}).click();
  await tile.getByRole('button',{name:'Restore'}).click();
  await page.getByRole('button',{name:'Board',exact:true}).click();await tile.waitFor();
  await page.getByRole('checkbox',{name:'Pack a blanket'}).check();
  assert.equal(await page.getByRole('checkbox',{name:'Pack a blanket'}).isChecked(),true);
  await page.getByRole('searchbox').fill('Fictional field notes');await tile.waitFor();assert.equal(await page.locator('article').count(),1);
  const independent=await context.newPage();await independent.goto(origin);await independent.getByRole('heading',{name:'Weekend garden'}).waitFor();
  assert.equal(await independent.getByRole('heading',{name:'Fictional field notes'}).count(),0);assert.equal(await independent.getByRole('checkbox',{name:'Pack a blanket'}).isChecked(),false);
  await independent.close();
  await page.getByRole('button',{name:'Reset demo'}).click();await page.getByRole('heading',{name:'Weekend garden'}).waitFor();
  assert.equal(await page.getByRole('heading',{name:'Fictional field notes'}).count(),0);
  assert.equal(await page.getByRole('checkbox',{name:'Pack a blanket'}).isChecked(),false);
  await page.getByRole('button',{name:'Dark theme'}).click();assert.equal(await page.locator('html').getAttribute('data-gc-theme'),'dark');
  await page.setViewportSize({width:360,height:760});await page.waitForFunction(()=>document.documentElement.scrollWidth<=innerWidth);await audit();
  assert.deepEqual(await page.evaluate(()=>window.demoStorageCalls),[]);
  const cache=await page.evaluate(async()=>{const names=await caches.keys();return {names,urls:await Promise.all(names.map(async name=>(await (await caches.open(name)).keys()).map(x=>new URL(x.url).pathname)))}});
  assert.equal(cache.names.length,1);assert.match(cache.names[0],/^memos-demo-/);
  assert.ok(cache.urls.flat().every(url=>url==='/'||files.has(url.slice(1))));
  await context.setOffline(true);await page.reload();await page.getByRole('heading',{name:'Weekend garden'}).waitFor();await context.setOffline(false);
  const second=await context.newPage();await second.goto(origin);await second.getByRole('heading',{name:'Weekend garden'}).waitFor();
  assert.deepEqual(await second.evaluate(()=>window.demoStorageCalls),[]);
  assert.deepEqual(errors,[]);assert.deepEqual(external,[]);assert.deepEqual(unexpected,[]);
  await context.close();
 }finally{await browser?.close();await new Promise(resolve=>{server.close(resolve);server.closeAllConnections();});}
});
