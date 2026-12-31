import {test} from 'node:test';
import assert from 'node:assert/strict';
import {webcrypto} from 'node:crypto';
import {mkdtempSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {spawnSync} from 'node:child_process';
import {addReportAggregate,flushReportAggregates,aggregateEligible,REPORT_WINDOW_MS} from '../report-aggregate.mjs';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
function database() {
 const dir=mkdtempSync(join(tmpdir(),'cinvo-reports-')),path=join(dir,'db.sqlite');
 const run=(op,sql,params=[])=>{const script=`import sqlite3,json,sys\np,op,sql,params=json.load(sys.stdin)\nc=sqlite3.connect(p);c.row_factory=sqlite3.Row\nif op=='schema': c.executescript(sql);c.commit();print('null')\nelse:\n cur=c.execute(sql,params);row=cur.fetchone() if op=='first' else None;c.commit();print(json.dumps(dict(row) if row else None))\n`;const p=spawnSync('python3',['-c',script],{input:JSON.stringify([path,op,sql,params]),encoding:'utf8'});if(p.status!==0)throw Error(p.stderr);return JSON.parse(p.stdout)};
 run('schema',readFileSync(new URL('../report-aggregate-schema.sql',import.meta.url),'utf8'));
 return {close:()=>rmSync(dir,{recursive:true,force:true}),prepare(sql){return {bind(...params){return {run:async()=>run('run',sql,params),first:async()=>run('first',sql,params)}}}}};
}
test('aggregates accepted events, safely leases, retries and sends one summary per window',async()=>{
 const db=database(),env={DONATION_DB:db,LAPORAN_APP_KEY:'test'},base=1800000,calls=[];
 try {
  assert.ok(aggregateEligible('android_wetv_video_failure'));assert.ok(!aggregateEligible('android_caption_failure'));
  await addReportAggregate(db,'android_wetv_video_failure','login','0.3.0',base+1);
  await addReportAggregate(db,'android_wetv_video_failure','login','0.3.0',base+2);
  const fail=async(...args)=>{calls.push(args);return {sent:false}};
  assert.deepEqual(await flushReportAggregates(env,base+REPORT_WINDOW_MS-1,fail),{sent:0,failed:0});
  assert.deepEqual(await flushReportAggregates(env,base+REPORT_WINDOW_MS,fail),{sent:0,failed:1});
  assert.deepEqual(await flushReportAggregates(env,base+REPORT_WINDOW_MS+1,fail),{sent:0,failed:0});
  const ok=async(...args)=>{calls.push(args);return {sent:true}};
  assert.deepEqual(await flushReportAggregates(env,base+REPORT_WINDOW_MS+300001,ok),{sent:1,failed:0});
  assert.equal(calls[1][7].count,2);assert.equal(calls[1][7].firstAt,base+1);assert.equal(calls[1][7].lastAt,base+2);
  assert.deepEqual(await flushReportAggregates(env,base+REPORT_WINDOW_MS+300002,ok),{sent:0,failed:0});
 } finally {db.close()}
});
