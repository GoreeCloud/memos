const day=86_400_000;
// Making a formatter is slow, so each one is made once.
const clock=new Intl.DateTimeFormat(undefined,{hour:'numeric',minute:'2-digit'}),weekday=new Intl.DateTimeFormat(undefined,{weekday:'long'}),short=new Intl.DateTimeFormat(undefined,{day:'numeric',month:'short'}),dated=new Intl.DateTimeFormat(undefined,{day:'numeric',month:'short',year:'numeric'}),full=new Intl.DateTimeFormat(undefined,{dateStyle:'full',timeStyle:'short'});
export function shortDate(value:string,now=new Date()):string{
 const date=new Date(value),midnight=(d:Date)=>new Date(d.getFullYear(),d.getMonth(),d.getDate()).getTime();
 const days=Math.round((midnight(now)-midnight(date))/day);
 if(days===0)return clock.format(date);
 if(days===1)return 'Yesterday';
 if(days>1&&days<7)return weekday.format(date);
 return (date.getFullYear()===now.getFullYear()?short:dated).format(date);
}
export const fullDate=(value:string)=>full.format(new Date(value));
