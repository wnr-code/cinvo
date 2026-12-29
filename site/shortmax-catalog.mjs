// Only non-sensitive series metadata from the user's ZIP; never snapshot video URLs or episode access.
import {snapshotRows as idRows} from './shortmax-snapshot-id.mjs';
import {snapshotRows as enRows} from './shortmax-snapshot-en.mjs';
const ORIGIN='https://www.shorttv.live', COVER='https://akamai-static.shorttv.live';
function validItem(item, language) {
  if(item?.provider!=='shortmax'||!/^\d{1,30}$/.test(item.originalId||'')||typeof item.title!=='string'||!item.title.trim()||item.title.length>240)return false;
  try {
    const u=new URL(item.sourceUrl);if(u.origin!==ORIGIN||u.username||u.password||u.search||u.hash)return false;
    const path=decodeURIComponent(u.pathname),m=/^\/(id\/)?drama\/([^/\\?#%\x00-\x1f]{1,400})-([0-9]{1,30})\/?$/u.exec(path);if(!m||m[3]!==item.originalId||Boolean(m[1])!==(language==='id'))return false;
    return true;
  } catch {return false}
}
function cleanCover(src) {
  try {const u=new URL(src);return u.origin===COVER&&!u.username&&!u.password&&!u.search&&!u.hash?u.href:null} catch{return null}
}
export function shortmaxSnapshotFor(language) {
  const rows=language==='en'?enRows:idRows;
  return rows.map(([originalId,title,path,cover])=>({provider:'shortmax',originalId,title,sourceUrl:ORIGIN+path,coverUrl:COVER+cover}));
}
export function mergeShortmaxCatalog(live,snapshot,language='id') {
  const result=new Map();
  // Live entries come first; they can add current details to a snapshot item.
  for(const source of [live?.provider==='shortmax'&&Array.isArray(live.items)?live.items:[],snapshot]) {
    for(const raw of source) {
      if(!validItem(raw,language))continue;
      const cover=cleanCover(raw.coverUrl),item={provider:'shortmax',originalId:raw.originalId,title:raw.title.trim(),sourceUrl:raw.sourceUrl,...(cover?{coverUrl:cover}:{})};
      const old=result.get(item.originalId);
      if(!old) result.set(item.originalId,item);
      else if(!old.coverUrl&&item.coverUrl) old.coverUrl=item.coverUrl;
    }
  }
  return {provider:'shortmax',items:[...result.values()],catalogSource:live?.provider==='shortmax'?'live_and_snapshot':'snapshot',notice:language==='en'?'Includes supplied catalog metadata; episode availability is checked with the source.':'Termasuk metadata katalog yang diberikan; ketersediaan episode diperiksa ke sumber.'};
}
