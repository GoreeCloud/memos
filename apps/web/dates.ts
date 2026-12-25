const day=86_400_000;
export function shortDate(value:string,now=new Date()):string{
 const date=new Date(value),midnight=(d:Date)=>new Date(d.getFullYear(),d.getMonth(),d.getDate()).getTime();
 const days=Math.round((midnight(now)-midnight(date))/day);
 if(days===0)return date.toLocaleTimeString(undefined,{hour:'numeric',minute:'2-digit'});
 if(days===1)return 'Yesterday';
 if(days>1&&days<7)return date.toLocaleDateString(undefined,{weekday:'long'});
 return date.toLocaleDateString(undefined,{day:'numeric',month:'short',...(date.getFullYear()===now.getFullYear()?{}:{year:'numeric'})});
}
export const fullDate=(value:string)=>new Date(value).toLocaleString(undefined,{dateStyle:'full',timeStyle:'short'});
