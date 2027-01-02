export const colors = ['neutral','iris','moss','sand','sky','rose','peach','teal','lilac','slate'] as const;
export type KnownColor = typeof colors[number];
// A newer app can have colors that this one does not know. The memo keeps its color, and this app shows it plain.
export type Color = KnownColor | (string&{});
export const isColor = (value:unknown):value is Color => typeof value==='string'&&/^(?:[a-z][a-z0-9-]{0,19}|#[0-9a-f]{6})$/.test(value);
export const shownColor = (color:Color):KnownColor => (colors as readonly string[]).includes(color)?color as KnownColor:'neutral';
export type Status = 'active' | 'archived' | 'trashed';
export type Item = {id:string; text:string; done:boolean};
export type Memo = {id:string; title:string; body:string; labels:string[]; items:Item[]; color:Color; pinned:boolean; status:Status; revision:number; updatedAt:string};
export type Draft = Pick<Memo,'title'|'body'|'labels'|'items'|'color'>;
export const blank = ():Draft => ({title:'',body:'',labels:[],items:[],color:'neutral'});
export function isMemoId(value:unknown):value is string {
 return typeof value==='string'&&/^[A-Za-z0-9][A-Za-z0-9-]{0,79}$/.test(value);
}
export function isUTCTimestamp(value:unknown):value is string {
 if(typeof value!=='string'||!/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d{1,3})?Z$/.test(value))return false;
 const date=new Date(value);
 return Number.isFinite(date.getTime())&&date.toISOString().slice(0,19)===value.slice(0,19);
}
// Valid UTC timestamps have up to three fractional digits; compare at millisecond precision.
export function compareUTC(a:string,b:string):number {
 if(a.length===b.length)return a<b?-1:a>b?1:0;
 const key=(value:string)=>value.length===20?value.slice(0,-1)+'.000Z':value.slice(0,19)+'.'+value.slice(20,-1).padEnd(3,'0')+'Z';
 const left=key(a),right=key(b);return left<right?-1:left>right?1:0;
}
export function validate(draft:Draft):Draft {
 if (typeof draft.title !== 'string' || typeof draft.body !== 'string' || draft.title.length>240 || draft.body.length>100000) throw Error('Memo text exceeds limits');
 if (!isColor(draft.color) || !Array.isArray(draft.labels) || draft.labels.length>32 || draft.labels.some(x=>typeof x!=='string'||x.length>80)) throw Error('Invalid labels or color');
 if (!Array.isArray(draft.items) || draft.items.length>300 || draft.items.some(x=>!x||typeof x.id!=='string'||!x.id||x.id.length>80||typeof x.text!=='string'||x.text.length>1000||typeof x.done!=='boolean') || new Set(draft.items.map(x=>x.id)).size!==draft.items.length) throw Error('Invalid checklist');
 if (!draft.title.trim()&&!draft.body.trim()&&!draft.items.some(x=>x.text.trim())) throw Error('Enter a title, note or checklist');
 return {title:draft.title.trim(),body:draft.body,labels:[...new Set(draft.labels.map(x=>x.trim()).filter(Boolean))],items:draft.items.map(x=>({...x})),color:draft.color};
}
export function create(draft:Draft,id:string,now:string):Memo { if(!isMemoId(id)) throw Error('Invalid memo ID'); if(!isUTCTimestamp(now)) throw Error('Invalid memo timestamp'); return {...validate(draft),id,pinned:false,status:'active',revision:1,updatedAt:now}; }
export function revise(current:Memo,expected:number,patch:Partial<Draft>&Partial<Pick<Memo,'pinned'|'status'>>,now:string):Memo {
 if(current.revision!==expected) throw Error('Memo changed elsewhere; reopen it before saving');
 if(!Number.isSafeInteger(expected)||expected<1||expected>=Number.MAX_SAFE_INTEGER) throw Error('Invalid or exhausted revision');
 if(!isMemoId(current.id)||!isUTCTimestamp(now))throw Error('Invalid memo identity or timestamp');
 const next={...current,...patch}; if(!['active','archived','trashed'].includes(next.status)||typeof next.pinned!=='boolean') throw Error('Invalid memo state');
 const saved=validate(next);
 // Ticking, pinning, coloring, labeling and filing arrange a memo. Only a change to its
 // words gives it a new date, so a memo never jumps to the top of the board for being ticked.
 const rewritten=saved.title!==current.title||saved.body!==current.body||saved.items.length!==current.items.length||saved.items.some((item,i)=>item.id!==current.items[i].id||item.text!==current.items[i].text);
 return {...saved,id:current.id,pinned:next.status==='active'&&next.pinned,status:next.status,revision:expected+1,updatedAt:rewritten?now:current.updatedAt};
}
// The order of the board: pinned first, then the newest.
export function compareMemos(a:Memo,b:Memo):number{return Number(b.pinned)-Number(a.pinned)||compareUTC(b.updatedAt,a.updatedAt)||(a.id<b.id?-1:a.id>b.id?1:0);}
// Lists that are known to be in this order do not have to be checked or sorted again.
const inOrder=new WeakSet<readonly Memo[]>();
export function markSorted(memos:Memo[]):Memo[]{inOrder.add(memos);return memos;}
export const isSorted=(memos:readonly Memo[])=>inOrder.has(memos);
// A memo is never changed in place, so its text can be prepared once for every search.
const prepared=new WeakMap<Memo,string>();
export function searchText(memo:Memo):string{
 let text=prepared.get(memo);
 if(text===undefined)prepared.set(memo,text=[memo.title,memo.body,...memo.labels,...memo.items.map(item=>item.text)].join(' ').replace(/\[\[memo:[^\]\s]*\]\]/g,' ').toLocaleLowerCase());
 return text;
}
export function visible(memos:readonly Memo[],query:string,status:Status,label=''):Memo[] {
 const q=query.trim().toLocaleLowerCase(),found=memos.filter(m=>m.status===status&&(!label||m.labels.includes(label))&&(!q||searchText(m).includes(q)));
 if(inOrder.has(memos))return markSorted(found);
 for(let i=1;i<found.length;i++)if(compareMemos(found[i-1],found[i])>0)return markSorted(found.sort(compareMemos));
 return markSorted(found);
}
export function exportJSON(memos:Memo[]):string {return JSON.stringify({format:'goreecloud-memos-local',version:1,memos},null,2);}
