import {test} from 'node:test';import assert from 'node:assert/strict';import {webcrypto} from 'node:crypto';
import {coinAccount,createCoinOrder,processCoinPaid} from '../coin.mjs';
globalThis.crypto ||= webcrypto;
const id='12345678-1234-4234-8234-123456789abc',pid='pay_123456',oid='ord_123456';
function environment(triggerChanges=1){
 const orders=new Map(),events=new Map();let balance=0;
 const db={prepare(sql){let a=[];return {sql,bind(...v){a=v;return this},args(){return a},async first(){if(sql.startsWith('INSERT INTO cinvo_feature_limits'))return {count:1};if(sql.includes('FROM cinvo_account_sessions'))return {account_key:'acct',display_name:'A',expires_at:Math.floor(Date.now()/1000)+300};if(sql.startsWith('SELECT * FROM cinvo_coin_orders'))return orders.get(a[0])||null;if(sql.startsWith('SELECT COALESCE'))return {balance,coin_crown:balance>0?1:0};throw Error('unexpected '+sql)},async run(){if(sql.startsWith('INSERT OR IGNORE INTO cinvo_coin_orders')){if(!orders.has(a[0]))orders.set(a[0],{order_key:a[0],account_key:a[1],package_code:a[2],amount:a[3],coins:a[4],created_at:a[5],status:'CREATING',payment_id:null,provider_order_id:null});return {success:true,meta:{changes:1}}}if(sql.startsWith('UPDATE cinvo_coin_orders SET payment_id=COALESCE')){const r=orders.get(a[3]);if(!r||(r.payment_id&&r.payment_id!==a[4])||(r.provider_order_id&&r.provider_order_id!==a[5]))return {success:true,meta:{changes:0}};r.payment_id||=a[0];r.provider_order_id||=a[1];if(r.status!=='PAID')r.status='PENDING';return {success:true,meta:{changes:1}}}throw Error('unexpected '+sql)}}},async batch(stmts){const a=stmts[0].args(),u=stmts[1].args(),r=orders.get(a[1]);if(r&&r.amount===a[4]&&(!r.payment_id||r.payment_id===a[2])&&(!r.provider_order_id||r.provider_order_id===a[3])&&!events.has(a[0]))events.set(a[0],{key:a[1],payment:a[2],order:a[3],amount:a[4]});const e=events.get(u[8]);if(!r||!e||e.key!==u[9]||e.payment!==u[10]||e.order!==u[11]||e.amount!==u[12])return [{success:true},{success:true,meta:{changes:0}}];if(r.status!=='PAID')balance+=r.coins;r.status='PAID';r.payment_id=u[0];r.provider_order_id=u[1];return [{success:true},{success:true,meta:{changes:triggerChanges}}]}};
 return {env:{CINVO_COIN_ENABLED:'true',CINVO_COIN_BETA_MODE:'true',CINVO_COIN_BETA_ACCOUNT:'acct',CINVO_RATINGS_DB:db,RATING_GOOGLE_WEB_CLIENT_ID:'123-abc.apps.googleusercontent.com',RATING_HMAC_KEY:'x'.repeat(40),CGS_APP_API_KEY:'test'},orders,events,get balance(){return balance}};
}
const request=(body)=>new Request('https://cinvo.zevo.biz.id/api/v1/coin/orders',{method:'POST',headers:{authorization:'Bearer '+'a'.repeat(43),'content-type':'application/json'},body:JSON.stringify(body)});
const event=(fields={})=>({id:'evt-1',event:'payment.paid',data:{external_reference:'coin-'+id,payment_id:pid,order_id:oid,amount:10000,currency:'IDR',status:'PAID',...fields}});
const providerCalls=[];
const provider=async(url,opts)=>{providerCalls.push(JSON.parse(opts.body));return Response.json({payment_id:pid,order_id:oid,amount:10000,requested_amount:10000,currency:'IDR',checkout_url:'https://pay.zevo.biz.id/checkout/1234567890abcdef',payment_instructions:{qr_string:'0002010102122668001234567890'}})};
test('feature is unavailable by default',async()=>{assert.equal((await coinAccount(new Request('https://x'),{})).status,503);assert.equal((await createCoinOrder(request({id,package:'mini'}),{},provider)).status,503);assert.equal(await processCoinPaid(event(),{}),false);assert.equal(await processCoinPaid(event({external_reference:id}),{}),null)});
test('creation uses only server price and distinct Coin reference, idempotent and owned',async()=>{const x=environment();providerCalls.length=0;let r=await createCoinOrder(request({id,package:'mini',amount:1}),x.env,provider);assert.equal(r.status,400);r=await createCoinOrder(request({id,package:'mini'}),x.env,provider);assert.equal(r.status,200);assert.equal(providerCalls[0].amount,10000);assert.equal(providerCalls[0].external_reference,'coin-'+id);r=await createCoinOrder(request({id,package:'basic'}),x.env,provider);assert.equal(r.status,409)});
test('signed event reconciliation requires matching order and credits exactly once',async()=>{const x=environment();await createCoinOrder(request({id,package:'mini'}),x.env,provider);assert.equal(await processCoinPaid(event({external_reference:id}),x.env),null);assert.equal(await processCoinPaid(event({amount:1}),x.env),false);assert.equal(await processCoinPaid(event({currency:'USD'}),x.env),false);assert.equal(x.balance,0);assert.equal(await processCoinPaid(event(),x.env),true);assert.equal(await processCoinPaid(event(),x.env),true);assert.equal(x.balance,50);assert.equal(x.events.size,1)});
test('rounding is never accepted implicitly',async()=>{const x=environment();const bad=async()=>Response.json({error:{code:'amount_requires_rounding'}},{status:400});assert.equal((await createCoinOrder(request({id,package:'mini'}),x.env,bad)).status,409);assert.equal(x.balance,0)});

