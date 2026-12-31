function image(value,host) {
 try {const url=new URL(value);return url.protocol==='https:' && url.hostname===host && !url.username && !url.password && !url.port ? url.href : null} catch {return null}
}
export function flickreelsCovers(text) {
 const covers=new Map();let table;
 try {table=JSON.parse(text);if(!Array.isArray(table) || table.length>100000)return covers} catch {return covers}
 const ref=i=>Number.isSafeInteger(i) && i>=0 && i<table.length ? table[i] : null;
 for(const row of table) {
  if(!row || typeof row!=='object' || Array.isArray(row) || !Object.hasOwn(row,'playlet_id') || !Object.hasOwn(row,'cover'))continue;
  const id=String(ref(row.playlet_id)||''),cover=image(ref(row.cover),'zshipubcf.farsunpteltd.com');
  if(/^[0-9]{1,30}$/.test(id) && cover && !covers.has(id))covers.set(id,cover);
 }
 return covers;
}
function readObject(text,start) {
 if(text[start]!=='{')return null;
 let depth=0,quoted=false,escape=false;
 for(let i=start;i<text.length && i<start+30000;i++) {
  const c=text[i];if(quoted){if(escape)escape=false;else if(c==='\\')escape=true;else if(c==='"')quoted=false;continue}
  if(c==='"')quoted=true;else if(c==='{')depth++;else if(c==='}' && --depth===0){try{return JSON.parse(text.slice(start,i+1))}catch{return null}}
 }
 return null;
}
export function netshortMetadata(scripts,language='id') {
 const entries=new Map();
 for(const script of scripts) {
  let envelope;try {const match=/^self\.__next_f\.push\((\[[\s\S]*\])\)\s*;?$/.exec(script.trim());if(!match)continue;envelope=JSON.parse(match[1])}catch{continue}
  const text=Array.isArray(envelope) && typeof envelope[1]==='string'?envelope[1]:'';
  let position=-1;const marker='{"shortPlayLibraryId":';
  while((position=text.indexOf(marker,position+1))>=0) {
   const row=readObject(text,position),id=String(row?.shortPlayId||''),path=typeof row?.shortPlayNameUrl==='string'?row.shortPlayNameUrl:'',title=typeof row?.shortPlayName==='string'?row.shortPlayName.trim():'';
   const pattern=language==='id'?/^\/id\/episode\/[a-z0-9-]{1,200}-([0-9]{1,30})\/?$/i:/^\/episode\/[a-z0-9-]{1,200}-([0-9]{1,30})\/?$/i;
   const match=pattern.exec(path),cover=image(row?.shortPlayCover,'awscover.netshort.com');
   if(match && match[1]===id && title && title.length<=240 && cover && !entries.has(id))entries.set(id,{title,cover});
  }
 }
 return entries;
}
