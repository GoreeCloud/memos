// Where a tip may stand. It points at a real control and never covers what somebody is writing
// or the button that finishes it. When there is no such place, the tip waits.
export const tipIds=['checklist','pin','link','search'] as const;
export type TipId=typeof tipIds[number];
export type Box={left:number;top:number;width:number;height:number};
export type TipPlace={left:number;top:number;pinX:number;pinY:number;endX:number;endY:number};
const GAP=38,MARGIN=12;
export function placeTip(target:Box,note:{width:number;height:number},view:{width:number;height:number},keep:readonly Box[]=[],around?:Box):TipPlace|null{
 const middle=target.left+target.width/2,bottom=target.top+target.height;
 if(target.width<=0||target.height<=0||target.left<0||target.left+target.width>view.width||target.top<0||bottom>view.height)return null;
 const left=Math.max(MARGIN,Math.min(middle-note.width/2,view.width-note.width-MARGIN)),near={above:target.top-GAP-note.height,below:bottom+GAP};
 // Best is outside of what the control belongs to, such as the whole memo. Close by is the second choice.
 const far=around?{above:Math.min(around.top,target.top)-GAP-note.height,below:Math.max(around.top+around.height,bottom)+GAP}:near;
 const free=(top:number)=>top>=MARGIN&&top+note.height<=view.height-MARGIN&&keep.every(box=>box.width<=0||box.height<=0||left+note.width<=box.left||left>=box.left+box.width||top+note.height<=box.top||top>=box.top+box.height);
 const up=target.top+target.height/2>view.height/2,top=[far,near].flatMap(({above,below})=>up?[above,below]:[below,above]).find(free);
 if(top===undefined)return null;
 return {left,top,pinX:left+note.width*.42,pinY:top+2,endX:Math.max(target.left+14,Math.min(middle,target.left+target.width-14)),endY:top<target.top?target.top-7:bottom+7};
}
// Two or more short plain lines look like something to tick off.
export function looksLikeList(body:string):boolean{
 const lines=body.split('\n').map(line=>line.trim()).filter(Boolean);
 return lines.length>1&&lines.length<=40&&lines.every(line=>line.length<=48&&!/^(#{1,3}\s|>|```|\d+[.)]\s)/.test(line)&&!/[.!?:]$/.test(line));
}
