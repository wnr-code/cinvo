import {test} from 'node:test';
import assert from 'node:assert/strict';
import {monthWindow,donationLeaderboard} from '../donation-ranking.mjs';

test('monthly ranking uses Jakarta month boundaries',()=>{
 assert.deepEqual(monthWindow(Date.parse('2026-12-31T16:59:59Z')),{from:Date.parse('2026-11-30T17:00:00Z'),to:Date.parse('2026-12-31T17:00:00Z'),label:'2026-12'});
 assert.equal(monthWindow(Date.parse('2026-12-31T17:00:00Z')).label,'2027-01');
});
test('ranking fails closed on database errors and excludes malformed entries',async()=>{
 const req=new Request('https://cinvo.zevo.biz.id/api/donasi/peringkat');
 assert.equal((await donationLeaderboard(req,{})).status,503);
 const env={CINVO_DONOR_RANKING_ENABLED:'true',CINVO_DONOR_RANKING_SCHEMA:'true',DONATION_DB:{prepare(){return {bind(){return {all:async()=>({results:[{name:'A',total:5000,donations:1},{name:'B',total:-1,donations:1}]})}}}}}};
 const res=await donationLeaderboard(req,env,Date.parse('2026-12-01T00:00:00Z'));
 assert.deepEqual((await res.json()).entries,[{name:'A',total:5000,donations:1}]);
});
