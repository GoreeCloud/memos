export type MutationResult<T>={committed:false;error:unknown}|{committed:true;value:T;refresh:'ok'}|{committed:true;value:T;refresh:'failed';error:unknown};
// A post-commit refresh failure must never be reported as a failed write.
export async function runMutation<T>(write:()=>Promise<T>,refresh:()=>Promise<void>):Promise<MutationResult<T>>{
 let value:T;
 try{value=await write();}catch(error){return {committed:false,error};}
 try{await refresh();return {committed:true,value,refresh:'ok'};}
 catch(error){return {committed:true,value,refresh:'failed',error};}
}
