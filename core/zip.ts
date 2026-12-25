// A small zip writer. Text is stored as it is, so every tool can open the file and nothing
// has to be downloaded for it. Names are UTF-8.
export type ZipFile={name:string;data:Uint8Array;date:Date};
const table=Uint32Array.from({length:256},(_,n)=>{let c=n;for(let k=0;k<8;k++)c=c&1?0xedb88320^c>>>1:c>>>1;return c>>>0;});
export function crc32(data:Uint8Array):number{let c=0xffffffff;for(const byte of data)c=table[(c^byte)&255]^c>>>8;return (c^0xffffffff)>>>0;}
export function zip(files:readonly ZipFile[]):Uint8Array<ArrayBuffer>{
 if(files.length>=0xffff)throw Error('Too many files for one zip');
 const encoder=new TextEncoder(),entries=files.map(file=>({...file,path:encoder.encode(file.name),crc:crc32(file.data)}));
 const size=entries.reduce((sum,entry)=>sum+30+46+2*entry.path.length+entry.data.length,22);
 if(size>=0xffffffff)throw Error('Too much text for one zip');
 const bytes=new Uint8Array(size),view=new DataView(bytes.buffer);let at=0;const starts:number[]=[];
 const head=(offset:number,{date,crc,data,path}:typeof entries[number])=>{
  const year=Math.min(2107,Math.max(1980,date.getFullYear())),early=date.getFullYear()<1980;
  view.setUint16(offset,20,true);view.setUint16(offset+2,0x0800,true);view.setUint16(offset+4,0,true);
  view.setUint16(offset+6,early?0:date.getHours()<<11|date.getMinutes()<<5|date.getSeconds()>>1,true);
  view.setUint16(offset+8,early?1<<5|1:(year-1980)<<9|date.getMonth()+1<<5|date.getDate(),true);
  view.setUint32(offset+10,crc,true);view.setUint32(offset+14,data.length,true);view.setUint32(offset+18,data.length,true);view.setUint16(offset+22,path.length,true);
 };
 for(const entry of entries){starts.push(at);view.setUint32(at,0x04034b50,true);head(at+4,entry);bytes.set(entry.path,at+30);bytes.set(entry.data,at+30+entry.path.length);at+=30+entry.path.length+entry.data.length;}
 const directory=at;
 entries.forEach((entry,i)=>{view.setUint32(at,0x02014b50,true);view.setUint16(at+4,20,true);head(at+6,entry);view.setUint32(at+42,starts[i],true);bytes.set(entry.path,at+46);at+=46+entry.path.length;});
 view.setUint32(at,0x06054b50,true);view.setUint16(at+8,entries.length,true);view.setUint16(at+10,entries.length,true);view.setUint32(at+12,at-directory,true);view.setUint32(at+16,directory,true);
 return bytes;
}
