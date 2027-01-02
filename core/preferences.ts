import {tipIds,type TipId} from './guide.ts';
import {isColor,type Color} from './model.ts';
export const themes=['system','light','dark'] as const;
export const tileSizes=['compact','comfortable','wide'] as const;
export const previews=['short','medium','full'] as const;
export type Preferences={theme:typeof themes[number];tileSize:typeof tileSizes[number];preview:typeof previews[number];tickedLast:boolean;welcomed:boolean;setupStep:number;tipsOff:boolean;tipsDone:TipId[];tipsAgain:boolean;recentColors:Color[]};
export const defaults:Preferences={theme:'system',tileSize:'comfortable',preview:'medium',tickedLast:true,welcomed:false,setupStep:0,tipsOff:false,tipsDone:[],tipsAgain:false,recentColors:[]};
export const minimumTile:Record<Preferences['tileSize'],number>={compact:190,comfortable:248,wide:340};
// Phones keep a two-column board unless wide memos were asked for.
export function minimumTileFor(size:Preferences['tileSize'],boardWidth:number):number{
 return boardWidth<560?(size==='wide'?boardWidth:size==='compact'?132:148):minimumTile[size];
}
export const previewLines:Record<Preferences['preview'],number|null>={short:5,medium:12,full:null};

// Unknown or damaged values fall back one by one, so a bad entry never resets the rest.
export function readPreferences(source:string|null):Preferences{
 let raw:Record<string,unknown>={};
 try{const value=JSON.parse(source??'{}');if(value&&typeof value==='object')raw=value;}catch{/* damaged storage uses the defaults */}
 const pick=<T extends string>(options:readonly T[],value:unknown,fallback:T)=>options.includes(value as T)?value as T:fallback;
 return {
  theme:pick(themes,raw.theme,defaults.theme),
  tileSize:pick(tileSizes,raw.tileSize,defaults.tileSize),
  preview:pick(previews,raw.preview,defaults.preview),
  tickedLast:typeof raw.tickedLast==='boolean'?raw.tickedLast:defaults.tickedLast,
  welcomed:raw.welcomed===true,
  setupStep:raw.setupStep===1||raw.setupStep===2?raw.setupStep:0,
  tipsOff:raw.tipsOff===true,tipsAgain:raw.tipsAgain===true,
  tipsDone:Array.isArray(raw.tipsDone)?tipIds.filter(id=>(raw.tipsDone as unknown[]).includes(id)):[],
  recentColors:Array.isArray(raw.recentColors)?[...new Set(raw.recentColors.filter(isColor))].slice(0,8):[],
 };
}
