import test from 'node:test';
import assert from 'node:assert/strict';
import { createAnchorHandler, getMoboreelsCatalog } from '../moboreels-catalog.mjs';

const dramaHref = '/drama/alphas-hidden-heir-293860322';
// Mirrors the homepage markup: a cover anchor (img + alt, no text) followed by
// a title anchor (h3 text), plus foreign links that must be ignored.
const home = (prefix='') => new Response(`<html><body><a href="/"><img src="/_nuxt/img/logo.png" alt="MoboReels"></a><a href="${prefix}/dramas">All</a><a href="${prefix}${dramaHref}" class="home-list-item-img"><img src="https://video-cdn3.cdreader.com//backend/2242721798455246007.webp?imageMogr2/thumbnail/!30p" alt="Alpha's Hidden Heir"> <!----></a><div><a href="${prefix}${dramaHref}"><h3>Alpha's Hidden Heir</h3></a></div><a href="/episode/alphas-hidden-heir-293860322-01"><img src="https://video-cdn3.cdreader.com//backend/x.webp" alt="Episode 1"></a><a href="${prefix}/drama/short-one-12"><h3>Short One</h3></a></body></html>`);
class FakeRewriter {
  constructor() { this.handlers = new Map(); }
  on(selector, handler) { this.handlers.set(selector, handler); return this; }
  transform(response) {
    const done = (async () => {
      const page = await response.text();
      const seen = [];
      const handler = this.handlers.get("a");
      const imageHandler = this.handlers.get("a img");
      const anchor = /<a\s+href="([^"]*)"[^>]*>([\s\S]*?)<\/a>/gi;
      let match;
      while ((match = anchor.exec(page))) {
        const href = match[1], inner = match[2];
        let endTag = null;
        handler.element({getAttribute:k=>k==='href'?href:null, onEndTag:fn=>{endTag=fn}});
        const img = /<img[^>]*>/i.exec(inner);
        if (img) {
          const src = /src="([^"]*)"/i.exec(img[0])?.[1] || '';
          const alt = /alt="([^"]*)"/i.exec(img[0])?.[1] || '';
          imageHandler?.element({getAttribute:k=>k==='src'?src:k==='alt'?alt:null});
        }
        handler.text({text: inner.replace(/<[^>]*>/g, '')});
        if (endTag) endTag();
        seen.push(href);
      }
      this.seen = seen;
    })();
    return {arrayBuffer: () => done.then(() => new ArrayBuffer(0))};
  }
}
test('collects titles with covers from homepage anchors and ignores foreign links', async () => {
  const result = await getMoboreelsCatalog(async () => home(), FakeRewriter, 'en');
  assert.equal(result.error, undefined);
  assert.equal(result.provider, 'moboreels');
  assert.equal(result.items.length, 1);
  assert.deepEqual(result.items[0], {
    provider:'moboreels', originalId:'293860322', title:"Alpha's Hidden Heir",
    sourceUrl:'https://www.moboreels.com'+dramaHref,
    coverUrl:'https://video-cdn3.cdreader.com//backend/2242721798455246007.webp',
  });
});
test('the Indonesian catalog is read from the /id/ homepage', async () => {
  const seen = [];
  const result = await getMoboreelsCatalog(async url => {seen.push(url); return home();}, FakeRewriter, 'id');
  assert.deepEqual(seen, ['https://www.moboreels.com/id/']);
  assert.equal(result.error, undefined);
  assert.ok(result.items[0].sourceUrl.startsWith('https://www.moboreels.com/'));
});
test('untrusted cover hosts are dropped but the title is kept', async () => {
  const page = new Response('<html><a href="/drama/a-1234567"><img src="https://evil.example/a.webp" alt="Title A"></a></html>');
  const result = await getMoboreelsCatalog(async () => page, FakeRewriter, 'en');
  assert.equal(result.items.length, 1);
  assert.equal('coverUrl' in result.items[0], false);
});
test('fails closed for redirects, upstream errors and empty pages', async () => {
  const redirect = await getMoboreelsCatalog(async () => new Response(null, {status:302, headers:{location:'https://example.com/'}}), FakeRewriter, 'en');
  assert.equal(redirect.error, 'provider_redirect_external');
  const unavailable = await getMoboreelsCatalog(async () => new Response('nope', {status:500}), FakeRewriter, 'en');
  assert.equal(unavailable.error, 'provider_unavailable');
  const empty = await getMoboreelsCatalog(async () => new Response('<html><a href="/dramas">All</a></html>'), FakeRewriter, 'en');
  assert.equal(empty.error, 'provider_empty_or_changed');
  const thrown = await getMoboreelsCatalog(async () => {throw Error('network')}, FakeRewriter, 'en');
  assert.equal(thrown.error, 'provider_unavailable');
});
