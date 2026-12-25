// First-party compatibility assessment for records supplied by a future qualified archive adapter.
// No archive reads, network calls, data conversion, or persistence.
export type ImportMetadata={
 uid:string;state:string;visibility:string;pinned:boolean;
 tags?:readonly string[];relations?:readonly {type:string;memo:string}[];
 attachments?:readonly unknown[];reactions?:readonly unknown[];
 parent?:string;space?:unknown;location?:unknown;
};
export type ImportFinding={code:string;severity:'review'|'blocking';message:string};
export function assessImportMetadata(record:ImportMetadata,archiveIds:ReadonlySet<string>,localIds:ReadonlySet<string>):ImportFinding[]{
 const findings:ImportFinding[]=[];
 const add=(code:string,severity:ImportFinding['severity'],message:string)=>findings.push({code,severity,message});
 if(!/^[A-Za-z0-9](?:[A-Za-z0-9-]{0,34}[A-Za-z0-9])?$/.test(record.uid))add('invalid-id','blocking','Source memo ID is outside the qualified format grammar.');
 if(localIds.has(record.uid))add('identity-collision','blocking','Existing memo identity requires explicit reconciliation.');
 if(record.state!=='NORMAL'&&record.state!=='ARCHIVED')add('state','blocking','Unknown source state requires review.');
 if(record.visibility!=='PRIVATE')add('visibility','blocking','Source visibility cannot be preserved by the current private local model.');
 if(record.pinned&&record.state==='ARCHIVED')add('archive-pin','blocking','Archived pinned state cannot be preserved.');
 if(record.attachments?.length)add('attachments','blocking','Attachment storage and recovery are not qualified.');
 if(record.space!==undefined)add('space','blocking','Space membership cannot be preserved.');
 if(record.parent!==undefined)add('parent','blocking','Comment threading cannot be preserved.');
 if(record.location!==undefined)add('location','blocking','Location metadata cannot be preserved.');
 if(record.reactions?.length)add('reactions','review','Informational reactions are not supported by the local model.');
 if(record.tags?.length)add('tags','review','Source tags are informational; label conversion requires a verified mapping.');
 for(const relation of record.relations??[]){
  if(relation.type!=='REFERENCE')add('relation-type','blocking','Unsupported relationship type.');
  else if(relation.memo===record.uid||!archiveIds.has(relation.memo))add('relation-target','blocking','Relationship target is outside the import set or self-referential.');
  else add('relation','review','Reference conversion requires a qualified identity map.');
 }
 add('provenance','review','Creator and original creation time require a provenance mapping; no account identity is inherited.');
 return findings;
}
