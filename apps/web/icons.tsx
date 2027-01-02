import {hasIcon,iconSvg} from '@goreecloud/ui/icons';

// GoreeCloud UI has no glyph for these, so they are drawn here on the same 24 px grid and stroke.
const extra={
 pin:'<path d="M9 3h6l-1 6 3.5 3.5v1.7h-11v-1.7L10 9z"/><path d="M12 14.2V21"/>',
 pinned:'<path d="M9 3h6l-1 6 3.5 3.5v1.7h-11v-1.7L10 9z" fill="currentColor"/><path d="M12 14.2V21"/>',
 archive:'<path d="M3.5 4.5h17v4.2h-17zM5 8.7V19a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8.7M9.8 12.5h4.4"/>',
 restore:'<path d="M4.5 12a7.5 7.5 0 1 0 2.4-5.5L4 9.2M4 4.5v4.7h4.7"/>',
 undo:'<path d="M8.5 5 4.5 9l4 4M4.5 9h9.3a5.2 5.2 0 0 1 0 10.4H9"/>',
 redo:'<path d="m15.5 5 4 4-4 4M19.5 9h-9.3a5.2 5.2 0 0 0 0 10.4H15"/>',
 palette:'<path d="M12 3.2a8.8 8.8 0 1 0 0 17.6c1.4 0 2-.9 1.7-2-.4-1.4.4-2.5 1.9-2.5h2.2c1.7 0 3-1.3 3-3.1C20.8 7.5 16.8 3.2 12 3.2z"/><path d="M7.6 12.2h.01M9.7 8h.01M14.4 8h.01"/>',
 tag:'<path d="M3.5 4.5v6.6l9 9 7.3-7.3-9-9H4.2a.7.7 0 0 0-.7.7z"/><path d="M7.7 8h.01"/>',
 tagOff:'<path d="M3.5 4.5v6.6l9 9 7.3-7.3-9-9H4.2a.7.7 0 0 0-.7.7z"/><path d="m9.5 9.5 5 5M14.5 9.5l-5 5"/>',
 chart:'<path d="M4 20h16M7 16v-4M12 16V5M17 16V9"/>',
 screen:'<rect x="4" y="4" width="16" height="12" rx="2"/><path d="M9 20h6M12 16v4"/>',
 globe:'<circle cx="12" cy="12" r="8.5"/><path d="M3.5 12h17M12 3.5c5 5.5 5 11.5 0 17M12 3.5c-5 5.5-5 11.5 0 17"/>',
 link:'<path d="M10 14a4 4 0 0 0 6 .4l2.8-2.8a4 4 0 0 0-5.7-5.7L11.7 7.3M14 10a4 4 0 0 0-6-.4l-2.8 2.8a4 4 0 0 0 5.7 5.7l1.4-1.4"/>',
 checklist:'<path d="m3.5 6.5 1.7 1.7 3-3.4M3.5 16.5l1.7 1.7 3-3.4M12 7h8.5M12 17h8.5"/>',
 copy:'<rect x="8.5" y="8.5" width="11.5" height="11.5" rx="2.5"/><path d="M15.5 8.5V6A2 2 0 0 0 13.5 4H6a2 2 0 0 0-2 2v7.5a2 2 0 0 0 2 2h2.5"/>',
 keyboard:'<rect x="2.5" y="6" width="19" height="12" rx="2.5"/><path d="M6.5 10h.01M10 10h.01M14 10h.01M17.5 10h.01M8 14h8"/>',
 memo:'<path d="M5 3.5h14a1.5 1.5 0 0 1 1.5 1.5v9.5l-6 6H5A1.5 1.5 0 0 1 3.5 19V5A1.5 1.5 0 0 1 5 3.5z"/><path d="M20.5 14.5h-4.5a1.5 1.5 0 0 0-1.5 1.5v4.5M7.5 8.5h9M7.5 12h5.5"/>',
 scan:'<path d="M4 8V6.2A2.2 2.2 0 0 1 6.2 4H8M16 4h1.8A2.2 2.2 0 0 1 20 6.2V8M20 16v1.8a2.2 2.2 0 0 1-2.2 2.2H16M8 20H6.2A2.2 2.2 0 0 1 4 17.8V16M8 9h8M12 9v7"/>',
 camera:'<path d="M4 8h3.5L9.5 5.5h5l2 2.5H20v11H4z"/><circle cx="12" cy="13" r="3.3"/>',
 picture:'<rect x="4" y="5" width="16" height="14" rx="2.5"/><circle cx="9" cy="10" r="1.6"/><path d="m5 17 4.5-4 3 2.5 3-3.5 4.2 4"/>',
 bold:'<path d="M7.5 4.5h5a3.6 3.6 0 0 1 0 7.2h-5zM7.5 11.7h6a3.9 3.9 0 0 1 0 7.8h-6z"/>',
 italic:'<path d="M10.5 4.5h6M7.5 19.5h6M14 4.5l-4 15"/>',
 strike:'<path d="M4 12h16M16.5 7.5c-.5-2-2.2-3-4.5-3-2.7 0-4.5 1.3-4.5 3.4 0 .7.2 1.3.6 1.8M7 16c.4 2.3 2.3 3.5 5 3.5 2.9 0 4.8-1.4 4.8-3.7 0-.6-.1-1.2-.4-1.7"/>',
 heading:'<path d="M6 4.5v15M18 4.5v15M6 12h12"/>',
 bullets:'<path d="M9.5 6.5H20M9.5 12H20M9.5 17.5H20M4.5 6.5h.01M4.5 12h.01M4.5 17.5h.01"/>',
} as const;
export type IconName=keyof typeof extra|'archive'|'home'|'search'|'close'|'chevronDown'|'chevronRight'|'arrowLeft'|'check'|'plus'|'info'|'alert'|'settings'|'sun'|'moon'|'file'|'download'|'upload'|'edit'|'trash'|'lock'|'shield'|'cloud'|'clock'|'grid'|'more'|'eye'|'help'|'external'|'sparkle';

const markup=(name:string,size:number)=>hasIcon(name)?iconSvg(name,{size}):
 `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${extra[name as keyof typeof extra]}</svg>`;

// Each glyph is made once. A new object per render would make React draw every icon again on
// every key, and that also breaks the browser's undo into single letters.
const made=new Map<string,{__html:string}>();
function glyph(name:string,size:number){
 const key=name+size;let html=made.get(key);
 if(!html)made.set(key,html={__html:markup(name,size)});
 return html;
}

// Glyphs are constants from this file and GoreeCloud UI. Memo text never reaches this markup.
export function Icon({name,size=20}:{name:IconName;size?:16|18|20|24|32}){
 return <span className="icon" aria-hidden="true" dangerouslySetInnerHTML={glyph(name,size)}/>;
}
