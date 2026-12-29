// Fallback metadata only. Snapshot access states and source video URLs are deliberately excluded.
import {shortmaxSnapshotFor} from './shortmax-catalog.mjs';
import {episodeRows as idRows} from './shortmax-episodes-id.mjs';
import {episodeRows as enRows} from './shortmax-episodes-en.mjs';
const cache=new Map();
function index(language){
  if(cache.has(language))return cache.get(language);
  const numbers=new Map(language==='en'?enRows:idRows),entries=new Map();
  for(const item of shortmaxSnapshotFor(language)){
    try {const url=new URL(item.sourceUrl);const path=decodeURIComponent(url.pathname).replace(/\/$/,'');const eps=numbers.get(item.originalId);
      if(Array.isArray(eps)&&eps.length&&eps.length<=1000)entries.set(path,{item,eps});
    } catch { /* Ignore malformed archive metadata. */ }
  }
  cache.set(language,entries);return entries;
}
export function shortmaxSnapshotDetail(path){
  if(typeof path!=='string'||path.length>1500||/[?#\\\x00-\x1f]/.test(path))return null;
  try{
    const decoded=decodeURIComponent(path).normalize('NFC').replace(/\/$/,'');
    const language=decoded.startsWith('/id/drama/')?'id':decoded.startsWith('/drama/')?'en':null;if(!language)return null;
    const entry=index(language).get(decoded);if(!entry)return null;
    const episodes=entry.eps.filter((n,i,all)=>Number.isSafeInteger(n)&&n>0&&n<=10000&&(i===0||n>all[i-1])).map(number=>({originalId:null,number,locked:null}));
    if(!episodes.length)return null;
    return {provider:'shortmax',originalId:entry.item.originalId,title:entry.item.title,synopsis:'',episodes,catalogSource:'snapshot',notice:language==='id'?'Status akses belum diketahui; sumber tidak dapat diperiksa.':'Access status is unknown; the source could not be checked.'};
  }catch{return null}
}
