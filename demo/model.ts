import {blank,create,revise,type Draft,type Memo} from '../core/model.ts';
export const LIMIT=24;
const date='2026-12-01T12:00:00Z';
export function sampleMemos():Memo[]{
 return [
  create({...blank(),title:'Weekend garden',body:'Plan a small herb garden for the fictional Maple household.',color:'moss',labels:['Hobbies']},'sample-garden',date),
  create({...blank(),title:'Picnic checklist',color:'sand',labels:['Plans'],items:[{id:'1',text:'Pack a blanket',done:false},{id:'2',text:'Bring apples',done:true},{id:'3',text:'Fill water bottles',done:false}]},'sample-picnic',date),
  create({...blank(),title:'Reading list',body:'The imaginary Atlas of Clouds\nA fictional guide to stargazing',color:'sky',labels:['Ideas']},'sample-reading',date),
  create({...blank(),title:'A small reminder',body:'Make time for curiosity.',color:'iris'},'sample-reminder',date),
 ];
}
export function addSample(rows:readonly Memo[],title:string,body:string,id:string,now:string):Memo[]{
 if(rows.length>=LIMIT)throw Error('The demo holds up to 24 memos. Reset to start again.');
 if(rows.some(m=>m.id===id))throw Error('Duplicate demo memo');
 return [...rows,create({...blank(),title,body},id,now)];
}
export function changeSample(rows:readonly Memo[],id:string,expected:number,patch:Partial<Draft>&Partial<Pick<Memo,'pinned'|'status'>>,now:string):Memo[]{
 if(!rows.some(m=>m.id===id))throw Error('Demo memo no longer exists');
 return rows.map(m=>m.id===id?revise(m,expected,patch,now):m);
}