test('pausing new sales does not strand a paid order',async()=>{const x=environment();await createCoinOrder(request({id,package:'mini'}),x.env,provider);x.env.CINVO_COIN_ENABLED='false';assert.equal(await processCoinPaid(event(),x.env),true);assert.equal(x.balance,50)});
test('history is private to authenticated account and excludes internal identifiers',async()=>{
 const {coinHistory}=await import('../coin.mjs');let query='';const db={prepare(sql){query=sql;return {bind(){return this},async first(){return {account_key:'acct',display_name:'A',expires_at:9999999999}},async all(){return {results:[{kind:'topup',delta:50,created_at:123,entry_key:'private',account_key:'private'}]}}}}};
 const env={CINVO_COIN_ENABLED:'true',CINVO_RATINGS_DB:db,RATING_GOOGLE_WEB_CLIENT_ID:'123-abc.apps.googleusercontent.com',RATING_HMAC_KEY:'x'.repeat(40)};const req=new Request('https://cinvo.zevo.biz.id/api/v1/coin/history',{headers:{authorization:'Bearer '+'a'.repeat(43)}});const r=await coinHistory(req,env);assert.deepEqual(await r.json(),{entries:[{kind:'topup',delta:50,createdAt:123}]});assert.match(query,/WHERE account_key=\?/);
});
test('authenticated Zevo status reconciles one credit even when callback arrives later',async()=>{
 const {coinOrderStatus}=await import('../coin.mjs');const x=environment();await createCoinOrder(request({id,package:'mini'}),x.env,provider);
 const statusReq=new Request('https://cinvo.zevo.biz.id/api/v1/coin/orders/status?id='+id,{headers:{authorization:'Bearer '+'a'.repeat(43)}});
 const get=async(url,opts)=>{assert.match(url,/\/payments\/pay_123456$/);assert.equal(opts.headers.Authorization,'Bearer test');return Response.json({payment_id:pid,order_id:oid,amount:10000,requested_amount:10000,currency:'IDR',status:'PAID'})};
 const r=await coinOrderStatus(statusReq,x.env,get);assert.equal((await r.json()).status,'PAID');assert.equal(x.balance,50);
 assert.equal(await processCoinPaid(event(),x.env),true);assert.equal(x.balance,50);
});
test('mismatched or unreachable provider never credits Coin',async()=>{
 const {coinOrderStatus}=await import('../coin.mjs');const x=environment();await createCoinOrder(request({id,package:'mini'}),x.env,provider);
 const req=()=>new Request('https://cinvo.zevo.biz.id/api/v1/coin/orders/status?id='+id,{headers:{authorization:'Bearer '+'a'.repeat(43)}});
 const bad=async()=>Response.json({payment_id:pid,order_id:oid,amount:1,requested_amount:10000,currency:'IDR',status:'PAID'});
 let data=await (await coinOrderStatus(req(),x.env,bad)).json();assert.equal(data.status,'PENDING');assert.equal(data.verification,'unavailable');assert.equal(x.balance,0);
 data=await (await coinOrderStatus(req(),x.env,async()=>{throw Error('offline')})).json();assert.equal(data.status,'PENDING');assert.equal(data.verification,'unavailable');assert.equal(x.balance,0);
});
test('order recovery lists only owned orders and does not expose provider payment IDs',async()=>{
 const {listCoinOrders}=await import('../coin.mjs');let query='';const db={prepare(sql){query=sql;return {bind(){return this},async first(){return {account_key:'acct',display_name:'A',expires_at:9999999999}},async all(){return {results:[{order_key:id,package_code:'mini',status:'PENDING',amount:10000,coins:50,created_at:1,updated_at:2,payment_id:'private'}]}}}}};
 const env={CINVO_WALLET_READ_ENABLED:'true',CINVO_RATINGS_DB:db,RATING_GOOGLE_WEB_CLIENT_ID:'123-abc.apps.googleusercontent.com',RATING_HMAC_KEY:'x'.repeat(40)};const req=new Request('https://cinvo.zevo.biz.id/api/v1/coin/orders',{headers:{authorization:'Bearer '+'a'.repeat(43)}});const r=await listCoinOrders(req,env);const body=await r.json();assert.equal(body.orders[0].id,id);assert.equal(body.orders[0].payment_id,undefined);assert.match(query,/WHERE account_key=\?/);
});
test('Coin creation and reconciliation prefer the validated replacement API key',async()=>{
 const {coinOrderStatus}=await import('../coin.mjs');const x=environment();x.env.CGS_APP_API_KEY_NEXT='next-test';
 const create=async(url,opts)=>{assert.equal(opts.headers.Authorization,'Bearer next-test');return provider(url,opts)};
 assert.equal((await createCoinOrder(request({id,package:'mini'}),x.env,create)).status,200);
 const req=new Request('https://cinvo.zevo.biz.id/api/v1/coin/orders/status?id='+id,{headers:{authorization:'Bearer '+'a'.repeat(43)}});
 const get=async(url,opts)=>{assert.equal(opts.headers.Authorization,'Bearer next-test');return Response.json({payment_id:pid,order_id:oid,amount:10000,requested_amount:10000,currency:'IDR',status:'PENDING'})};
 assert.equal((await (await coinOrderStatus(req,x.env,get)).json()).status,'PENDING');assert.equal(x.balance,0);
});


