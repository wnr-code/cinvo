import {test} from 'node:test';import assert from 'node:assert/strict';import {readFile} from 'node:fs/promises';import vm from 'node:vm';
const html=await readFile(new URL('../donation.html',import.meta.url),'utf8');
const start=html.lastIndexOf("(()=>{'use strict';"),end=html.indexOf('</script>',start);const script=html.slice(start,end);
async function page({signedIn=true,donorAvailable=false,initial=null,autoStatus="PENDING"}={}){
 const elements=new Map(),posts=[],storage=new Map(),timers=new Map(),autoCalls=[];let timerId=0,now=1000000;class FakeDate extends Date {static now(){return now}}if(initial)storage.set('cinvoDonation',JSON.stringify(initial));
 class Element {constructor(){this.hidden=false;this.disabled=false;this.checked=false;this.value='';this.textContent='';this.listeners={};this.classList={add(){}}}addEventListener(n,f){this.listeners[n]=f}replaceChildren(){}focus(){}append(){}remove(){}}
 const get=id=>{if(!elements.has(id))elements.set(id,new Element());return elements.get(id)};
 get('ranking-choice').hidden=true;const doc={body:new Element(),documentElement:new Element(),getElementById:get,querySelector:get,createElement:()=>new Element()};
 const fetcher=async(url,init)=>{if(String(url).startsWith('/api/donasi/auto-status?')){autoCalls.push(String(url));return Response.json({status:autoStatus})}if(url==='/api/donasi/akun')return Response.json(signedIn?{signedIn:true,displayName:'Nama <public>',donorBenefitAvailable:donorAvailable}:{signedIn:false});if(url==='/api/donasi/metode')return Response.json({methods:[{id:'midtrans-qris',min_amount:1000,max_amount:10000000}]});if(url==='/api/donasi/buat'){posts.push(JSON.parse(init.body));return Response.json({status:'CREATING'},{status:202})}throw Error('unexpected fetch '+url)};
 const ctx={Date:FakeDate,URLSearchParams,location:{search:''},document:doc,window:{confirm:()=>true},localStorage:{getItem:k=>storage.get(k)||null,setItem:(k,v)=>storage.set(k,v),removeItem:k=>storage.delete(k)},fetch:fetcher,crypto:{randomUUID:()=> '12345678-1234-4234-8234-123456789abc'},setTimeout:(fn,ms)=>{const id=++timerId;timers.set(id,{fn,ms});return id},clearTimeout:id=>timers.delete(id),console};vm.runInNewContext(script,ctx);await new Promise(r=>setImmediate(r));await new Promise(r=>setImmediate(r));return {get,posts,storage,autoCalls,setStatus:value=>{autoStatus=value},advance:ms=>{now+=ms},runTimer:async()=>{const [id,timer]=timers.entries().next().value;timers.delete(id);await timer.fn();await new Promise(r=>setImmediate(r))}};
}
test('anonymous is default and public ranking requires explicit opt-in',async()=>{
 const p=await page();assert.equal(p.get('ranking-choice').hidden,false);assert.equal(p.get('ranking-opt-in').checked,false);assert.match(p.get('ranking-notice').textContent,/Nama <public>/);assert.match(p.get('ranking-notice').textContent,/hanya masuk ranking jika waktu pembayarannya dapat dipastikan/);
 p.get('amount').value='15000';await p.get('create').listeners.click();assert.equal(p.posts.length,1);assert.equal('showRanking' in p.posts[0],false);
 assert.equal(p.get('ranking-opt-in').disabled,true);
});
test('opted-in attempt remains linked across retries and cannot be changed',async()=>{
 const p=await page();p.get('ranking-opt-in').checked=true;p.get('amount').value='15000';await p.get('create').listeners.click();await p.get('create').listeners.click();
 assert.equal(p.posts.length,2);assert.equal(p.posts[0].showRanking,true);assert.equal(p.posts[1].showRanking,true);assert.equal(p.posts[0].attemptId,p.posts[1].attemptId);assert.equal(p.get('ranking-opt-in').disabled,true);
});
test('new donation resets opt-in; signed-out user is not silently ranked',async()=>{
 const p=await page();p.get('ranking-opt-in').checked=true;p.get('amount').value='15000';await p.get('create').listeners.click();p.get('new').listeners.click();assert.equal(p.get('ranking-opt-in').checked,false);
 const guest=await page({signedIn:false});assert.equal(guest.get('ranking-choice').hidden,true);guest.get('amount').value='15000';await guest.get('create').listeners.click();assert.equal('showRanking' in guest.posts[0],false);
});
test('expired session on ranked pending donation is disclosed',async()=>{
 const p=await page({signedIn:false,initial:{id:'12345678-1234-4234-8234-123456789abc',amount:15000,method:'midtrans-qris',showRanking:true}});
 assert.equal(p.get('ranking-choice').hidden,false);assert.equal(p.get('ranking-opt-in').checked,true);assert.equal(p.get('ranking-opt-in').disabled,true);assert.match(p.get('ranking-notice').textContent,/Masuk kembali/);
});

test('private donor benefit is opt-in and remains separate from public ranking across retries',async()=>{
 const p=await page({donorAvailable:true});assert.equal(p.get('donor-choice').hidden,false);assert.equal(p.get('donor-opt-in').checked,false);
 p.get('donor-opt-in').checked=true;p.get('amount').value='15000';await p.get('create').listeners.click();await p.get('create').listeners.click();
 assert.equal(p.posts.length,2);assert.equal(p.posts[0].linkDonor,true);assert.equal(p.posts[1].linkDonor,true);assert.equal(p.posts[0].showRanking,undefined);assert.equal(p.get('donor-opt-in').disabled,true);
});


test('automatic checks show success only after server confirms PAID',async()=>{
 const previous={id:'12345678-1234-4234-8234-123456789abc',amount:15000,method:'midtrans-qris'};
 const paid=await page({initial:previous,autoStatus:'PAID'});await paid.runTimer();
 assert.equal(paid.autoCalls.length,1);assert.match(paid.get('message').textContent,/terverifikasi/);assert.equal(paid.get('qr-box').hidden,true);
 const pending=await page({initial:previous,autoStatus:'PENDING'});await pending.runTimer();
 assert.equal(pending.autoCalls.length,1);assert.doesNotMatch(pending.get('message').textContent,/terverifikasi/);
});


test('automatic status continues checking after expiry so a late confirmed payment is not missed',async()=>{
 const p=await page({initial:{id:'12345678-1234-4234-8234-123456789abc',amount:15000,method:'midtrans-qris'},autoStatus:'EXPIRED'});
 await p.runTimer();assert.match(p.get('message').textContent,/EXPIRED/);p.setStatus('PAID');p.advance(60000);await p.runTimer();
 assert.equal(p.autoCalls.length,2);assert.match(p.get('message').textContent,/terverifikasi/);
});
