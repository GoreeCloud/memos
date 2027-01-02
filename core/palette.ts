import {colors,type Color,type KnownColor} from './model.ts';

// The founder's twenty colors. One color becomes four shades: the paper of a memo and a stronger one for
// labels, in light and dark. The lightness gives way until words can be read on it, so any color works.
// The Android app has the same rules in Palette.kt, and shared examples keep both equal.
export type Shades={paper:string;label:string;paperDark:string;labelDark:string};
export const sources:Record<Exclude<KnownColor,'neutral'>,string>={red:'#e66b73',coral:'#ed907c',orange:'#e7a04e',amber:'#e6bd52',yellow:'#e4d967',lime:'#b6ce68',green:'#76bd88',emerald:'#4ab49a',teal:'#55b9b9',cyan:'#6ac8e0',sky:'#83b9eb',blue:'#7294e0',indigo:'#9390dc',purple:'#b38bdc',lavender:'#c5afe5',pink:'#e39bc1',rose:'#d980a2',sand:'#c7ad88',slate:'#91a1b5',gray:'#a4a4aa'};
const plain:Shades={paper:'#ffffff',label:'#dedacb',paperDark:'#22211a',labelDark:'#4a4739'};
const light=['#23200f','#5d5847','#7d5700'],dark=['#f5f2e8','#c1bba8','#ffcf4d'];

const linear=(c:number)=>c<=.04045?c/12.92:((c+.055)/1.055)**2.4,curved=(c:number)=>c<=.0031308?c*12.92:1.055*c**(1/2.4)-.055;
export const channels=(hex:string):[number,number,number]=>[1,3,5].map(at=>parseInt(hex.slice(at,at+2),16)) as [number,number,number];
const hexOf=(values:readonly number[])=>'#'+values.map(value=>Math.round(Math.min(255,Math.max(0,value))).toString(16).padStart(2,'0')).join('');
// OKLab, Björn Ottosson, public domain: equal steps look equal to people.
function toLch(hex:string):[number,number,number]{
 const [r,g,b]=channels(hex).map(c=>linear(c/255)) as [number,number,number];
 const l=Math.cbrt(.4122214708*r+.5363325363*g+.0514459929*b),m=Math.cbrt(.2119034982*r+.6806995451*g+.1073969566*b),s=Math.cbrt(.0883024619*r+.2817188376*g+.6299787005*b);
 const a=1.9779984951*l-2.428592205*m+.4505937099*s,c=.0259040371*l+.7827717662*m-.808675766*s;
 return [.2104542553*l+.793617785*m-.0040720468*s,Math.hypot(a,c),Math.atan2(c,a)];
}
function fromLch(lightness:number,chroma:number,hue:number):string{
 for(let c=chroma;;c-=.002){
  const at=Math.max(c,0),a=at*Math.cos(hue),b=at*Math.sin(hue),l=(lightness+.3963377774*a+.2158037573*b)**3,m=(lightness-.1055613458*a-.0638541728*b)**3,s=(lightness-.0894841775*a-1.291485548*b)**3;
  const rgb=[4.0767416621*l-3.3077115913*m+.2309699292*s,-1.2684380046*l+2.6097574011*m-.3413193965*s,-.0041960863*l-.7034186147*m+1.707614701*s];
  if(c<=0||rgb.every(value=>value>=-.0005&&value<=1.0005))return hexOf(rgb.map(value=>255*curved(Math.min(1,Math.max(0,value)))));
 }
}
const luminance=(hex:string)=>{const [r,g,b]=channels(hex).map(c=>linear(c/255)) as [number,number,number];return .2126*r+.7152*g+.0722*b;};
export function contrast(a:string,b:string):number{const [low,high]=[luminance(a),luminance(b)].sort((x,y)=>x-y) as [number,number];return (high+.05)/(low+.05);}

