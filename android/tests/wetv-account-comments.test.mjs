import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
const read=name=>fs.readFileSync(new URL('../app/src/main/java/id/zevo/cinvo/'+name,import.meta.url),'utf8');
const commentScript=read('WeTVComments.kt').match(/val documentScript = """([\s\S]*?)"""\.trimIndent\(\)/)[1];
const stateScript=read('WeTVLogin.kt').match(/val accountStateScript = """([\s\S]*?)"""\.trimIndent\(\)/)[1];
function runState(params,origin='https://wetv.vip') {
 const window={};window.top=window;
 return vm.runInNewContext(stateScript,{window,location:{origin},document:{querySelector:()=>params==null?null:{getAttribute:()=>params}}});
}
test('only explicit WeTV account state is trusted',()=>{
 assert.equal(runState('mod_id=navbar&item_idx=5&is_login=1'),'signed_in');
 assert.equal(runState('mod_id=navbar&is_login=0'),'signed_out');
 assert.equal(runState(null),'unknown');assert.equal(runState('is_login=11'),'unknown');
 assert.equal(runState('is_login=1','https://elsewhere.example'),'unknown');
});
test('flying comments default off only on the official top-level page',()=>{
 const window={};window.top=window;const store={};
 vm.runInNewContext(commentScript,{window,location:{origin:'https://wetv.vip'},localStorage:{setItem:(k,v)=>store[k]=v}});
 assert.deepEqual(store,{'tvp-user-barrageswitch':'2'});
 const other={};vm.runInNewContext(commentScript,{window,location:{origin:'https://elsewhere.example'},localStorage:{setItem:(k,v)=>other[k]=v}});assert.deepEqual(other,{});
 assert.match(read('OfficialPlayerLayout.kt'),/\[data-role=wetv-player-barrage\]/);
});

test('account state loading is not treated as signed out and cookies are persisted',()=>{
 const main=read('MainActivity.kt'), login=read('WeTVLogin.kt');
 assert.doesNotMatch(main,/else if\(status=="unknown"\).*Toast/);
 assert.match(main,/login\.open\(view\)/);
 assert.match(main,/UniversalLoginHandler\(\)/);
 assert.match(main,/login\.observe\("wetv",state\)/);
 assert.match(main,/state=="signed_in" && accountState!="signed_in"/);
 assert.match(main,/Lifecycle\.Event\.ON_STOP/);
 assert.match(login,/CookieManager\.getInstance\(\)\.flush\(\)/);
});
