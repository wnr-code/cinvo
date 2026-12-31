import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {CLIENT_EVENTS, reportDefinition} from '../report-catalog.mjs';
test('Android and server report allowlists stay synchronized',()=>{
 const src=readFileSync(new URL('../../android/app/src/main/java/id/zevo/cinvo/Diagnostics.kt',import.meta.url),'utf8');
 const allowed=src.match(/internal val allowed = setOf\(([^\n]+)\)/)?.[1];assert.ok(allowed);
 const android=[...allowed.matchAll(/"(android_[a-z_]+)"/g)].map(m=>m[1]).sort();
 assert.deepEqual([...CLIENT_EVENTS].sort(),android);
 for(const event of CLIENT_EVENTS)assert.ok(reportDefinition(event));
});
test('backend reports accept only known provider and operation combinations',()=>{
 for(const provider of ['wetv','shortmax','flickreels','reelshort','moboreels','sereal','netshort'])for(const op of ['catalog','detail','playback'])assert.ok(reportDefinition(`provider_${provider}_${op}_failure`));
 assert.equal(reportDefinition('provider_untrusted_catalog_failure'),null);
 assert.equal(reportDefinition('provider_wetv_secrets_failure'),null);
});
