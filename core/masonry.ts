// Shortest-column masonry with column memory.
//
// Placing every tile in the shortest column gives a compact board, but a naive
// layout moves tiles between columns whenever one of them changes height. Here a
// tile keeps its column once it has been placed with a measured height, so ticking
// a checklist item never makes neighbouring memos jump sideways.
// Numbers are kept in typed arrays, because a board may hold 50,000 memos and is laid out on every change.
export type Placement={id:string;index:number;column:number;top:number;height:number};
export type Board={ids:readonly string[];column:Uint8Array;top:Float64Array;size:Float64Array;height:number;columns:Map<string,number>};

export function columnCount(width:number,minTile:number,gap:number,max=8):number{
 if(!Number.isFinite(width)||width<=0||!(minTile>0)||gap<0)return 1;
 return Math.max(1,Math.min(max,Math.floor((width+gap)/(minTile+gap))));
}

export function tileWidth(width:number,columns:number,gap:number):number{
 return Math.max(0,(width-gap*(columns-1))/columns);
}

export function placeTiles(
 ids:readonly string[],
 measured:ReadonlyMap<string,number>,
 estimate:(id:string,index:number)=>number,
 columns:number,
 gap:number,
 remembered:ReadonlyMap<string,number>=new Map(),
):Board{
 if(!Number.isInteger(columns)||columns<1)throw Error('Masonry needs at least one column');
 const count=ids.length,bottoms=new Array<number>(columns).fill(0),kept=new Map<string,number>();
 const at=new Uint8Array(count),top=new Float64Array(count),size=new Float64Array(count);
 let trusted=true;
 for(let index=0;index<count;index++){
  const id=ids[index],height=measured.get(id),memory=remembered.get(id);
  // An unmeasured tile makes every later placement provisional.
  if(height===undefined)trusted=false;
  const column=memory!==undefined&&memory<columns?memory:shortest(bottoms),room=height??Math.max(0,estimate(id,index));
  at[index]=column;top[index]=bottoms[column];size[index]=room;
  bottoms[column]+=room+gap;
  if(trusted)kept.set(id,column);
 }
 return {ids,column:at,top,size,height:Math.max(0,Math.max(...bottoms)-(count?gap:0)),columns:kept};
}

function shortest(bottoms:readonly number[]):number{
 let best=0;
 // A one-pixel tolerance keeps reading order when columns are practically level.
 for(let i=1;i<bottoms.length;i++)if(bottoms[i]<bottoms[best]-1)best=i;
 return best;
}

// Only tiles near the viewport are drawn, so a board of 50,000 memos stays responsive.
export function tilesInView(board:Board,from:number,to:number):Placement[]{
 const {ids,column,top,size}=board,shown:Placement[]=[];
 for(let index=0;index<ids.length;index++)if(top[index]<to&&top[index]+size[index]>from)shown.push({id:ids[index],index,column:column[index],top:top[index],height:size[index]});
 return shown;
}
