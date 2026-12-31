import {flickreelsCovers as extractFlickreelsCovers,netshortMetadata} from "./source-cover-metadata.mjs";
const SOURCES=Object.freeze({
 netshort:{origin:'https://netshort.com',scope:'div.mb-10',headings:{id:['Drama Populer'],en:['Trending Now']},path:{id:'/id/',en:'/'}},
 moboreels:{origin:'https://www.moboreels.com',scope:'div.home-list',headings:{id:['Seri Populer'],en:['Popular Series']},path:{id:'/id/',en:'/'}},
 flickreels:{origin:'https://www.flickreels.net',scope:'div.column-list',headings:{id:['Peringkat Drama Populer'],en:['7-Day Star']},path:{id:'/id/',en:'/'}}
});
async function getSerealTrending(fetcher,Rewriter) {
 const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),10000);
 try {
  const response=await fetcher('https://www.sereal.com/',{headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});
  if(!response.ok || !response.body || response.redirected)return {provider:'sereal',error:'provider_unavailable'};
  let text='';
  await new Rewriter().on('script[id="__NUXT_DATA__"]',{text(chunk){if(text.length<=2000000)text+=chunk.text}}).transform(response).arrayBuffer();
  if(text.length>2000000)return {provider:'sereal',error:'provider_response_too_large'};
  const data=JSON.parse(text);if(!Array.isArray(data) || data.length>100000)return {provider:'sereal',error:'provider_ranking_unverified'};
  function ref(index){
   if(!Number.isSafeInteger(index) || index<0 || index>=data.length)return undefined;
   let value=data[index];if(Array.isArray(value) && value[0]==='Reactive' && Number.isSafeInteger(value[1])) value=data[value[1]];
   return value;
  }
  const columns=data.filter(o=>o && typeof o==='object' && !Array.isArray(o) && ref(o.columnName)==='Most Trending' && Array.isArray(ref(o.records)));
  if(columns.length!==1)return {provider:'sereal',error:'provider_ranking_unverified'};
  const items=[],seen=new Set();
  for(const index of ref(columns[0].records)) {
   const row=ref(index),id=String(ref(row?.contentId)||''),title=String(ref(row?.contentName)||'').trim();
   if(!/^[0-9]{9,21}$/.test(id) || !title || title.length>240 || seen.has(id))continue;
   const item={provider:'sereal',originalId:id,title,sourceUrl:'https://www.sereal.com/reel-shorts/'+id+'/1/'};
   try {const cover=new URL(ref(row.url));if(cover.protocol==='https:' && cover.hostname==='static.serealshort.com' && !cover.username && !cover.password && !cover.port)item.coverUrl=cover.href}catch{}
   seen.add(id);items.push(item);
  }
  return items.length?{provider:'sereal',items,catalogSource:'official_trending'}:{provider:'sereal',error:'provider_ranking_unverified'};
 }catch{return {provider:'sereal',error:'provider_unavailable'}}finally{clearTimeout(timer)}
}

export async function getProviderTrending(provider,language='id',fetcher=fetch,Rewriter=globalThis.HTMLRewriter) {
 if(!['id','en'].includes(language))return {provider,error:'invalid_provider'};
 if(!Rewriter)return {provider,error:'provider_unavailable'};
 if(provider==='sereal')return getSerealTrending(fetcher,Rewriter);
 const config=SOURCES[provider];if(!config)return {provider,error:'invalid_provider'};
 const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),10000);
 try {
  let next=config.origin+config.path[language],response;
  for(let hop=0;hop<=2;hop++) {
   response=await fetcher(next,{headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});
   if(![301,302,303,307,308].includes(response.status))break;
   const location=response.headers.get('location');if(!location || hop===2)return {provider,error:'provider_unavailable'};
   const target=new URL(location,next);if(target.origin!==config.origin || target.username || target.password)return {provider,error:'provider_unavailable'};next=target.href;
  }
  if(!response?.ok || !response.body || response.redirected)return {provider,error:'provider_unavailable'};
  let scope=null,current=null,heading=null,verified=false,nuxt='',script='';const items=new Map(),scripts=[];
  const container={element(e){const target={ranked:false};scope=target;e.onEndTag(()=>{if(scope===target)scope=null})}};
  const h2={element(e){if(!scope)return;const state={text:'',scope};heading=state;e.onEndTag(()=>{if(state.scope===scope && config.headings[language].some(label=>state.text.includes(label))){scope.ranked=true;verified=true}if(heading===state)heading=null})},text(c){if(heading)heading.text+=c.text}};
  const anchor={element(e){
   if(!scope?.ranked)return;
   const href=e.getAttribute('href')||'';
   const pattern=provider==='netshort'?/^\/(?:id\/)?episode\/[a-z0-9-]{1,200}-([0-9]{1,30})\/?$/i:provider==='moboreels'?/^\/(?:id\/)?drama\/[a-z0-9%-]{1,150}-([0-9]{6,21})\/?$/i:/^\/(?:id\/)?playlist\/[a-z0-9-]{1,200}\/([0-9]{1,30})\/episode-1\/?$/i;
   const match=pattern.exec(href);if(!match)return;
   const target={id:match[1],href,title:'',cover:null,text:''};current=target;
   e.onEndTag(()=>{const title=(target.title||target.text).replace(/\s+/g,' ').trim().slice(0,240);if(title && !items.has(target.id)){const item={provider,originalId:target.id,title,sourceUrl:config.origin+target.href};if(target.cover)item.coverUrl=target.cover;items.set(target.id,item)}if(current===target)current=null})
  },text(c){if(current && current.text.length<500)current.text+=c.text}};
  const image={element(e){if(!current)return;current.title=(e.getAttribute('alt')||'').trim();try{const u=new URL(e.getAttribute('src'));const hosts=provider==='netshort'?['awscover.netshort.com']:provider==='moboreels'?['video-cdn3.cdreader.com']:['zshipubcf.farsunpteltd.com'];if(u.protocol==='https:'&&hosts.includes(u.hostname)&&!u.username&&!u.password&&!u.port)current.cover=u.href}catch{}}};
  const scriptHandler={element(e){script='';e.onEndTag(()=>{if(script.length<=500000)scripts.push(script)})},text(c){if(script.length<=500000)script+=c.text}};
  await new Rewriter().on(config.scope,container).on('h2',h2).on('a[href]',anchor).on('a[href] img',image).on('script',scriptHandler).on('script[id="__NUXT_DATA__"]',{text(c){if(nuxt.length<=1000000)nuxt+=c.text}}).transform(response).arrayBuffer();
  if(provider==='flickreels') {const covers=extractFlickreelsCovers(nuxt);for(const item of items.values()){const cover=covers.get(item.originalId);if(cover)item.coverUrl=cover}}
  if(provider==='netshort') {const metadata=netshortMetadata(scripts,language);for(const item of items.values()){const row=metadata.get(item.originalId);if(row){item.title=row.title;item.coverUrl=row.cover}}}
  return verified&&items.size?{provider,items:[...items.values()],catalogSource:'official_trending'}:{provider,error:'provider_ranking_unverified'};
 } catch {return {provider,error:'provider_unavailable'}} finally{clearTimeout(timer)}
}
