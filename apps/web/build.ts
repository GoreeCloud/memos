declare const __MEMOS_BUILD__:{version:string;revision:string;date:string};
const local={version:'0.0.0',revision:'local',date:''};
export const build={...(typeof __MEMOS_BUILD__==='undefined'?local:__MEMOS_BUILD__),channel:'Development'};
export const repository='https://github.com/GoreeCloud/memos';
