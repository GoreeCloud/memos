// Which browser the tests run in: MEMOS_BROWSER is chrome, firefox or webkit. WebKit is the engine of Safari.
import {createRequire} from 'node:module';

const playwright=createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE??'playwright-core');
export const name=process.env.MEMOS_BROWSER??'chrome';
if(!['chrome','firefox','webkit'].includes(name))throw Error('MEMOS_BROWSER must be chrome, firefox or webkit');
export const isChrome=name==='chrome';
export const launch=()=>{
 if(!isChrome)return playwright[name].launch();
 return playwright.chromium.launch(process.env.CHROME_PATH?{executablePath:process.env.CHROME_PATH}:{channel:'chrome'});
};
// Firefox can act as a small touch screen, but not as a phone.
export const contextOptions=options=>{const {isMobile,...rest}=options;return name==='firefox'||isMobile===undefined?rest:options;};
