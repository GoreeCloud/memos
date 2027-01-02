import type {Found} from '../../core/photo-text.ts';

/** A photo that was read: the picture as it was read, its size, and how often it has to be turned to the right. */
export type Read={picture:string;width:number;height:number;turns:number;lines:Found[]};
// Letters are read best when a page is about this large. A small picture is made larger, up to twice.
const LARGE=2200,LONGEST_WAIT=90_000;

/** Draws the photo upright and in a size that reads well. Nothing else of the file, such as the place it was taken, goes on. */
async function draw(photo:Blob){
 const image=await createImageBitmap(photo).catch(()=>{throw Error('This file cannot be opened as a picture.');});
 const scale=Math.min(2,LARGE/Math.max(image.width,image.height)),canvas=document.createElement('canvas');
 canvas.width=Math.max(1,Math.round(image.width*scale));canvas.height=Math.max(1,Math.round(image.height*scale));
 const context=canvas.getContext('2d',{willReadFrequently:true})!;context.fillStyle='#fff';context.fillRect(0,0,canvas.width,canvas.height);
 context.imageSmoothingQuality='high';context.drawImage(image,0,0,canvas.width,canvas.height);image.close();
 return {canvas,context};
}

/** Reads photos in a worker, so the page stays quick. The worker gets gray dots and nothing else. */
export class PhotoReader{
 private worker?:Worker;private stop?:(problem:Error)=>void;
 async read(photo:Blob):Promise<Read>{
  this.close();let stopped:Error|undefined;this.stop=problem=>{stopped=problem;};
  const {canvas,context}=await draw(photo),{width,height}=canvas,{data}=context.getImageData(0,0,width,height),pixels=new Uint8Array(width*height);
  for(let i=0,at=0;i<pixels.length;i++,at+=4)pixels[i]=(data[at]!*77+data[at+1]!*150+data[at+2]!*29)>>8;
  const file=await new Promise<Blob|null>(done=>canvas.toBlob(done,'image/jpeg',.85));canvas.width=canvas.height=0;
  if(stopped)throw stopped;if(!file)throw Error('This picture could not be drawn.');
  const {lines,turns}=await this.ask(pixels,width,height);
  return {picture:URL.createObjectURL(file),width,height,turns,lines};
 }
 private ask(pixels:Uint8Array<ArrayBuffer>,width:number,height:number){
  return new Promise<{lines:Found[];turns:number}>((done,fail)=>{
   const worker=this.worker=new Worker(new URL('reader/reader.js',document.baseURI)),timer=setTimeout(()=>this.stop?.(Error('Reading took too long. Try a photo with less on it.')),LONGEST_WAIT);
   const end=()=>{clearTimeout(timer);worker.terminate();if(this.worker===worker)this.worker=undefined;};
   this.stop=problem=>{end();fail(problem);};
   const missing=()=>this.stop?.(Error(navigator.onLine?'This browser could not start the reader. A newer version of it may help.':'The reader is not on this device yet. Connect once and try again. After that it works without a connection.'));
   worker.onerror=event=>{event.preventDefault();missing();};
   worker.onmessage=({data})=>{if(data.failed)missing();else{end();done(data);}};
   worker.postMessage({pixels,width,height},[pixels.buffer]);
  });
 }
 /** Stops a photo that is still being read. */
 close(){this.stop?.(new Error('stopped'));this.stop=undefined;}
}
