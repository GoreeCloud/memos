import {parseRecoveryBundle} from './recovery.ts';
export type RecoveryPreview={source:string;count:number;revisionCount:number;draftCount:number};
export function previewRecovery(source:string):RecoveryPreview{
 const records=parseRecoveryBundle(source);
 return {source,count:records.memos.length,revisionCount:records.history.length,draftCount:records.drafts?.length??0};
}
