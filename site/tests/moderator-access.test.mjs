import {test} from 'node:test';import assert from 'node:assert/strict';import {webcrypto} from 'node:crypto';import {createModeratorHandler} from '../moderator-access.mjs';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const secret='s'.repeat(40);const request=(method='GET')=>new Request('https://cinvo.example/api/v1/moderator/comments',{method,...(method==='POST'?{body:JSON.stringify({id:'12345678-1234-4234-8234-123456789abc',action:'visible'}),headers:{'Content-Type':'application/json'}}:{})});
function env(enabled=1,audit=true){let logs=[];return {CINVO_MODERATOR_ENABLED:'true',CINVO_MODERATION_TOKEN:secret,CINVO_RATINGS_DB:{prepare(sql){return {bind(...args){return {first:async()=>enabled===null?null:{enabled},run:async()=>{logs.push({sql,args});return {success:audit}}}}}}},logs}}
const session=async()=>({accountKey:'owner'});
test('disabled, unsigned, and non-moderators never invoke privileged handlers',async()=>{
 let calls=0;const admin=async()=>{calls++;return new Response('bad')};const yes=createModeratorHandler({session,comments:admin});
 assert.equal((await yes(request(),{},'comments')).status,503);
 assert.equal((await createModeratorHandler({session:async()=>null,comments:admin})(request(),env(),'comments')).status,401);
 assert.equal((await yes(request(),env(0),'comments')).status,403);assert.equal((await yes(request(),env(null),'comments')).status,403);assert.equal(calls,0);
});
test('owner status and scoped comment request audit without exposing admin token',async()=>{
 let calls=0;const e=env(),h=createModeratorHandler({session,comments:async r=>{calls++;assert.equal(r.headers.get('Authorization'),'Bearer '+secret);return Response.json({ok:true})}});
 assert.deepEqual(await (await h(request(),e,'status')).json(),{moderator:true});
 let r=await h(request('POST'),e,'comments');assert.equal(r.status,200);assert.deepEqual(await r.json(),{ok:true});assert.equal(calls,1);assert.equal(e.logs.length,1);assert.equal(e.logs[0].args[1],'owner');assert.equal(e.logs[0].args[2],'comments');
});
test('audit failure blocks mutation and preview is read only',async()=>{
 let calls=0;const handler=async()=>{calls++;return new Response('ok')};const h=createModeratorHandler({session,comments:handler,avatars:handler});
 assert.equal((await h(request('POST'),env(1,false),'comments')).status,503);assert.equal(calls,0);
 assert.equal((await h(request('POST'),env(),'avatar-preview')).status,405);assert.equal(calls,0);
 assert.equal((await h(request(),env(),'avatar-preview')).status,200);assert.equal(calls,1);
});
