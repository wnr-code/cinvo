import {test} from 'node:test';
import assert from 'node:assert/strict';
import {archiveCatalog} from '../archive-catalog.mjs';
test('film is clearly attributed and separate from NetShort',()=>{
 assert.equal(archiveCatalog.provider,'internet_archive');const a=archiveCatalog.items[0];
 assert.equal(a.provider,'internet_archive');assert.equal(a.category,'film');assert.equal(a.country,'China');
 assert.equal(new URL(a.playbackUrl).hostname,'archive.org');assert.match(a.credit,/1934/);
});
