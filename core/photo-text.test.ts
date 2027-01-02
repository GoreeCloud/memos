import {createHash} from 'node:crypto';
import {readFileSync} from 'node:fs';
import {createRequire} from 'node:module';
import {before,test} from 'node:test';
import assert from 'node:assert/strict';
import {blank} from './model.ts';
import {addItems,addText,asLines,asText,offered,type Found} from './photo-text.ts';

type Box=Omit<Found,'goesOn'>;
type Reader={start(files:{engine:Uint8Array;words:Uint8Array}):Promise<void>;read(pixels:Uint8Array,width:number,height:number):{lines:Found[];turns:number};whole(lines:Box[]):Found[]};
const folder=new URL('../public/reader/',import.meta.url),file=(name:string)=>readFileSync(new URL(name,folder));
const at=(row:number,text:string,right=text.length*10):Box=>({text,left:0,top:row*30,right,bottom:row*30+20});
let reader:Reader;
before(async()=>{
 const scope=globalThis as unknown as {self:unknown;TesseractCore:unknown;MemosReader:Reader},box={exports:{}};scope.self=globalThis;
 new Function('module','exports','require','__filename','__dirname',file('engine.js').toString())(box,box.exports,createRequire(import.meta.url),'engine.js','.');scope.TesseractCore=box.exports;
 new Function(file('reader.js').toString())();reader=scope.MemosReader;await reader.start({engine:file('engine.wasm'),words:file('eng.traineddata')});
});

test('the engine and its words are exactly the files that were checked',()=>{
 // Where they come from is in IMPORTS.md. A new version needs a new check there and here.
 for(const [name,hash] of [['engine.js','be3504705d7111d1d1f3f7f9dff326c26d334031ede36e31c4d3cf883027e982'],['engine.wasm','187d76742dfc0d8929f0b49a619f145bb6370730776c7bd0d3e20c6b2098808d'],['eng.traineddata','7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2']] as const)
  assert.equal(createHash('sha256').update(file(name)).digest('hex'),hash,name);
});

// A page drawn here letter by letter, with soft edges like in a photo.
const font:Record<string,string>={E:'1f10101e10101f',S:'0f10100e01011e',M:'111b1515111111',I:'0e04040404040e',L:'1010101010101f',R:'1e11111e141211',C:'0e11101010110e',T:'1f040404040404',A:'0e11111f111111',O:'0e11111111110e',N:'11191513111111',H:'1111111f111111'};
const words=['THREE LEMONS','RICE','ONE CARROT'];
function page({turn=0,shadow=false}={}){
 const dot=5;let w=900,h=450,out=new Uint8Array(w*h).fill(240);
 words.forEach((text,row)=>[...text].forEach((letter,n)=>{const rows=font[letter];if(rows)for(let y=0;y<7*dot;y++)for(let x=0;x<5*dot;x++)if(parseInt(rows.substr((y/dot|0)*2,2),16)>>(4-(x/dot|0))&1)out[(70+row*110+y)*w+70+n*dot*6+x]=30;}));
 for(let k=0;k<2;k++){const soft=out.slice();for(let y=1;y<h-1;y++)for(let x=1;x<w-1;x++){let sum=0;for(let v=-1;v<2;v++)for(let u=-1;u<2;u++)sum+=out[(y+v)*w+x+u]!;soft[y*w+x]=sum/9;}out=soft;}
 if(shadow)for(let y=0;y<h;y++)for(let x=0;x<w;x++)out[y*w+x]=out[y*w+x]!*(1-.7*Math.min(1,Math.max(0,(x+y/2-200)/40)));
 for(let i=0;i<turn;i++){const next=new Uint8Array(out.length);for(let y=0;y<h;y++)for(let x=0;x<w;x++)next[x*h+h-1-y]=out[y*w+x]!;out=next;[w,h]=[h,w];}
 return [out,w,h] as const;
}
test('a page is read, also half in a shadow, on its side and upside down',()=>{
 for(const options of [{},{shadow:true},{turn:1},{turn:2},{turn:3}])assert.deepEqual(reader.read(...page(options)).lines.map(line=>line.text),words,JSON.stringify(options));
 for(const turn of [0,1,2,3])assert.equal(reader.read(...page({turn})).turns,(4-turn)%4,'turned '+turn);
});
test('an empty picture gives nothing',()=>{for(const [w,h] of [[400,300],[3,3],[1,900]] as const)assert.deepEqual(reader.read(new Uint8Array(w*h).fill(200),w,h),{lines:[],turns:0});});
test('dots, dashes and boxes before a line are left out',()=>{
 for(const [from,to] of [['• Eggs','Eggs'],['- [ ] Milk','Milk'],['□  Two  lemons','Two lemons'],['-5 degrees','-5 degrees'],['200 g flour','200 g flour'],['[x] Rice','Rice'],['1. Mix','1. Mix']])assert.equal(reader.whole([at(0,from!)])[0]!.text,to);
 assert.deepEqual(reader.whole([at(0,' - '),at(1,'a')]).map(line=>line.text),['a']);assert.deepEqual(reader.whole([]),[]);
});
test('a paragraph becomes one again and a list stays a list',()=>{
 const text=['Dear Ana, we will come on','Friday with the early ex-','press train and stay until','Sunday.','Bring these things along:','- a warm coat'],lines=reader.whole(text.map((line,row)=>at(row,line,row===3?70:260)));
 assert.equal(asText(lines),'Dear Ana, we will come on Friday with the early express train and stay until Sunday.\nBring these things along:\na warm coat');
 assert.equal(asText(reader.whole(['200 g flour','35 minutes at 180 °C','3 eggs'].map((line,row)=>at(row,line)))),'200 g flour\n35 minutes at 180 °C\n3 eggs');
 assert.equal(asText(reader.whole([at(0,'A full line with a gap after it'),at(3,'and something else')])),'A full line with a gap after it\nand something else');
 assert.deepEqual(asLines('a\n\n b \n'),[{text:'a',goesOn:false},{text:'b',goesOn:false}]);assert.equal(asText([]),'');
});
test('the name of the memo is not offered a second time',()=>{
 const found=reader.whole(['LEMON CAKE','200 g flour','Lemon cake'].map((line,row)=>at(row,line)));
 assert.deepEqual(offered(found,'Lemon cake ').map(line=>line.text),['200 g flour','Lemon cake']);assert.equal(offered(found,'').length,3);
});
test('found lines go behind what is there and never beyond what a memo can hold',()=>{
 let n=0;const id=()=>'n'+n++,lines=asLines('3 eggs\n2 lemons'),draft={...blank(),title:'Cake',body:'For Sunday.\n\n',items:[{id:'a',text:'Call Ana',done:true},{id:'b',text:' ',done:false}]};
 assert.deepEqual(addItems(draft,lines,id),{...draft,items:[draft.items[0],{id:'n0',text:'3 eggs',done:false},{id:'n1',text:'2 lemons',done:false}]});
 assert.equal(addText(draft,' 3 eggs\n2 lemons ')!.body,'For Sunday.\n\n3 eggs\n2 lemons');assert.equal(addText(blank(),'3 eggs')!.body,'3 eggs');
 assert.equal(addItems(draft,Array(300).fill(lines[0]),id),null);assert.equal(addText({...draft,body:'x'.repeat(99_999)},'yy'),null);
});
