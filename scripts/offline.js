import {createHash} from 'node:crypto';
import {readdirSync,readFileSync,writeFileSync} from 'node:fs';
import {join,relative,sep} from 'node:path';

const source=new URL('../apps/web/service-worker.js',import.meta.url);

// Lists every file of a finished build with its hash and writes the service worker for it.
// The version covers the files and the worker itself, so any change makes a new one.
export function writeServiceWorker(folder){
 const files=readdirSync(folder,{recursive:true,withFileTypes:true}).filter(entry=>entry.isFile())
  .map(entry=>relative(folder,join(entry.parentPath,entry.name)).split(sep).join('/')).filter(path=>path!=='sw.js').sort()
  .map(path=>[path==='index.html'?'./':path,'sha256-'+createHash('sha256').update(readFileSync(join(folder,path))).digest('base64')]);
 if(!files.some(([path])=>path==='./'))throw Error('The build has no index.html');
 const worker=readFileSync(source,'utf8'),version=createHash('sha256').update(JSON.stringify(files)).update(worker).digest('hex').slice(0,16);
 writeFileSync(join(folder,'sw.js'),`const VERSION=${JSON.stringify(version)};\nconst FILES=${JSON.stringify(files)};\n${worker}`);
 return {version,files};
}
