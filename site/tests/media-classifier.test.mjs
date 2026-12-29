import test from 'node:test';
import assert from 'node:assert/strict';
import {classifyMedia} from '../media-classifier.mjs';

test('content type detects video without a file extension', () => {
  assert.deepEqual(classifyMedia({url:'https://cdn.example/play?id=123',contentType:'Video/MP4; charset=binary',status:206}), {kind:'mp4',basis:'content_type'});
});
test('HLS and DASH manifests are recognized by MIME or extension', () => {
  assert.equal(classifyMedia({url:'https://cdn.example/media',contentType:'application/vnd.apple.mpegurl'}).kind,'hls');
  assert.equal(classifyMedia({url:'https://cdn.example/media',contentType:'application/dash+xml'}).kind,'dash');
  assert.equal(classifyMedia({url:'https://cdn.example/v/index.M3U8?token=abc'}).kind,'hls');
  assert.equal(classifyMedia({url:'https://cdn.example/v/main.mpd',contentType:'application/octet-stream'}).kind,'dash');
});
test('status and explicit error MIME override a misleading media extension', () => {
  assert.equal(classifyMedia({url:'https://cdn.example/video.mp4',status:403,contentType:'video/mp4'}).kind,'unavailable');
  assert.equal(classifyMedia({url:'https://cdn.example/video.mp4',contentType:'text/html'}).kind,'unknown');
});
test('unknown formats and unsafe schemes are not guessed as playable', () => {
  assert.equal(classifyMedia({url:'https://cdn.example/stream'}).kind,'unknown');
  assert.equal(classifyMedia({url:'file:///etc/example.mp4'}).kind,'unknown');
  assert.equal(classifyMedia({url:'https://cdn.example/',contentType:'application/json'}).kind,'unknown');
});
