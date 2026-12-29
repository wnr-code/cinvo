// Merge a user-provided metadata snapshot with public provider results.
// This data is not evidence that any video is available or unlocked.
import {flickreelsSnapshot} from './flickreels-snapshot.mjs';
export function mergeFlickreelsCatalog(live, snapshot=flickreelsSnapshot){
  const items=new Map();
  for(const item of snapshot){
    if(item?.provider==='flickreels' && /^[0-9]{1,30}$/.test(item.originalId||'') && typeof item.title==='string' && item.title && typeof item.sourceUrl==='string') items.set(item.originalId,{...item});
  }
  if(live?.provider==='flickreels' && Array.isArray(live.items)){
    for(const item of live.items){
      if(item?.provider!=='flickreels'||!/^[0-9]{1,30}$/.test(item.originalId||'')||typeof item.title!=='string'||!item.title)continue;
      items.set(item.originalId,{...items.get(item.originalId),...item});
    }
  }
  return {provider:'flickreels',items:[...items.values()],catalogSource:live?.provider==='flickreels'?'live_and_snapshot':'snapshot',notice:'Daftar mencakup metadata yang disediakan; ketersediaan dan akses episode mengikuti sumber.'};
}
