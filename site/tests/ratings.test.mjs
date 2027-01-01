import test from 'node:test';import assert from 'node:assert/strict';import {webcrypto} from 'node:crypto';import {createRatingsHandler} from '../ratings.mjs';
globalThis.crypto ||= webcrypto;
const store=new Map();let sample;
const db={prepare(sql){let vals=[];return {bind(...a){vals=a;return this},async first(){if(sql.startsWith('SELECT COUNT'))return {count:store.size,total:[...store.values()].reduce((a,b)=>a+b.stars,0)};return store.get(vals[0])||null},async all(){const counts={};for(const x of store.values())for(const c of JSON.parse(x.choices))counts[c]=(counts[c]||0)+1;return {results:Object.entries(counts).map(([choice,count])=>({choice,count}))}},async run(){if(sql.startsWith('DELETE'))store.delete(vals[0]);else {sample=vals;store.set(vals[0],{stars:vals[1],choices:vals[2]})}return {success:true}}}}};
const env={CINVO_RATINGS_DB:db,RATING_GOOGLE_WEB_CLIENT_ID:'123456-abcdef.apps.googleusercontent.com',RATING_HMAC_KEY:'x'.repeat(40),RATING_PUBLIC:'true'};
const handler=createRatingsHandler({verify:async token=>{if(token!=='valid')throw Error();return '1234567890'}});
const req=(method,body,token='valid')=>new Request('https://cinvo.example/api/v1/ratings/me',{method,headers:{authorization:'Bearer '+token,...(body?{'content-type':'application/json'}:{})},...(body?{body:JSON.stringify(body)}:{})});
test('fail closed when auth configuration is missing',async()=>{const r=await handler(req('GET'),{},'me');assert.equal(r.status,503)});
test('one verified account can create, update, retrieve and delete a rating without storing identity or free text',async()=>{store.clear();let r=await handler(req('PUT',{stars:5,choices:['easy','smooth']}),env,'me');assert.equal(r.status,200);assert.notEqual(sample[0],'1234567890');r=await handler(req('GET'),env,'me');assert.deepEqual((await r.json()).rating,{stars:5,choices:['easy','smooth']});r=await handler(req('PUT',{stars:2,choices:['slow']}),env,'me');assert.equal(r.status,200);assert.equal(store.size,1);r=await handler(new Request('https://cinvo.example/api/v1/ratings/summary'),env,'summary');assert.deepEqual(await r.json(),{count:1,average:2,choices:[{choice:'slow',count:1}]});r=await handler(req('DELETE'),env,'me');assert.equal(r.status,200);assert.equal(store.size,0)});
test('reject forged tokens, unexpected free text, invalid stars and options',async()=>{assert.equal((await handler(req('PUT',{stars:5,choices:[]},'forged'),env,'me')).status,401);for(const body of [{stars:0,choices:[]},{stars:4,choices:['unknown']},{stars:4,choices:['easy','easy']},{stars:3,choices:[],comment:'x'}])assert.equal((await handler(req('PUT',body),env,'me')).status,400)});

test('real JWT verifier enforces signature, issuer, audience and expiration with controlled test keys',async()=>{
 const {generateKeyPairSync,sign}=await import('node:crypto');
 const {ratings}=await import('../ratings.mjs');
 const {privateKey,publicKey}=generateKeyPairSync('rsa',{modulusLength:2048});
 const jwk=publicKey.export({format:'jwk'});Object.assign(jwk,{kid:'unit-test-key',alg:'RS256',use:'sig'});
 const previous=globalThis.fetch;
 globalThis.fetch=async url=>{assert.equal(String(url),'https://www.googleapis.com/oauth2/v3/certs');return new Response(JSON.stringify({keys:[jwk]}),{headers:{'content-type':'application/json','cache-control':'public, max-age=60'}})};
 const enc=x=>Buffer.from(JSON.stringify(x)).toString('base64url');
 const now=Math.floor(Date.now()/1000);
 function jwt(overrides={},key=privateKey){const head=enc({alg:'RS256',kid:'unit-test-key',typ:'JWT'});const body=enc({iss:'https://accounts.google.com',aud:env.RATING_GOOGLE_WEB_CLIENT_ID,sub:'1234567890',iat:now,exp:now+300,...overrides});const msg=head+'.'+body;return msg+'.'+sign('RSA-SHA256',Buffer.from(msg),key).toString('base64url')}
 try {
  store.clear();let r=await ratings(req('GET',null,jwt()),env,'me');assert.equal(r.status,200);
  for(const bad of [jwt({aud:'other-client.apps.googleusercontent.com'}),jwt({iss:'https://evil.example'}),jwt({exp:now-100}),jwt({},generateKeyPairSync('rsa',{modulusLength:2048}).privateKey)]){r=await ratings(req('GET',null,bad),env,'me');assert.equal(r.status,401)}
 } finally {globalThis.fetch=previous}
});

test('summary hides all test ratings until public display is explicitly enabled',async()=>{store.clear();await handler(req('PUT',{stars:4,choices:['easy']}),env,'me');const r=await handler(new Request('https://cinvo.example/api/v1/ratings/summary'),{...env,RATING_PUBLIC:'false'},'summary');assert.deepEqual(await r.json(),{count:0,average:null,choices:[]});store.clear()});
