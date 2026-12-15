import {create,revise,type Draft,type Memo} from '../../core/model.ts';
let opened:Promise<IDBDatabase>|undefined;
function database():Promise<IDBDatabase>{
 if(!opened) opened=new Promise((resolve,reject)=>{
 const request=indexedDB.open('goreecloud-memos-development',1);
 request.onupgradeneeded=()=>{request.result.createObjectStore('memos',{keyPath:'id'});};
 request.onsuccess=()=>{request.result.onversionchange=()=>{request.result.close();opened=undefined;};resolve(request.result);};
 request.onerror=()=>{opened=undefined;reject(request.error);};
 request.onblocked=()=>{opened=undefined;reject(Error('Storage upgrade blocked by another tab'));};
 });
 return opened;
}
export async function all():Promise<Memo[]>{
 const db=await database();return new Promise((resolve,reject)=>{const tx=db.transaction('memos','readonly');const req=tx.objectStore('memos').getAll();tx.oncomplete=()=>resolve(req.result as Memo[]);tx.onabort=()=>reject(tx.error||Error('Read aborted'));});
}
export async function add(draft:Draft):Promise<void>{
 const m=create(draft,crypto.randomUUID(),new Date().toISOString());const db=await database();
 return new Promise((resolve,reject)=>{const tx=db.transaction('memos','readwrite',{durability:'strict'});tx.objectStore('memos').add(m);tx.oncomplete=()=>resolve();tx.onabort=()=>reject(tx.error||Error('Save aborted'));});
}
export async function update(memo:Memo,patch:Parameters<typeof revise>[2]):Promise<void>{
 const db=await database();return new Promise((resolve,reject)=>{
 const tx=db.transaction('memos','readwrite',{durability:'strict'});const store=tx.objectStore('memos');let failure:unknown;
 const req=store.get(memo.id);req.onsuccess=()=>{try{if(!req.result)throw Error('Memo no longer exists');store.put(revise(req.result,memo.revision,patch,new Date().toISOString()));}catch(e){failure=e;tx.abort();}};
 tx.oncomplete=()=>resolve();tx.onabort=()=>reject(failure||tx.error||Error('Save aborted'));
 });
}
