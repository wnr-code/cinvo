import {test} from 'node:test';
import assert from 'node:assert/strict';
import {getWeTVCatalog,getWeTVDetail,getWeTVExplore,getWeTVExplorePage} from '../wetv-catalog.mjs';

class FakeHTMLRewriter {
  handlers=[];
  on(selector,handler) { this.handlers.push({selector,handler}); return this; }
  transform(response) {
    const handlers=this.handlers;
    return {arrayBuffer:async()=>{
      const html=await response.text();
      const attrs=raw=>Object.fromEntries([...raw.matchAll(/([\w:-]+)\s*=\s*["']([^"']*)["']/g)].map(m=>[m[1],m[2]]));
      for(const match of html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/gi)) {
        const values=attrs(match[1]);
        for(const entry of handlers.filter(x=>x.selector==='script' || (x.selector==='script[type="application/ld+json"]' && values.type==='application/ld+json'))) {
          let end=()=>{};
          entry.handler.element({getAttribute:name=>values[name]??null,onEndTag:callback=>{end=callback;}});
          entry.handler.text?.({text:match[2]});
          end();
        }
      }
      for(const match of html.matchAll(/<meta\b([^>]*)>/gi)) {
        const values=attrs(match[1]);
        for(const entry of handlers.filter(x=>x.selector.startsWith('meta'))) entry.handler.element({getAttribute:name=>values[name]??null});
      }
      for(const match of html.matchAll(/<a\b([^>]*)>([\s\S]*?)<\/a>/gi)) {
        const values=attrs(match[1]);
        const text=match[2].replace(/<[^>]*>/g,' ').replace(/\s+/g,' ').trim();
        let end=()=>{};
        const element={getAttribute:name=>values[name]??null,onEndTag:callback=>{end=callback;}};
        for(const entry of handlers.filter(x=>x.selector==='a[href]')) {
          entry.handler.element(element);
          if(text) entry.handler.text?.({text});
        }
        const image=/<img\b([^>]*)>/i.exec(match[2]);
        if(image) {
          const imageAttrs=attrs(image[1]);
          for(const entry of handlers.filter(x=>x.selector==='a[href] img')) entry.handler.element({getAttribute:name=>imageAttrs[name]??null});
        }
        end();
      }
    }};
  }
}

