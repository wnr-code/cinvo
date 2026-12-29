import {test} from 'node:test';
import assert from 'node:assert/strict';
import {episodeAccess as access} from '../access-policy.mjs';
const source = {availableAtSource:true};
test('premium is valid only before expiry', () => {
  assert.equal(access({...source,now:1000,premiumUntil:1001}).reason,'premium');
  assert.equal(access({...source,now:1000,premiumUntil:1000}).reason,'wait_required');
});
test('free users wait a full 30 seconds', () => {
  assert.deepEqual(access({...source,now:30000,unlockedAt:1}), {allowed:false,reason:'waiting',waitMs:1});
  assert.deepEqual(access({...source,now:30001,unlockedAt:1}), {allowed:true,reason:'wait_completed'});
});
test('premium cannot override source access', () => {
  assert.deepEqual(access({now:1000,premiumUntil:2000,availableAtSource:false}), {allowed:false,reason:'source_unavailable'});
});
test('future wait timestamps are rejected', () => {
  assert.throws(() => access({...source,now:1000,unlockedAt:1001}));
});
