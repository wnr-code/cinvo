// Merge a user-provided metadata snapshot with public provider results.
// This data is not evidence that any video is available or unlocked.
import {flickreelsSnapshot} from './flickreels-snapshot.mjs';
import {flickreelsEnglishSnapshot} from './flickreels-snapshot-en.mjs';
import {flickreelsCovers} from './flickreels-covers.mjs';
function safePage(item){try{const u=new URL(item.sourceUrl);return u.origin==='https://www.flickreels.net'&&!u.username&&!u.password&&!u.search&&!u.hash&&new RegExp('^/(?:id/)?playlist/[a-z0-9-]+/'+item.originalId+'/episode-1/?$','i').test(u.pathname)}catch{return false}}
export function mergeFlickreelsCatalog(live, snapshot=flickreelsSnapshot, language='id'){
  const items=new Map();
  for(const item of snapshot){
    if(item?.provider==='flickreels' && /^[0-9]{1,30}$/.test(item.originalId||'') && typeof item.title==='string' && item.title && typeof item.sourceUrl==='string' && safePage(item)) items.set(item.originalId,{...item,...(flickreelsCovers[item.originalId]?{coverUrl:flickreelsCovers[item.originalId]}:{})});
  }
  if(live?.provider==='flickreels' && Array.isArray(live.items)){
    for(const item of live.items){
      if(item?.provider!=='flickreels'||!/^[0-9]{1,30}$/.test(item.originalId||'')||typeof item.title!=='string'||!item.title||!safePage(item))continue;
      items.set(item.originalId,{...items.get(item.originalId),...item});
    }
  }
  return {provider:'flickreels',items:[...items.values()],catalogSource:live?.provider==='flickreels'?'live_and_snapshot':'snapshot',notice:language==='en'?'List includes supplied metadata; episode availability depends on the source.':'Daftar mencakup metadata yang disediakan; ketersediaan dan akses episode mengikuti sumber.'};
}

export function flickreelsSnapshotFor(language){return language==='en'?flickreelsEnglishSnapshot:flickreelsSnapshot}
