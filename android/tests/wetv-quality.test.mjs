import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const source=fs.readFileSync(new URL('../app/src/main/java/id/zevo/cinvo/WeTVQuality.kt',import.meta.url),'utf8');
const match=source.match(/return """([\s\S]*?)"""\.trimIndent\(\)/);
assert.ok(match);
function setup(definition='hd',storageError=false) {
  const listeners={},saved={};
  const window={};window.top=window;
  const context=vm.createContext({window,location:{origin:'https://wetv.vip'},localStorage:{setItem:(key,value)=>{if(storageError) throw Error('blocked');saved[key]=value}},document:{addEventListener:(name,fn)=>{listeners[name]=fn}}});
  vm.runInContext(match[1].replace('$definition',definition),context);
  return {listeners,saved,window};
}
function video(width,height) {return {tagName:'VIDEO',videoWidth:width,videoHeight:height,paused:false,pause(){this.paused=true}}}
test('sets WeTV 480p preference and accepts a stream at or below 720p',()=>{
  const x=setup();assert.equal(x.saved['txp-history-definition'],'hd');
  const v=video(486,864);x.listeners.loadedmetadata({target:v});assert.equal(v.paused,false);assert.equal(x.window.__cinvoWeTVQualityBlocked,false);
  const max=video(720,1280);x.listeners.resize({target:max});assert.equal(max.paused,false);
});
test('pauses resolutions above 720p on load, resize and playback',()=>{
  for(const event of ['loadedmetadata','resize','playing']) {
    const x=setup('shd');assert.equal(x.saved['txp-history-definition'],'shd');
    const v=video(1080,1920);x.listeners[event]({target:v});assert.equal(v.paused,true);assert.equal(x.window.__cinvoWeTVQualityBlocked,true);
    const smaller=video(720,1280);x.listeners.resize({target:smaller});assert.equal(x.window.__cinvoWeTVQualityBlocked,false);
  }
});
test('marks an unavailable quality preference instead of assuming success',()=>{
  const x=setup('hd',true);assert.equal(x.window.__cinvoWeTVQualityStorageError,true);
  const v=video(486,864);x.listeners.playing({target:v});assert.equal(v.paused,true);
});
