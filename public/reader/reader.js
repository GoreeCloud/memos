// Reads printed words in a picture, on this device. The web app runs it as a worker, and the Android app in a page
// without the internet. It gets plain gray pixels, so no picture file ever reaches the engine.
'use strict';
(scope=>{
 const SURE=80,WIDE=2;let engine,api;
 async function start(files){
  if(api)return;
  engine=await scope.TesseractCore({wasmBinary:files.engine,print:()=>{},printErr:()=>{}});
  engine.FS.writeFile('eng.traineddata',new Uint8Array(files.words));
  api=new engine.TessBaseAPI();
  // 1 is the engine for lines. The older one for single letters is not part of this build.
  if(api.Init(null,'eng',1))throw Error('The engine did not start');
  api.SetPageSegMode(3);api.SetVariable('user_defined_dpi','300');
 }
 function look(pixels,width,height){
  const at=engine._malloc(pixels.length);
  try{
   engine.HEAPU8.set(pixels,at);api.SetImage(at,width,height,1,width);
   if(api.Recognize(null))throw Error('The picture could not be read');
   return tidy(api.GetTSVText(0));
  }finally{api.Clear();engine._free(at);}
 }
 // The engine gives words with their place. Spots, lines and shadows come out as words nobody wrote, so they are left out.
 function tidy(table){
  const lines=new Map();let sum=0,count=0;
  for(const row of table.split('\n')){
   const cell=row.split('\t');if(cell[0]!=='5')continue;
   const text=(cell[11]||'').trim(),sure=+cell[10];if(!text||sure<40)continue;
   const key=cell.slice(1,5).join(),[x,y,w,h]=cell.slice(6,10).map(Number);let line=lines.get(key);
   if(!line)lines.set(key,line={words:[],left:x,top:y,right:x+w,bottom:y+h});
   line.words.push(text);line.left=Math.min(line.left,x);line.top=Math.min(line.top,y);line.right=Math.max(line.right,x+w);line.bottom=Math.max(line.bottom,y+h);
   sum+=sure*text.length;count+=text.length;
  }
  const kept=[...lines.values()].map(({words,...box})=>({text:words.join(' '),...box})).filter(line=>/[\p{L}\p{N}]/u.test(line.text));
  // Prices stand in a column of their own. They belong to the line they are on.
  for(const price of kept.filter(line=>/^[\d.,:€$£%\s-]+$/.test(line.text))){
   const middle=(price.top+price.bottom)/2,beside=kept.filter(line=>line!==price&&line.right<=price.left&&line.top<middle&&line.bottom>middle&&/\p{L}/u.test(line.text)).sort((a,b)=>b.right-a.right)[0];
   if(!beside)continue;
   beside.text+=' '+price.text;beside.right=price.right;beside.top=Math.min(beside.top,price.top);beside.bottom=Math.max(beside.bottom,price.bottom);kept.splice(kept.indexOf(price),1);
  }
  return {lines:kept,sure:count?sum/count:0,letters:count};
 }
 // A shadow over half of a page makes its words as dark as the paper there. Every spot is compared with the light around it.
 function even(pixels,width,height){
  const step=16,w=Math.ceil(width/step),h=Math.ceil(height/step),light=new Float32Array(w*h);
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
   const seen=[];for(let v=y*step;v<Math.min(height,(y+1)*step);v+=3)for(let u=x*step;u<Math.min(width,(x+1)*step);u+=3)seen.push(pixels[v*width+u]);
   seen.sort((a,b)=>a-b);light[y*w+x]=seen[Math.floor(seen.length*.85)];
  }
  // Brightest and then darkest around: this fills in large dark letters and leaves the edge of a shadow where it is.
  const around=(from,pick)=>{const to=new Float32Array(w*h);for(let y=0;y<h;y++)for(let x=0;x<w;x++){let value=from[y*w+x];for(let v=Math.max(0,y-WIDE);v<=Math.min(h-1,y+WIDE);v++)for(let u=Math.max(0,x-WIDE);u<=Math.min(w-1,x+WIDE);u++)value=pick(value,from[v*w+u]);to[y*w+x]=value;}return to;};
  const smooth=around(around(light,Math.max),Math.min);
  const out=new Uint8Array(pixels.length);
  for(let y=0;y<height;y++){
   const fy=Math.max(0,Math.min(h-1,y/step-.5)),y0=Math.floor(fy),y1=Math.min(h-1,y0+1),ty=fy-y0;
   for(let x=0;x<width;x++){const fx=Math.max(0,Math.min(w-1,x/step-.5)),x0=Math.floor(fx),x1=Math.min(w-1,x0+1),tx=fx-x0;
    const paper=(smooth[y0*w+x0]*(1-tx)+smooth[y0*w+x1]*tx)*(1-ty)+(smooth[y1*w+x0]*(1-tx)+smooth[y1*w+x1]*tx)*ty;
    out[y*width+x]=Math.min(255,pixels[y*width+x]*235/Math.max(24,paper));}
  }
  return out;
 }
 function turned(pixels,width,height){
  const out=new Uint8Array(pixels.length);
  for(let y=0;y<height;y++)for(let x=0;x<width;x++)out[x*height+(height-1-y)]=pixels[y*width+x];
  return out;
 }
 /** A printed box, dot or dash before a line is not part of its words. A full line of a paragraph goes on in the next one. */
 function whole(lines){
  const all=lines.map(line=>({...line,text:line.text.replace(/^\s*(?:(?:[-\u2013\u2014*\u2022\u00b7\u25aa\u25e6\u25cb\u25cf\u25a1\u2610\u2611\u2713\u2714]|\[[ xX]?\])\s+)+/,'').replace(/\s+/g,' ').trim(),marked:/^\s*([^\p{L}\p{N}\s"'(\u201c]|\d+[.)])\s/u.test(line.text)})).filter(line=>line.text);
  const left=Math.min(...all.map(line=>line.left)),right=Math.max(...all.map(line=>line.right));
  return all.map(({marked,...line},i)=>{
   const next=all[i+1],height=line.bottom-line.top,more=next&&(next.bottom-next.top)/height;
   return {...line,goesOn:!!next&&!next.marked&&line.text.length>24&&!line.text.endsWith(':')&&line.right>left+.82*(right-left)&&next.top-line.bottom<.9*height&&next.top>line.top&&more>.7&&more<1.4};
  });
 }
 /** The lines from top to bottom, and how often the picture has to be turned to the right before they stand upright. */
 function read(pixels,width,height){
  // The engine also finds lines that run up or down. Their words are right, but the photo is then shown on its side.
  const lies=({lines})=>lines.filter(line=>line.text.length>3&&line.bottom-line.top>line.right-line.left).length*2>lines.length;
  const worth=found=>found.sure*Math.min(found.letters,40)*(lies(found)?.5:1);
  pixels=even(pixels,width,height);let best={...look(pixels,width,height),turns:0};
  // A page that lies on its side or upside down gives letters, but hardly any words.
  for(let turns=1,now=pixels,w=width,h=height;turns<4&&(best.sure<SURE||!best.lines.length||lies(best));turns++){
   now=turned(now,w,h);[w,h]=[h,w];const next={...look(now,w,h),turns};
   if(worth(next)>1.15*worth(best))best=next;
  }
  return {lines:whole(best.lines),turns:best.turns};
 }
 scope.MemosReader={start,read,whole};
 // In the web app this file is a worker of its own, so the page stays quick while it reads.
 if(typeof importScripts==='function'){
  importScripts('engine.js');
  const load=async name=>{const answer=await fetch(name);if(!answer.ok)throw Error(name+' is missing');return answer.arrayBuffer();};
  // Before a photo arrives, the engine loses every way to reach the network or what this browser keeps.
  const alone=()=>{for(const name of ['fetch','XMLHttpRequest','WebSocket','WebSocketStream','WebTransport','EventSource','BroadcastChannel','Worker','SharedWorker','importScripts','indexedDB','caches'])for(let at=scope;at;at=Object.getPrototypeOf(at))if(Object.prototype.hasOwnProperty.call(at,name))delete at[name];};
  let ready;
  scope.onmessage=async({data:{pixels,width,height}})=>{
   try{
    ready=ready||Promise.all([load('engine.wasm'),load('eng.traineddata')]).then(([engine,words])=>start({engine,words}));
    await ready;alone();scope.postMessage(read(pixels,width,height));
   }catch(error){ready=undefined;scope.postMessage({failed:String(error&&error.message||error)});}
  };
 }
})(self);
