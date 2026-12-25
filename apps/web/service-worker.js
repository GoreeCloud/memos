// Keeps one complete, verified copy of the app in the browser so the board opens without a
// connection. The build puts VERSION and FILES (address, SHA-256) above this line.
// It answers only for the app's own files, sees no memo and stores nothing else.
const PREFIX='memos-app-',CACHE=PREFIX+VERSION,SCOPE=self.registration.scope;
const home=new URL('./',SCOPE).href,known=new Set(FILES.map(([path])=>new URL(path,SCOPE).href));

self.addEventListener('install',event=>event.waitUntil(save()));
// A copy is kept whole or not at all: a file that is missing or differs from the build stops
// the update, and the version already in use carries on.
async function save(){
 const cache=await caches.open(CACHE);
 try{
  await Promise.all(FILES.map(async([path,integrity])=>{
   const response=await fetch(new Request(new URL(path,SCOPE),{cache:'reload',credentials:'same-origin',integrity}));
   if(!response.ok||response.redirected)throw Error('Could not keep '+path);
   await cache.put(new URL(path,SCOPE).href,response);
  }));
 }catch(error){await caches.delete(CACHE);throw error;}
}

self.addEventListener('activate',event=>event.waitUntil((async()=>{
 for(const name of await caches.keys())if(name.startsWith(PREFIX)&&name!==CACHE)await caches.delete(name);
 await self.clients.claim();
})()));

// A new version waits until the person asks for it, so nothing changes under their hands.
self.addEventListener('message',event=>{if(event.data==='use-new-version')void self.skipWaiting();});

self.addEventListener('fetch',event=>{
 const {request}=event;if(request.method!=='GET')return;
 const url=new URL(request.url);url.hash='';url.search='';
 const address=url.href===new URL('index.html',SCOPE).href?home:url.href;
 if(known.has(address))event.respondWith(caches.open(CACHE).then(cache=>cache.match(address)).then(kept=>kept??fetch(request)));
});