test('D1 trigger change count still acknowledges a single verified credit',async()=>{
 const x=environment(2);await createCoinOrder(request({id,package:'mini'}),x.env,provider);
 assert.equal(await processCoinPaid(event(),x.env),true);assert.equal(await processCoinPaid(event(),x.env),true);
 assert.equal(x.balance,50);assert.equal(x.events.size,1);
});


test('restricted Coin beta refuses all buyers unless the authenticated account is explicitly allowed',async()=>{
 const x=environment();delete x.env.CINVO_COIN_BETA_MODE;delete x.env.CINVO_COIN_BETA_ACCOUNT;let calls=0;const fetcher=async(...args)=>{calls++;return provider(...args)};
 const wallet=()=>new Request('https://cinvo.zevo.biz.id/api/v1/coin/account',{headers:{authorization:'Bearer '+'a'.repeat(43)}});
 assert.equal((await (await coinAccount(wallet(),x.env)).json()).salesAvailable,false);
 assert.equal((await createCoinOrder(request({id,package:'mini'}),x.env,fetcher)).status,503);assert.equal(calls,0);
 x.env.CINVO_COIN_BETA_MODE='true';x.env.CINVO_COIN_BETA_ACCOUNT='other';assert.equal((await createCoinOrder(request({id,package:'mini'}),x.env,fetcher)).status,503);assert.equal(calls,0);
 x.env.CINVO_COIN_BETA_ACCOUNT='acct';assert.equal((await (await coinAccount(wallet(),x.env)).json()).salesAvailable,true);
 assert.equal((await createCoinOrder(request({id,package:'mini'}),x.env,fetcher)).status,200);assert.equal(calls,1);
});


