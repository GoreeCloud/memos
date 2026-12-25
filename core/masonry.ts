// Shortest-column masonry with column memory.
//
// Placing every tile in the shortest column gives a compact board, but a naive
// layout moves tiles between columns whenever one of them changes height. Here a
// tile keeps its column once it has been placed with a measured height, so ticking
// a checklist item never makes neighbouring memos jump sideways.
export type Placement={id:string;column:number;top:number;height:number};
export type Board={tiles:Placement[];height:number;columns:Map<string,number>};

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
 estimate:(id:string)=>number,
 columns:number,
 gap:number,
 remembered:ReadonlyMap<string,number>=new Map(),
):Board{
 if(!Number.isInteger(columns)||columns<1)throw Error('Masonry needs at least one column');
 const bottoms=new Array<number>(columns).fill(0),kept=new Map<string,number>(),tiles:Placement[]=[];
 let trusted=true;
 for(const id of ids){
  const height=measured.get(id),memory=remembered.get(id);
  // An unmeasured tile makes every later placement provisional.
  if(height===undefined)trusted=false;
  const column=memory!==undefined&&memory<columns?memory:shortest(bottoms);
  const size=height??Math.max(0,estimate(id));
  tiles.push({id,column,top:bottoms[column],height:size});
  bottoms[column]+=size+gap;
  if(trusted)kept.set(id,column);
 }
 return {tiles,height:Math.max(0,Math.max(...bottoms)-(ids.length?gap:0)),columns:kept};
}

function shortest(bottoms:readonly number[]):number{
 let best=0;
 // A one-pixel tolerance keeps reading order when columns are practically level.
 for(let i=1;i<bottoms.length;i++)if(bottoms[i]<bottoms[best]-1)best=i;
 return best;
}

// Only tiles near the viewport are drawn, so a board of 50,000 memos stays responsive.
export function tilesInView(tiles:readonly Placement[],from:number,to:number):Placement[]{
 return tiles.filter(tile=>tile.top<to&&tile.top+tile.height>from);
}
