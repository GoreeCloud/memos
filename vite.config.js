import {execFileSync} from 'node:child_process';
import {readFileSync} from 'node:fs';
import {defineConfig} from 'vite';
import {writeServiceWorker} from './scripts/offline.js';

const {version}=JSON.parse(readFileSync(new URL('./package.json',import.meta.url),'utf8'));
const git=(...args)=>{try{return execFileSync('git',args,{encoding:'utf8',stdio:['ignore','pipe','ignore']}).trim();}catch{return '';}};
const build={version,revision:git('rev-parse','--short=12','HEAD')||'unknown',date:git('log','-1','--format=%cs')};

// The built page may load only its own files and may not open any connection, so memo
// text has no way out of the browser. The development server needs a socket, so it is exempt.
const policy="default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data: blob:; font-src 'self'; manifest-src 'self'; worker-src 'self'; connect-src 'none'; form-action 'none'; base-uri 'none'";
const lockdown={name:'memos-content-policy',apply:'build',transformIndexHtml:()=>[{tag:'meta',attrs:{'http-equiv':'Content-Security-Policy',content:policy},injectTo:'head-prepend'}]};

let folder;
const offline={name:'memos-offline-copy',apply:'build',enforce:'post',configResolved:config=>{folder=config.build.outDir;},closeBundle:()=>{const {version,files}=writeServiceWorker(folder);console.log(`offline copy ${version}: ${files.length} files`);}};

export default defineConfig({base:'./',define:{__MEMOS_BUILD__:JSON.stringify(build)},plugins:[lockdown,offline]});
