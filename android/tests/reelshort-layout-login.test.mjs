import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const read=name=>fs.readFileSync(new URL('../app/src/main/java/id/zevo/cinvo/'+name,import.meta.url),'utf8');
test('ReelShort hides its navigation, footer and identified app promotion only',()=>{
 const code=read('OfficialPlayerLayout.kt');
 const entry=code.match(/"reelshort" -> "(.*)"\n\s+else -> ""/);
 assert.ok(entry);const css=JSON.parse('"'+entry[1]+'"');
 assert.match(css,/Nav_navContainer/);assert.match(css,/Breadcrumb/);
 assert.match(css,/Footer_footer/);assert.match(css,/sticky\.bottom-0:has\(img\[alt="reelshort-logo"\]\):has\(button\)/);
 assert.doesNotMatch(css,/(?:^|,)header(?:,|$)/);
 assert.doesNotMatch(css,/VideoPlayer_videoPlayer|\.xgplayer|input|button\s*\{/);
});
test('ReelShort account uses official URL with explicit in-app return control',()=>{
 const code=read('MainActivity.kt');
 assert.match(code,/https:\/\/www\.reelshort\.com\/id\/login\?position=3&returnPath=%2Fdashboard/);
 assert.match(code,/testTag\("reelshort-account"\)/);
 assert.match(code,/provider=="reelshort" && reelAccountMode/);
 assert.match(code,/current\.host=="www\.reelshort\.com"/);
 assert.match(code,/clearQuery\(\)\.fragment\(null\)/);
});
