import {test} from 'node:test';
import assert from 'node:assert/strict';
import {webcrypto} from 'node:crypto';
import {mkdtempSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {spawnSync} from 'node:child_process';
import {addTrending,readTrending,cleanupTrending,trendingRecord,trendingList} from '../trending.mjs';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
function db(){
 const dir=mkdtempSync(join(tmpdir(),'cinvo-trending-')),path=join(dir,'db.sqlite');
 const run=(op,sql,params=[])=>{const script=`import sqlite3,json,sys\np,op,sql,params=json.load(sys.stdin)\nc=sqlite3.connect(p);c.row_factory=sqlite3.Row\nif op=='schema': c.executescript(sql);c.commit();print('null')\nelse:\n cur=c.execute(sql,params);rows=[dict(x) for x in cur.fetchall()] if op=='all' else None;c.commit();print(json.dumps({'results':rows} if op=='all' else None))\n`;const p=spawnSync('python3',['-c',script],{input:JSON.stringify([path,op,sql,params]),encoding:'utf8'});if(p.status!==0)throw Error(p.stderr);return JSON.parse(p.stdout)};
 run('schema',readFileSync(new URL('../trending-schema.sql',import.meta.url),'utf8'));
 return {close:()=>rmSync(dir,{recursive:true,force:true}),prepare(sql){return {bind(...p){return {run:async()=>run('run',sql,p),all:async()=>run('all',sql,p)}}}}};
}
test('weekly global ranking sums per series, separates providers, and drops expired buckets',async()=>{
 const d=db(),day=86400000,now=20*day;
 try {
  await addTrending(d,'wetv','abcdefghijk',now);await addTrending(d,'wetv','abcdefghijk',now-day);await addTrending(d,'wetv','abcdefghijk',now-7*day);await addTrending(d,'netshort','12345678',now);
  const x=await readTrending(d,now);assert.deepEqual(x,[{provider:'wetv',originalId:'abcdefghijk',plays:2},{provider:'netshort',originalId:'12345678',plays:1}]);
  await cleanupTrending(d,now);assert.equal((await readTrending(d,now-7*day)).length,0);
  await assert.rejects(addTrending(d,'wetv','https://unsafe.example',now));
 }finally{d.close()}
});
test('record accepts only anonymous aggregate fields and throttles repeated requests',async()=>{
 const d=db(),map=new Map(),pending=[],cache={match:async r=>map.get(r.url),put:async(r,v)=>map.set(r.url,v)},ctx={waitUntil:p=>pending.push(p)},env={DONATION_DB:d};
 const req=(body,ip='203.0.113.2')=>new Request('https://cinvo.zevo.biz.id/api/v1/trending/record',{method:'POST',headers:{'content-type':'application/json','CF-Connecting-IP':ip},body:JSON.stringify(body)});
 try {
  assert.equal((await trendingRecord(req({provider:'wetv',id:'abcdefghijk',user:'person'}),env,ctx,cache)).status,400);
  assert.equal((await trendingRecord(req({provider:'wetv',id:'abcdefghijk'}),env,ctx,cache)).status,202);
  assert.equal((await trendingRecord(req({provider:'wetv',id:'abcdefghijk'}),env,ctx,cache)).status,429);
  await Promise.all(pending);assert.ok([...map.keys()].every(k=>!k.includes('203.0.113.2')));
  const r=await trendingList(new Request('https://cinvo.zevo.biz.id/api/v1/trending'),env,ctx,cache);const body=await r.json();assert.equal(body.items[0].plays,1);assert.equal(body.items[0].provider,'wetv');assert.equal(body.items[0].originalId,'abcdefghijk');
 }finally{await Promise.all(pending);d.close()}
});