const response=html=>new Response(html,{status:200,headers:{'content-type':'text/html'}});
function sourcePage(id, duration, opts={}) {
  const url=`https://wetv.vip/id/play/${id}/abcdefghij1-EP01%3A_Title`;
  const seriesId=`https://wetv.vip/id/play/${id}-Title#series`;
  const graph=[
    {'@type':'TVSeries','@id':seriesId,url:`https://wetv.vip/id/play/${id}-Title`,name:'A short drama',numberOfEpisodes:48},
    {'@type':'TVEpisode',url,episodeNumber:1,partOfSeries:{'@id':seriesId},video:{'@id':url+'#video'}},
    {'@type':'VideoObject','@id':url+'#video',url,duration}
  ];
  if (opts.otherId) graph[0].url=`https://wetv.vip/id/play/${opts.otherId}`;
  return `<script type="application/ld+json">${JSON.stringify({'@graph':graph})}</script>`;
}
function catalogFetcher(catalog, pages) {
  return async url=>{
    const path=new URL(url).pathname;
    return response(path==='/id/channel/10336' ? '<script>self.__next_f.push('+JSON.stringify([1,'7:'+JSON.stringify(['$','$x',null,{data:{channelId:'10336'}}])+'\n'])+')</script>'+catalog : (pages[path] || ''));
  };
}
test('WeTV catalog verifies the first episode duration from the same official series',async()=>{
  const html='<a href="/id/play/abcdefghijklmno"><img src="https://vcover-vt-pic.wetvinfo.com/poster.jpg">A drama</a><a href="/id/play/longseriesid123">Long</a><a href="https://evil.test/id/play/foreignsource12">Bad</a>';
  const pages={'/id/play/abcdefghijklmno':sourcePage('abcdefghijklmno','PT0H3M4S'),'/id/play/longseriesid123':sourcePage('longseriesid123','PT0H42M17S')};
  const result=await getWeTVCatalog(catalogFetcher(html,pages),FakeHTMLRewriter,'id',[]);
  assert.equal(result.provider,'wetv');
  assert.equal(result.items.length,1);
  assert.equal(result.items[0].originalId,'abcdefghijklmno');
  assert.equal(result.items[0].sourceUrl,'https://wetv.vip/id/play/abcdefghijklmno');
  assert.equal(result.items[0].coverUrl,'https://vcover-vt-pic.wetvinfo.com/poster.jpg');
});
test('WeTV detail returns episode page URLs, not media URLs',async()=>{
  const html='<meta property="og:title" content="Liao Zhai"><meta property="og:description" content="Series synopsis"><a href="/id/fullplay/nmrrmu3fs9sldn4/l4103rt0xw1-EP01%3A_Liao_Zhai">1</a><a href="/id/fullplay/nmrrmu3fs9sldn4/u4103p2cp75-EP09%3A_Liao_Zhai">9</a><a href="/id/fullplay/nmrrmu3fs9sldn4/b41030z68el-Trailer_EP08">8</a>';
  const result=await getWeTVDetail('/id/fullplay/nmrrmu3fs9sldn4-Liao_Zhai',async()=>response(html),FakeHTMLRewriter);
  assert.equal(result.provider,'wetv');
  assert.equal(result.title,'Liao Zhai');
  assert.equal(result.synopsis,'Series synopsis');
  assert.deepEqual(result.episodes.map(x=>x.number),[1,9]);
  assert.equal(result.episodes[0].url,'https://wetv.vip/id/fullplay/nmrrmu3fs9sldn4/l4103rt0xw1-EP01%3A_Liao_Zhai');
  assert.equal(result.episodes[0].locked,null);
});
test('WeTV detail rejects non-official paths',async()=>{
  const result=await getWeTVDetail('https://evil.test/fullplay/series-1',async()=>response(''),FakeHTMLRewriter);
  assert.equal(result.error,'invalid_path');
});
test('WeTV current play paths retain episode identity and do not invent access',async()=>{
  const html='<meta property="og:title" content="A series"><a href="/id/play/nmrrmu3fs9sldn4/l4103rt0xw1-EP01%3A_Liao_Zhai">1</a><a href="/id/play/nmrrmu3fs9sldn4/f4103v0uey6-EP02%3A_Liao_Zhai">2</a>';
  const result=await getWeTVDetail('/id/play/nmrrmu3fs9sldn4',async()=>response(html),FakeHTMLRewriter);
  assert.deepEqual(result.episodes.map(x=>x.number),[1,2]);
  assert.equal(result.episodes[0].locked,null);
  assert.match(result.episodes[0].url,/wetv\.vip\/id\/play\//);
});

test('WeTV catalog rejects unverified duration and cross-series metadata',async()=>{
  const html='<a href="/id/play/nmrrmu3fs9sldn4">A series</a>';
  for (const page of ['',sourcePage('nmrrmu3fs9sldn4','PT0H42M17S'),sourcePage('nmrrmu3fs9sldn4','PT0H1M0S',{otherId:'otherseriesid12'})]) {
    const result=await getWeTVCatalog(catalogFetcher(html,{'/id/play/nmrrmu3fs9sldn4':page}),FakeHTMLRewriter,'id',[]);
    assert.equal(result.error,'provider_empty_or_changed');
  }
});

test('WeTV catalog falls back to real verified snapshot when the source is unavailable',async()=>{
  const result=await getWeTVCatalog(async()=>new Response(null,{status:503}),FakeHTMLRewriter,'id');
  assert.equal(result.catalogSource,'snapshot');
  assert.equal(result.items[0].originalId,'870uyol5lt02ide');
  assert.equal(result.items[0].sourceUrl,'https://wetv.vip/id/play/870uyol5lt02ide');
  assert.equal(Object.hasOwn(result.items[0],'locked'),false);
  assert.ok(result.items.some(item=>item.originalId==='870uyol5lt02ide'));
  assert.ok(result.items.some(item=>item.originalId==='aotlc30cpo6hbkw'));
  assert.ok(result.items.some(item=>item.originalId==='b8y91cf93lj2u0q'));
  assert.ok(result.items.some(item=>item.originalId==='r8s0kuzi1zzulwi'));
  for (const id of ['vtj6oydkwttx1pa','54g83eqg0at2i31','0hh3wjai17pl61p','mela7x5p6zp0jig','7743sd3e3p9s3qr','pwtt4eua3ebrzwc','nblb2xzybxeayij']) assert.ok(result.items.some(item=>item.originalId===id));
  assert.equal(result.items.find(item=>item.originalId==='pzk4qf2zu5td6gr').category,'Mini Series');
  assert.equal(result.items.find(item=>item.originalId==='nmrrmu3fs9sldn4').category,'Drama');
  assert.equal(result.items.length,34);
  assert.ok(result.items.every(item=>['Drama','Mini Series'].includes(item.category)));
  assert.equal(new Set(result.items.map(item=>item.originalId)).size,result.items.length);
});

test('WeTV detail safely reads additional episodes from source metadata without assuming access',async()=>{
 const id='vtj6oydkwttx1pa';
 const payload=['$','$L5a',null,{cid:id,episodes:[{id:'abcdefghij1',episode:'01',title:'EP01: Drama',isFree:true},{id:'abcdefghij2',episode:'02',title:'EP02: Drama',isFree:false}]}];
 const script='self.__next_f.push('+JSON.stringify([1,'16:'+JSON.stringify(payload)+'\n'])+')';
 const html='<a href="/id/play/'+id+'/abcdefghij1-EP01%3A_Drama">1</a><script>'+script+'</script>';
 const result=await getWeTVDetail('/id/play/'+id,async()=>response(html),FakeHTMLRewriter);
 assert.deepEqual(result.episodes.map(e=>e.number),[1,2]);
 assert.equal(result.episodes[1].url,'https://wetv.vip/id/play/'+id+'/abcdefghij2');
 assert.equal(result.episodes[1].locked,null);
});
test('WeTV detail rejects embedded metadata for a different series',async()=>{
 const id='vtj6oydkwttx1pa';
 const payload=['$','$L5a',null,{cid:'otherseries123',episodes:[{id:'abcdefghij2',episode:'02',title:'EP02: Other'}]}];
 const script='self.__next_f.push('+JSON.stringify([1,'16:'+JSON.stringify(payload)+'\n'])+')';
 const html='<a href="/id/play/'+id+'/abcdefghij1-EP01%3A_Drama">1</a><script>'+script+'</script>';
 const result=await getWeTVDetail('/id/play/'+id,async()=>response(html),FakeHTMLRewriter);
 assert.deepEqual(result.episodes.map(e=>e.number),[1]);
});

test('WeTV catalog rejects the general-home response when the requested channel falls back',async()=>{
  const page='<script>self.__next_f.push('+JSON.stringify([1,'7:'+JSON.stringify(['$','$x',null,{data:{channelId:'1001'}}])+'\n'])+')</script><a href="/id/play/abcdefghijklmno">Home</a>';
  const result=await getWeTVCatalog(async()=>response(page),FakeHTMLRewriter,'id',[]);
  assert.equal(result.error,'provider_empty_or_changed');
});

test('WeTV detail fills missing episodes from the same series ordered video metadata',async()=>{
 const id='870uyol5lt02ide';
 const ids=['a4102y7l6np','t4102tkc4gf','e4102qiie5w','o4102ye61xd'];
 const state={cid:id,album:{id,video_ids_country:ids.join(','),episode_updated_country:'4'},episodes:ids.slice(0,2).map((id,i)=>({id,episode:String(i+1),title:'EP0'+(i+1)}))};
 const script='self.__next_f.push('+JSON.stringify([1,'16:'+JSON.stringify(['$','$x',null,state])+'\n'])+')';
 const result=await getWeTVDetail('/id/play/'+id,async()=>response('<script>'+script+'</script>'),FakeHTMLRewriter);
 assert.deepEqual(result.episodes.map(e=>e.originalId),ids);
 assert.deepEqual(result.episodes.map(e=>e.number),[1,2,3,4]);
 assert.equal(result.episodes[3].locked,null);
});
test('WeTV detail rejects unaligned or foreign ordered metadata',async()=>{
 const id='870uyol5lt02ide',ids=['a4102y7l6np','t4102tkc4gf','e4102qiie5w'];
 for(const album of [{id:'otherforeignid1',video_ids_country:ids.join(','),episode_updated_country:'3'},{id,video_ids_country:[ids[1],ids[0],ids[2]].join(','),episode_updated_country:'3'},{id,video_ids_country:ids.join(','),episode_updated_country:'4'}]) {
  const state={cid:id,album,episodes:ids.slice(0,2).map((id,i)=>({id,episode:String(i+1)}))};
  const script='self.__next_f.push('+JSON.stringify([1,'16:'+JSON.stringify(['$','$x',null,state])+'\n'])+')';
  const result=await getWeTVDetail('/id/play/'+id,async()=>response('<script>'+script+'</script>'),FakeHTMLRewriter);
  assert.deepEqual(result.episodes.map(e=>e.number),[1,2]);
 }
});
test('WeTV access labels require consistent verified source statuses and remain separate from entitlement',async()=>{
 const id='nmrrmu3fs9sldn4';
 const entries=[{id:'abcdefghij1',episode:'01',default_pay_status:8,isFree:true},{id:'abcdefghij2',episode:'02',default_pay_status:6,isFree:false},{id:'abcdefghij3',episode:'03',default_pay_status:9,isFree:false},{id:'abcdefghij4',episode:'04',default_pay_status:9,isFree:true},{id:'abcdefghij5',episode:'05',isFree:false}];
 const script='self.__next_f.push('+JSON.stringify([1,'16:'+JSON.stringify(['$','$x',null,{cid:id,episodes:entries}])+'\n'])+')';
 const result=await getWeTVDetail('/id/play/'+id,async()=>response('<script>'+script+'</script>'),FakeHTMLRewriter);
 assert.deepEqual(result.episodes.map(x=>x.access??null),['free','vip','rent',null,null]);
 assert.ok(result.episodes.every(x=>x.locked===null));
});

test('WeTV explore verifies filters and keeps only official poster records',async()=>{
 const html='<a class="selected" dt-params="mod_id=mod_filter" href="/id/explorar?pay_status=2&amp;first_category=3">Anime</a><a class="selected" dt-params="mod_id=mod_filter" href="/id/explorar?pay_status=2&amp;first_category=3">Gratis</a><a dt-eid="poster" dt-params="mod_id=roll_poster" href="/id/play/hxbo2n9ddthgr29"><img alt="Penakluk &amp; Langit" src="https://vcover-vt-pic.wetvinfo.com/image.jpg"></a><a dt-eid="poster" dt-params="mod_id=roll_poster" href="https://evil.example/id/play/badtitle12345"><img alt="Bad"></a>';
 const result=await getWeTVExplore('anime','free','id',async()=>response(html),FakeHTMLRewriter);
 assert.equal(result.channel,'anime');assert.equal(result.access,'free');assert.equal(result.items.length,1);
 assert.equal(result.items[0].title,'Penakluk & Langit');assert.equal(result.items[0].sourceUrl,'https://wetv.vip/id/play/hxbo2n9ddthgr29');
 const invalid=await getWeTVExplore('anime&evil','free','id',async()=>response(html),FakeHTMLRewriter);assert.equal(invalid.error,'invalid_filter');
 const fallback=await getWeTVExplore('movies','free','id',async()=>response(html),FakeHTMLRewriter);assert.equal(fallback.error,'provider_filter_unverified');
});
test('WeTV explore represents an official empty category without fabricating titles',async()=>{
 const html='<a class="selected" dt-params="mod_id=mod_filter" href="/en/explorar?pay_status=1&first_category=106">Children</a><a class="selected" dt-params="mod_id=mod_filter" href="/en/explorar?pay_status=1&first_category=106">VIP</a>';
 const result=await getWeTVExplore('children','vip','en',async()=>response(html),FakeHTMLRewriter);
 assert.equal(result.error,undefined);assert.deepEqual(result.items,[]);
});
test('WeTV resolves a validated referenced ordered video list beyond the first 50',async()=>{
 const id='19q8yj9d3bzqfqk';const ids=Array.from({length:173},(_,i)=>'v'+String(i+1).padStart(10,'0'));ids[172]='r4103w6gsqk';
 const state={cid:id,album:{id,video_ids_country:'$bc',episode_updated_country:'173'},episodes:ids.slice(0,50).map((id,i)=>({id,episode:String(i+1)}))};
 const chunk=ids.join(',');const script=x=>'<script>self.__next_f.push('+JSON.stringify([1,x])+')</script>';
 const html=script('bc:T'+Buffer.byteLength(chunk).toString(16)+',')+script(chunk)+script('aa:'+JSON.stringify(['$','$x',null,state]));
 const result=await getWeTVDetail('/id/play/'+id,async()=>response(html),FakeHTMLRewriter);
 assert.equal(result.episodes.length,173);assert.equal(result.episodes[172].originalId,'r4103w6gsqk');assert.equal(result.episodes[172].locked,null);
 const invalid=await getWeTVDetail('/id/play/'+id,async()=>response(html.replace('bc:T','bd:T')),FakeHTMLRewriter);assert.equal(invalid.episodes.length,50);
});

test('WeTV source pages preserve channel and verified pagination',async()=>{
 const filter=(key,value)=>({key,options:[{value,selected:true}]});
 const data={filters:[filter('first_category','3'),filter('pay_status','0'),filter('sort','2')],items:[{id:'19q8yj9d3bzqfqk',title:'Pemberontak Abadi',href:'/album/19q8yj9d3bzqfqk',imageUrl:'https://vcover-vt-pic.wetvinfo.com/a.jpg'}],pageCtx:'from=60&size=30',hasNextPage:true};
 let request='';const fetcher=async(url,options)=>{request=url;assert.equal(options.headers.Cookie,'wetv_lang=id');return Response.json(data)};
 const result=await getWeTVExplorePage('anime','all','id',30,fetcher);
 assert.equal(result.items[0].originalId,'19q8yj9d3bzqfqk');assert.equal(result.hasNextPage,true);assert.match(request,/first_category=3/);assert.match(request,/from%3D30/);
 data.filters[0].options[0].value='1';assert.equal((await getWeTVExplorePage('anime','all','id',30,fetcher)).error,'provider_filter_unverified');
 data.filters[0].options[0].value='3';data.pageCtx='from=30&size=30';assert.equal((await getWeTVExplorePage('anime','all','id',30,fetcher)).error,'provider_pagination_unverified');
 assert.equal((await getWeTVExplorePage('anime','all','id',31,fetcher)).error,'invalid_filter');
});
test('WeTV resolves text references following another flight record and supports more than 500 episodes',async()=>{
 const id='mun1x5gdwe30r9q',ids=Array.from({length:647},(_,i)=>'v'+String(i+1).padStart(10,'0'));
 const state={cid:id,album:{id,video_ids_country:'$bc',episode_updated_country:'647'},episodes:ids.slice(0,50).map((id,i)=>({id,episode:String(i+1)}))};
 const chunk=ids.join(','),script=x=>'<script>self.__next_f.push('+JSON.stringify([1,x])+')</script>';
 const html=script('3:[]\nbc:T'+Buffer.byteLength(chunk).toString(16)+',')+script(chunk)+script('aa:'+JSON.stringify(['$','$x',null,state]));
 const result=await getWeTVDetail('/id/play/'+id,async()=>response(html),FakeHTMLRewriter);
 assert.equal(result.episodes.length,647);assert.equal(result.episodes[646].number,647);assert.equal(result.episodesComplete,true);
});
test('WeTV uses official paginated episodes when ordered metadata also includes trailers',async()=>{
 const id='wu7vz4vgfi8ugan',ids=Array.from({length:120},(_,i)=>'v'+String(i+1).padStart(10,'0'));
 const ep=(id,i)=>({id,episode:String(i+1),title:'EP'+(i+1),cover_list:['wu7vz4vgfi8ugan']});
 const state={cid:id,album:{id,video_ids_country:'not aligned',episode_updated_country:'120'},episodes:ids.slice(0,50).map(ep)};
 const script='<script>self.__next_f.push('+JSON.stringify([1,'aa:'+JSON.stringify(['$','$x',null,state])])+')</script>';
 const data=ids.map(ep).concat([{id:'trailer0001',episode:'99',title:'Trailer EP99',cover_list:[id]}]);
 const fetcher=async url=>{const u=new URL(url);if(u.pathname!='/api/getVideoInfoListByCid')return response(script);const page=Number(u.searchParams.get('page'));return Response.json({retCode:0,data:{page,total:data.length,hasNext:page*50<data.length,data:data.slice((page-1)*50,page*50)}})};
 const result=await getWeTVDetail('/id/play/'+id,fetcher,FakeHTMLRewriter);
 assert.equal(result.episodes.length,120);assert.equal(result.episodes.at(-1).number,120);assert.equal(result.episodesComplete,true);
 const partial=await getWeTVDetail('/id/play/'+id,async url=>new URL(url).pathname.startsWith('/api/')?new Response(null,{status:503}):response(script),FakeHTMLRewriter);
 assert.equal(partial.episodes.length,50);assert.equal(partial.episodesComplete,false);
});
