import { test } from 'node:test';
import assert from 'node:assert/strict';
import { contentKey, normalizeTitle, distinctTitles } from '../provider-model.mjs';
test('same title and same ID from different providers stay separate', () => {
  const a = normalizeTitle('netshort', {originalId:'123', title:'A Shared Title'});
  const b = normalizeTitle('reelshort', {originalId:'123', title:'A Shared Title'});
  const c = normalizeTitle('wetv', {originalId:'123', title:'A Shared Title'});
  assert.notEqual(a.key, b.key);
  assert.notEqual(a.key, c.key);
  assert.notEqual(b.key, c.key);
  assert.equal(distinctTitles([a,b,c,a]).length, 3);
});
test('same title with different IDs from one provider stays separate', () => {
  const a = normalizeTitle('netshort', {originalId:'1', title:'Same'});
  const b = normalizeTitle('netshort', {originalId:'2', title:'Same'});
  assert.equal(distinctTitles([a,b]).length, 2);
});
test('unknown providers and empty IDs fail', () => {
  assert.throws(() => contentKey('other','123'));
  assert.throws(() => contentKey('netshort',''));
});
