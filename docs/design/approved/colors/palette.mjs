// One chosen color becomes four shades: paper and label, in light and dark. Words stay readable on all of them.
export const list=[['Red','#E66B73'],['Coral','#ED907C'],['Orange','#E7A04E'],['Amber','#E6BD52'],['Yellow','#E4D967'],['Lime','#B6CE68'],['Green','#76BD88'],['Emerald','#4AB49A'],['Teal','#55B9B9'],['Cyan','#6AC8E0'],['Sky','#83B9EB'],['Blue','#7294E0'],['Indigo','#9390DC'],['Purple','#B38BDC'],['Lavender','#C5AFE5'],['Pink','#E39BC1'],['Rose','#D980A2'],['Sand','#C7AD88'],['Slate','#91A1B5'],['Gray','#A4A4AA']];
const lin=c=>c<=.04045?c/12.92:((c+.055)/1.055)**2.4,gam=c=>c<=.0031308?c*12.92:1.055*c**(1/2.4)-.055;
const rgb=h=>[1,3,5].map(i=>parseInt(h.slice(i,i+2),16)/255);
export function toLch(h){const [r,g,b]=rgb(h).map(lin),l=Math.cbrt(.4122214708*r+.5363325363*g+.0514459929*b),m=Math.cbrt(.2119034982*r+.6806995451*g+.1073969566*b),s=Math.cbrt(.0883024619*r+.2817188376*g+.6299787005*b);
 const L=.2104542553*l+.793617785*m-.0040720468*s,a=1.9779984951*l-2.428592205*m+.4505937099*s,B=.0259040371*l+.7827717662*m-.808675766*s;return [L,Math.hypot(a,B),Math.atan2(B,a)];}
function raw(L,C,h){const a=C*Math.cos(h),b=C*Math.sin(h),l=(L+.3963377774*a+.2158037573*b)**3,m=(L-.1055613458*a-.0638541728*b)**3,s=(L-.0894841775*a-1.291485548*b)**3;
 return [4.0767416621*l-3.3077115913*m+.2309699292*s,-1.2684380046*l+2.6097574011*m-.3413193965*s,-.0041960863*l-.7034186147*m+1.707614701*s];}
export function hex(L,C,h){let v;for(;;C-=.002){v=raw(L,Math.max(C,0),h);if(C<=0||v.every(x=>x>=-.0005&&x<=1.0005))break;}return '#'+v.map(x=>Math.round(255*gam(Math.min(1,Math.max(0,x)))).toString(16).padStart(2,'0')).join('');}
const lum=h=>{const [r,g,b]=rgb(h).map(lin);return .2126*r+.7152*g+.0722*b;};
export const contrast=(a,b)=>{const [x,y]=[lum(a),lum(b)].sort((p,q)=>p-q);return (y+.05)/(x+.05);};
const inks={light:['#23200f','#5d5847','#7d5700'],dark:['#f5f2e8','#c1bba8','#ffcf4d']};
export function shades(source){
 const [L,C,h]=toLch(source),deg=h*180/Math.PI,warm=h-.17*Math.max(0,1-Math.abs(deg-104)/30),lift=(L-.74)*.22,make=(l,c,words,step,h=toLch(source)[2])=>{for(let i=0;i<60;i++,l+=step){const out=hex(l,c,h);if(words.every(w=>contrast(w,out)>=4.5))return out;}throw Error(source);};
 return {paper:make(Math.min(.95,.912+lift),Math.min(Math.max(C*.5,Math.min(C,.024)),.066),inks.light,.004),label:make(.82+lift,Math.min(C*.95,.125),[inks.light[0]],.004),
  paperDark:make(.345+lift*.6,Math.min(C*.62,.072),inks.dark,-.004,warm),labelDark:make(.5+lift*.5,Math.min(C*1.05,.125),[inks.dark[0]],-.004,warm)};
}
