import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const source=fs.readFileSync(new URL('../app/src/main/java/id/zevo/cinvo/MainActivity.kt',import.meta.url),'utf8');
test('WeTV hides only the identified app-promotion link, not VIP access or player controls',()=>{
 const match=source.match(/const css = '([^']*cinvo[^']*|[^']*msite_vip_play_only[^']*)';/);
 assert.ok(match);
 const css=match[1];
 assert.match(css,/\.wetv-m-play > a\.play-toapp\[dt-params\*="mod_id=open_app"\]\[href\*="af_channel=msite_vip_play_only"\]\{display:none!important;visibility:hidden!important\}/);
 assert.doesNotMatch(css,/\.vip\s*\{|\[class\*=["']?vip|#player-wrapper\s*\{/i);
});
