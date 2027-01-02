import {create,type Color,type Draft,type Memo} from './model.ts';

// Reads the JSON files that Google Takeout writes for Google Keep. Nothing is guessed:
// a note that cannot be kept whole is skipped and named in the report.
export type KeepFile={name:string;source:string};
export type KeepReport={
 memos:Memo[];
 skipped:{name:string;reason:string}[];
 // Notes that were imported without their pictures, drawings or recordings.
 withoutAttachments:number;
 alreadyHere:number;
};
export const MAX_KEEP_FILES=20_000;
export const MAX_KEEP_FILE_BYTES=2*1024*1024;

const palette:Record<string,Color>={
 RED:'red',PINK:'pink',ORANGE:'orange',YELLOW:'yellow',BROWN:'sand',GREEN:'green',TEAL:'teal',
 BLUE:'blue',CERULEAN:'sky',PURPLE:'purple',GRAY:'gray',DEFAULT:'neutral',
};

export function readKeepFiles(files:readonly KeepFile[],existing:ReadonlySet<string>=new Set()):KeepReport{
 if(files.length>MAX_KEEP_FILES)throw Error('Choose at most '+MAX_KEEP_FILES+' files at a time');
 const report:KeepReport={memos:[],skipped:[],withoutAttachments:0,alreadyHere:0},seen=new Set<string>();
 for(const file of files){
  try{
   const {memo,attachments}=readNote(file);
   if(existing.has(memo.id)||seen.has(memo.id)){report.alreadyHere++;continue;}
   seen.add(memo.id);report.memos.push(memo);
   if(attachments)report.withoutAttachments++;
  }catch(error){report.skipped.push({name:file.name,reason:error instanceof Error?error.message:String(error)});}
 }
 return report;
}

function readNote(file:KeepFile):{memo:Memo;attachments:boolean}{
 let raw:Record<string,unknown>;
 try{raw=JSON.parse(file.source);}catch{throw Error('Not a readable JSON file');}
 if(!raw||typeof raw!=='object'||Array.isArray(raw)||!('userEditedTimestampUsec' in raw))throw Error('Not a Google Keep note');
 const edited=timestamp(raw.userEditedTimestampUsec),created=timestamp(raw.createdTimestampUsec??raw.userEditedTimestampUsec);
 let title=string(raw.title),body=string(raw.textContent);
 if(title.length>240){body=title+(body?'\n\n'+body:'');title='';}
 for(const link of list(raw.annotations)){
  const url=string(link.url);
  if(url&&!body.includes(url))body+=(body?'\n':'')+url;
 }
 const attachments=list(raw.attachments).length>0;
 const items=list(raw.listContent).map((item,index)=>({id:'i'+(index+1),text:string(item.text),done:item.isChecked===true}));
 if(!title.trim()&&!body.trim()&&!items.some(item=>item.text.trim()))throw Error(attachments?'Only pictures or recordings, which Memos cannot store yet':'Empty note');
 if(body.length>100_000||items.length>300||items.some(item=>item.text.length>1000))throw Error('Longer than one memo can hold');
 const labels=[...new Set(list(raw.labels).map(label=>string(label.name).trim()).filter(Boolean))];
 if(labels.length>32||labels.some(label=>label.length>80))throw Error('Too many labels, or a label that is too long');
 const draft:Draft={title,body,items,labels,color:palette[string(raw.color)]??'neutral'};
 // The same export always gives the same ID, so importing twice cannot create copies.
 const memo=create(draft,'keep-'+created+'-'+fingerprint(file.name),new Date(edited).toISOString());
 const status=raw.isTrashed===true?'trashed':raw.isArchived===true?'archived':'active';
 return {memo:{...memo,status,pinned:status==='active'&&raw.isPinned===true},attachments};
}

function string(value:unknown):string{return typeof value==='string'?value:'';}
function list(value:unknown):Record<string,unknown>[]{
 return Array.isArray(value)?value.filter(item=>item&&typeof item==='object'):[];
}
function timestamp(value:unknown):number{
 const ms=Math.floor(Number(value)/1000);
 if(!Number.isFinite(ms)||ms<=0||ms>8.64e15)throw Error('Missing or invalid date');
 return ms;
}
// FNV-1a. It only tells file names apart and has no security role.
function fingerprint(value:string):string{
 let hash=0x811c9dc5;
 for(const unit of new TextEncoder().encode(value))hash=Math.imul(hash^unit,0x01000193)>>>0;
 return hash.toString(36);
}
