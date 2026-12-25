// Which browser the tests run in: MEMOS_BROWSER is chrome, firefox or webkit. WebKit is the engine of Safari.
import {createRequire} from 'node:module';

const playwright=createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE??'playwright-core');
export const name=process.env.MEMOS_BROWSER??'chrome';
if(!['chrome','firefox','webkit'].includes(name))throw Error('MEMOS_BROWSER must be chrome, firefox or webkit');
export const isChrome=name==='chrome',isWebKit=name==='webkit';
// Safari ignores one setting for Android keyboards and says so. Nothing else is let through.
export const isHarmless=text=>isWebKit&&text==='Viewport argument key "interactive-widget" not recognized and ignored.';
export const launch=()=>{
 const executablePath=process.env.MEMOS_BROWSER_PATH??(isChrome?process.env.CHROME_PATH:undefined);
 if(!isChrome)return playwright[name].launch({executablePath});
 return playwright.chromium.launch(executablePath?{executablePath}:{channel:'chrome'});
};
// Firefox can act as a small touch screen, but not as a phone.
export const contextOptions=options=>{const {isMobile,...rest}=options;return name==='firefox'||isMobile===undefined?rest:options;};
