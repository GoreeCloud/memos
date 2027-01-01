import {defineConfig} from 'vite';
import {fileURLToPath} from 'node:url';
import {cpSync,readFileSync,writeFileSync} from 'node:fs';
import {writeServiceWorker} from '../scripts/offline.js';
const root=fileURLToPath(new URL('./',import.meta.url));
const out=fileURLToPath(new URL('../dist-demo/',import.meta.url));
const assets=new URL('../public/',import.meta.url);
const policy="default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; manifest-src 'self'; worker-src 'self'; connect-src 'none'; form-action 'none'; base-uri 'none'; object-src 'none'";
export default defineConfig({root,base:'./',publicDir:false,build:{outDir:out,emptyOutDir:true},plugins:[
 {name:'demo-boundary',apply:'build',transformIndexHtml:()=>[{tag:'meta',attrs:{'http-equiv':'Content-Security-Policy',content:policy},injectTo:'head-prepend'}],closeBundle(){
  const manifest=JSON.parse(readFileSync(new URL('manifest.webmanifest',assets),'utf8'));
  manifest.id='./memos-demo';manifest.name='Memos Demo';manifest.short_name='Memos Demo';manifest.description='Fictional demonstration workspace';
  for(const name of [...manifest.icons.map(icon=>icon.src),'apple-touch-icon.png'])cpSync(new URL(name,assets),out+name);
  writeFileSync(out+'manifest.webmanifest',JSON.stringify(manifest,null,2)+'\n');
  writeServiceWorker(out,{profile:'demo'});
 }}
]});