test('wallet crown derives from the account top-up ledger, not from payment selection',async()=>{
 const x=environment();const wallet=()=>new Request('https://cinvo.zevo.biz.id/api/v1/coin/account',{headers:{authorization:'Bearer '+'a'.repeat(43)}});
 assert.equal((await (await coinAccount(wallet(),x.env)).json()).coinCrown,false);
 await createCoinOrder(request({id,package:'mini'}),x.env,provider);
 assert.equal((await (await coinAccount(wallet(),x.env)).json()).coinCrown,false);
 assert.equal(await processCoinPaid(event(),x.env),true);
 assert.equal((await (await coinAccount(wallet(),x.env)).json()).coinCrown,true);
});


test('restricted trial pack charges Rp2000 and credits exactly 10 Coin once',async()=>{
 const x=environment(); const trialProvider=async(u,o)=>{assert.equal(JSON.parse(o.body).amount,2000);return Response.json({payment_id:pid,order_id:oid,amount:2000,requested_amount:2000,currency:'IDR',checkout_url:'https://pay.zevo.biz.id/checkout/1234567890abcdef',payment_instructions:{qr_string:'0002010102122668001234567890'}})};
 assert.equal((await createCoinOrder(request({id,package:'test'}),x.env,trialProvider)).status,200);
 assert.equal(await processCoinPaid(event({amount:2000}),x.env),true);assert.equal(await processCoinPaid(event({amount:2000}),x.env),true);assert.equal(x.balance,10);
});

test('checkout shows provider QR amount and expiry without inventing fees',async()=>{
 const x=environment(); const create=async()=>Response.json({payment_id:pid,order_id:oid,amount:2000,requested_amount:2000,currency:'IDR',checkout_url:'https://pay.zevo.biz.id/checkout/1234567890abcdef',expires_at:'2027-01-01T12:30:00.000Z',payment_instructions:{qr_string:'0002010102122668001234567890',qr_amount:2117}});
 const r=await createCoinOrder(request({id,package:'test'}),x.env,create);const b=await r.json();assert.equal(b.amount,2000);assert.equal(b.qrAmount,2117);assert.equal(b.expiresAt,'2027-01-01T12:30:00.000Z');
});
test('public sales flag permits regular packages only; discounted beta stays private',async()=>{
 const x=environment();x.env.CINVO_COIN_BETA_ACCOUNT='other';x.env.CINVO_COIN_PUBLIC_SALES_ENABLED='true';let calls=0;const fetcher=async(...a)=>{calls++;return provider(...a)};
 const wallet=()=>new Request('https://cinvo.zevo.biz.id/api/v1/coin/account',{headers:{authorization:'Bearer '+'a'.repeat(43)}});
 const info=await (await coinAccount(wallet(),x.env)).json();assert.equal(info.salesAvailable,true);assert.deepEqual(info.packages.map(p=>p.id),['mini','basic','plus']);
 assert.equal((await createCoinOrder(request({id,package:'test'}),x.env,fetcher)).status,503);assert.equal(calls,0);
 assert.equal((await createCoinOrder(request({id,package:'mini'}),x.env,fetcher)).status,200);assert.equal(calls,1);
 x.env.CINVO_COIN_BETA_ACCOUNT='acct';const beta=await (await coinAccount(wallet(),x.env)).json();assert.deepEqual(beta.packages.map(p=>p.id),['test','mini','basic','plus']);
});
