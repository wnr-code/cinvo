import {test} from 'node:test';
import assert from 'node:assert/strict';
import {getWeTVCatalog,getWeTVDetail} from '../wetv-catalog.mjs';

class FakeHTMLRewriter {
  handlers=[];
  on(selector,handler) { this.handlers.push({selector,handler}); return this; }
  transform(response) {
    const handlers=this.handlers;
    return {arrayBuffer:async()=>{
      const html=await response.text();
      const attrs=raw=>Object.fromEntries([...raw.matchAll(/([\w:-]+)\s*=\s*["']([^"']*)["']/g)].map(m=>[m[1],m[2]]));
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
test('WeTV catalog only returns official series links',async()=>{
  const html='<a data-content-type="short-drama" href="/id/fullplay/nmrrmu3fs9sldn4-Liao_Zhai"><img src="https://puui.wetvinfo.com/poster.jpg">Tonton</a><a href="https://evil.test/id/fullplay/abcdefgh-Lost">Bad</a>';
  const result=await getWeTVCatalog(async()=>response(html),FakeHTMLRewriter,'id');
  assert.equal(result.provider,'wetv');
  assert.equal(result.items.length,1);
  assert.equal(result.items[0].originalId,'nmrrmu3fs9sldn4');
  assert.equal(result.items[0].sourceUrl,'https://wetv.vip/id/fullplay/nmrrmu3fs9sldn4-Liao_Zhai');
  assert.equal(result.items[0].coverUrl,'https://puui.wetvinfo.com/poster.jpg');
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

test('WeTV catalog does not classify ordinary unmarked series as short drama',async()=>{
  const html='<a href="/id/fullplay/nmrrmu3fs9sldn4-Liao_Zhai">A series</a>';
  const result=await getWeTVCatalog(async()=>response(html),FakeHTMLRewriter,'id');
  assert.equal(result.error,'provider_empty_or_changed');
});

test('WeTV catalog accepts explicitly identified short drama on current play paths',async()=>{
  const html='<a data-content-type="short-drama" href="/id/play/nmrrmu3fs9sldn4">A short drama</a>';
  const result=await getWeTVCatalog(async()=>response(html),FakeHTMLRewriter,'id');
  assert.equal(result.items[0].sourceUrl,'https://wetv.vip/id/play/nmrrmu3fs9sldn4');
});