export function shade(source:string):Shades{
 const [lightness,chroma,hue]=toLch(source),lift=(lightness-.74)*.22;
 // Yellow turns green when it gets dark, so it leans a little towards orange there.
 const warm=hue-.17*Math.max(0,1-Math.abs(hue*180/Math.PI-104)/30);
 const make=(from:number,c:number,words:readonly string[],step:number,angle:number)=>{
  for(let i=0,at=from;i<60;i++,at+=step){const out=fromLch(at,c,angle);if(words.every(word=>contrast(word,out)>=4.5))return out;}
  return step>0?plain.paper:plain.paperDark;
 };
 return {paper:make(Math.min(.95,.912+lift),Math.min(Math.max(chroma*.5,Math.min(chroma,.024)),.066),light,.004,hue),label:make(.82+lift,Math.min(chroma*.95,.125),light.slice(0,1),.004,hue),
  paperDark:make(.345+lift*.6,Math.min(chroma*.62,.072),dark,-.004,warm),labelDark:make(.5+lift*.5,Math.min(chroma*1.05,.125),dark.slice(0,1),-.004,warm)};
}
const made=new Map<string,Shades>();
/** The shades of any color, also of one that somebody made. What this version does not know is plain. */
export function shadesOf(color:Color):Shades{
 const name=shownColor(color);if(name==='neutral')return plain;
 const source=name==='own'?color:sources[name];let found=made.get(source);
 if(!found){if(made.size>500)made.clear();made.set(source,found=shade(source));}
 return found;
}

// The names of the first version live on under the nearest color of the list. The memo itself is not touched.
const older:Record<string,KnownColor>={iris:'lavender',moss:'green'};
export const sameColor=(color:Color):Color=>older[color]??color;
export const shownColor=(color:Color):KnownColor|'own'=>{const now=sameColor(color);return (colors as readonly string[]).includes(now)?now as KnownColor:now.startsWith('#')?'own':'neutral';};
export const colorName=(color:Color):string=>{const name=shownColor(color);return name==='neutral'?'Plain':name==='own'?color.toUpperCase():name[0]!.toUpperCase()+name.slice(1);};

/** The first circles in a menu: the color of the memo, then what was used last. They stay in place while the menu is open. */
export const usual:readonly Color[]=['neutral','coral','sky','lavender','green'];
export function nearby(value:Color|null,recent:readonly Color[],most=5):Color[]{return [...new Set([...(value===null?[]:[sameColor(value)]),...recent.map(sameColor),...usual])].slice(0,most);}
export const remember=(color:Color,recent:readonly Color[]):Color[]=>[...new Set([sameColor(color),...recent.map(sameColor)])].slice(0,8);

// What a person can type or drag.
export type Hsv={h:number;s:number;v:number};
export function toHsv(hex:string):Hsv{
 const [r,g,b]=channels(hex).map(c=>c/255) as [number,number,number],v=Math.max(r,g,b),d=v-Math.min(r,g,b);
 const h=!d?0:v===r?((g-b)/d+6)%6:v===g?(b-r)/d+2:(r-g)/d+4;return {h:h*60,s:v?d/v:0,v};
}
export function fromHsv({h,s,v}:Hsv):string{const f=(n:number)=>{const k=(n+h/60)%6;return 255*(v-v*s*Math.max(0,Math.min(k,4-k,1)));};return hexOf([f(5),f(3),f(1)]);}
export const ways=['HEX','RGB','HSL'] as const;
export type Way=typeof ways[number];
export function written(hex:string,way:Way):string{
 if(way==='HEX')return hex.toUpperCase();if(way==='RGB')return channels(hex).join(', ');
 const {h,s,v}=toHsv(hex),l=v*(1-s/2),t=l===0||l===1?0:(v-l)/Math.min(l,1-l);return `${Math.round(h)%360}, ${Math.round(t*100)}%, ${Math.round(l*100)}%`;
}
/** Null while it is not a color yet. */
export function readColor(text:string,way:Way):string|null{
 if(way==='HEX'){const m=/^\s*#?([0-9a-f]{6}|[0-9a-f]{3})\s*$/i.exec(text);return m?'#'+(m[1]!.length===3?[...m[1]!].map(c=>c+c).join(''):m[1]!).toLowerCase():null;}
 const m=/^\s*(?:rgb|hsl)?\(?\s*(\d{1,3})(?:°|deg)?[\s,]+(\d{1,3})%?[\s,]+(\d{1,3})%?\s*\)?\s*$/i.exec(text);if(!m)return null;
 const [a,b,c]=[m[1],m[2],m[3]].map(Number) as [number,number,number];
 if(way==='RGB')return Math.max(a,b,c)>255?null:hexOf([a,b,c]);
 if(a>360||b>100||c>100)return null;const l=c/100,v=l+b/100*Math.min(l,1-l);return fromHsv({h:a%360,s:v?2*(1-l/v):0,v});
}
