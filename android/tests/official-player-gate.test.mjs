import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const source=fs.readFileSync(new URL('../app/src/main/java/id/zevo/cinvo/OfficialPlayerLayout.kt',import.meta.url),'utf8');
function script(name) {
  const found=source.match(new RegExp('val '+name+' = """([\\s\\S]*?)"""'));
  assert.ok(found);
  return found[1];
}
function fixture() {
  const root={contains:()=>true,getBoundingClientRect:()=>({width:412,height:732})};
  const video={closest:()=>root,currentSrc:'blob:old',currentTime:24,readyState:4,videoWidth:720,videoHeight:1280,paused:false,error:null,ended:false};
  const context=vm.createContext({window:{},innerWidth:412,innerHeight:732,getComputedStyle:()=>({visibility:'visible',display:'block'}),document:{querySelector:()=>video,documentElement:{classList:{contains:()=>true}}}});
  return {video,context};
}
test('episode transition blocks the old video until the new source is ready',()=>{
  const {video,context}=fixture();
  assert.equal(vm.runInContext(script('readinessScript'),context),true);
  vm.runInContext(script('beginEpisodeScript'),context);
  assert.equal(vm.runInContext(script('readinessScript'),context),false);
  video.currentSrc='blob:new';video.readyState=1;
  assert.equal(vm.runInContext(script('readinessScript'),context),false);
  video.readyState=4;
  assert.equal(vm.runInContext(script('readinessScript'),context),true);
  assert.equal(context.window.__cinvoEpisodePending,null);
});
test('a media reset permits the new episode only when playing with dimensions',()=>{
  const {video,context}=fixture();
  vm.runInContext(script('beginEpisodeScript'),context);
  context.window.__cinvoEpisodePending.changed=true;
  video.videoWidth=0;
  assert.equal(vm.runInContext(script('readinessScript'),context),false);
  video.videoWidth=720;
  assert.equal(vm.runInContext(script('readinessScript'),context),true);
});
