import test from 'node:test';
import assert from 'node:assert/strict';
import { parseNuxtPayload, payloadValue } from '../moboreels-nuxt.mjs';

// Builds a page in the exact MoboReels shape (Nuxt 2's (function(){}(args))
// IIFE style): anchor, statement body, argument literals, closing parens.
function page(params, body, args) {
  return '<html><script>window.__NUXT__=(function(' + params + '){' + body + '}(' + args + '));</script></html>';
}
test('resolves parameter mapping across string, boolean, number, Array and object arguments', () => {
  const args = String.raw`"Alpha\u0027s Heir",!0,!1,42,Array(2),{keep:"raw"}`;
  const parsed = parseNuxtPayload(page('a,b,c,d,e,f', 's.title=a;store.list=e;extra=f;', args));
  assert.equal(parsed.error, undefined);
  assert.equal(parsed.values.a, "Alpha's Heir");
  assert.equal(parsed.values.b, true);
  assert.equal(parsed.values.c, false);
  assert.equal(parsed.values.d, 42);
  assert.deepEqual(parsed.values.e, {complex:true});
  assert.deepEqual(parsed.values.f, {complex:true});
  assert.ok(parsed.body.includes('s.title=a;'));
});
test('plain true/false/null/undefined literals are accepted like Nuxt minified forms', () => {
  const parsed = parseNuxtPayload(page('a,b,c,d', 'x=a;y=b;z=c;w=d;', 'true,false,null,undefined'));
  assert.deepEqual(parsed.values, {a:true,b:false,c:null,d:null});
});
test('unescapes unicode escapes exactly as the browser would', () => {
  const parsed = parseNuxtPayload(page('u', 'link=u;', String.raw`"https:\u002F\u002Foverseas-video.cdreader.com\u002Ff0.mp4?t=1"`));
  assert.equal(parsed.values.u, 'https://overseas-video.cdreader.com/f0.mp4?t=1');
});
test('a } ( inside a string argument is not mistaken for the call site', () => {
  // The first } ( candidate's argument list cannot tokenize (unexpected token),
  // so the scan continues to the real call site.
  const body = 's.a="tricky } ( yes";x=1;';
  const parsed = parseNuxtPayload(page('a,b', body, '"one","two"'));
  assert.equal(parsed.values.a, 'one');
  assert.equal(parsed.values.b, 'two');
});
test('rejects missing anchor, mismatched argument count and broken payloads', () => {
  assert.equal(parseNuxtPayload('<html>no payload</html>'), null);
  assert.equal(parseNuxtPayload(page('a,b', 'x=a;', '"only-one"')), null);
  assert.equal(parseNuxtPayload(page('a,b', 'x=a;', '"one",', null)), null);
  assert.equal(parseNuxtPayload(page('a,bad-name$', 'x=a;', '"one","two"')), null);
  assert.equal(parseNuxtPayload(page('a', 'x=a;', '"unterminated')), null);
});
test('payloadValue resolves body tokens through literals or parameters only', () => {
  const values = {a:'x', b:true, c:false};
  assert.equal(payloadValue(values, 'a'), 'x');
  assert.equal(payloadValue(values, '"plain"'), 'plain');
  assert.equal(payloadValue(values, '!0'), true);
  assert.equal(payloadValue(values, 'false'), false);
  assert.equal(payloadValue(values, '17'), 17);
  assert.equal(payloadValue(values, 'window.alert(1)'), undefined);
  assert.equal(payloadValue(values, 'missing'), undefined);
});
