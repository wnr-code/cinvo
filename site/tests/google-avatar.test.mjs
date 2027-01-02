import test from 'node:test';import assert from 'node:assert/strict';import {webcrypto} from 'node:crypto';import {trustedGooglePicture,importGoogleAvatar} from '../google-avatar.mjs';
globalThis.crypto ||= webcrypto;
const png=new Uint8Array([137,80,78,71]);const webp=Uint8Array.from([82,73,70,70,14,0,0,0,87,69,66,80,86,80,56,32,2,0,0,0,0,0]);
function setup(){let saved=null,previous=false,objects=new Map(),batchCalls=0;const db={prepare(sql){return {bind(...p){return {first:async()=>sql.startsWith('SELECT EXISTS')?{present:previous?1:0,avatar_key:null}:saved,run:async()=>({success:true}),sql,p}}}},batch:async stmts=>{batchCalls++;const ins=stmts[1];saved={status:'approved',upload_id:ins.p[0]};return [{success:true},{success:true},{success:true}]}};const processor={info:async()=>({format:'image/png',width:100,height:100}),input:()=>({transform:()=>({output:async()=>({response:()=>new Response(webp,{headers:{'content-type':'image/webp'}})})})})};const store={put:async(k,v)=>objects.set(k,v),delete:async k=>objects.delete(k)};const env={CINVO_GOOGLE_AVATAR_ENABLED:'true',CINVO_PROFILE_ENABLED:'true',CINVO_AVATAR_ENABLED:'true',CINVO_RATINGS_DB:db,CINVO_AVATAR_STORE:store,CINVO_IMAGE_PROCESSOR:processor};return {env,objects,db,processor,setPrevious:()=>previous=true,get calls(){return batchCalls}}}
const url='https://lh3.googleusercontent.com/a/verified-picture';const fetchImage=async()=>new Response(png,{headers:{'content-type':'image/png'}});
test('only exact Google-hosted HTTPS URL without redirects or credentials is accepted',()=>{
 assert.equal(trustedGooglePicture(url),url);
 for(const value of ['http://lh3.googleusercontent.com/a','https://lh3.googleusercontent.com.evil.test/a','https://googleusercontent.com/a','https://user@lh3.googleusercontent.com/a','https://lh3.googleusercontent.com:444/a','https://127.0.0.1/a','https://lh3.googleusercontent.com/a#x','not a url'])assert.equal(trustedGooglePicture(value),null,value);
});
test('Google photo is re-encoded and stored under isolated prefix without disclosing the source URL',async()=>{
 const x=setup();let options;assert.equal(await importGoogleAvatar(x.env,'account','Name',url,async(u,o)=>{assert.equal(u,url);options=o;return fetchImage()}),true);assert.equal(options.redirect,'manual');assert.equal(x.calls,1);assert.equal(x.objects.size,1);assert.match([...x.objects.keys()][0],/^cinvo\/avatar\/google\//);assert.equal(JSON.stringify([...x.objects.keys()]).includes('verified-picture'),false);
});
test('previous custom or removed photo prevents automatic replacement',async()=>{const x=setup();x.setPrevious();let calls=0;assert.equal(await importGoogleAvatar(x.env,'account','Name',url,async()=>{calls++;return fetchImage()}),false);assert.equal(calls,0);assert.equal(x.objects.size,0)});
test('disabled flags, redirects, non-image bodies, oversized source and invalid dimensions do not store',async()=>{
 const x=setup();assert.equal(await importGoogleAvatar({...x.env,CINVO_GOOGLE_AVATAR_ENABLED:'false'},'account','N',url,fetchImage),false);
 assert.equal(await importGoogleAvatar(x.env,'account','N',url,async()=>new Response(null,{status:302,headers:{location:'https://evil.test/'}})),false);
 assert.equal(await importGoogleAvatar(x.env,'account','N',url,async()=>new Response('no',{headers:{'content-type':'text/html'}})),false);
 assert.equal(await importGoogleAvatar(x.env,'account','N',url,async()=>new Response(new Uint8Array(1024*1024+1),{headers:{'content-type':'image/png'}})),false);
 x.processor.info=async()=>({format:'image/png',width:100000,height:100000});assert.equal(await importGoogleAvatar(x.env,'account','N',url,fetchImage),false);assert.equal(x.objects.size,0);
});
test('uncertain database outcome never deletes a possibly committed photo',async()=>{
 const x=setup();x.db.batch=async()=>{throw Error('uncertain')};const prep=x.db.prepare;x.db.prepare=sql=>sql.startsWith('SELECT upload_id')?{bind:()=>({first:async()=>{throw Error('database unavailable')}})}:prep(sql);
 await assert.rejects(importGoogleAvatar(x.env,'account','N',url,fetchImage));assert.equal(x.objects.size,1);
});
