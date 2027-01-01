import {test} from 'node:test';import assert from 'node:assert/strict';import {stripWebpMetadata} from '../avatar-webp.mjs';
function chunk(tag,contents){const body=Buffer.from(contents),h=Buffer.alloc(8);h.write(tag,0,'ascii');h.writeUInt32LE(body.length,4);return Buffer.concat([h,body,body.length%2?Buffer.alloc(1):Buffer.alloc(0)])}
function riff(...chunks){const body=Buffer.concat([Buffer.from('WEBP'),...chunks]),head=Buffer.alloc(8);head.write('RIFF');head.writeUInt32LE(body.length,4);return Buffer.concat([head,body])}
test('metadata chunks are removed and extended metadata flags cleared',()=>{
 const x=Buffer.alloc(10);x[0]=0x3c;
 const input=riff(chunk('VP8X',x),chunk('ICCP','private ICC'),chunk('EXIF','GPS private'),chunk('XMP ','private XMP'),chunk('VP8 ',Buffer.from([0,1,2,3])));
 const output=Buffer.from(stripWebpMetadata(input));assert.equal(output.readUInt32LE(4),output.length-8);assert.equal(output.subarray(12,16).toString(),'VP8X');assert.equal(output[20],0x10);assert.equal(output.includes(Buffer.from('private')),false);assert.equal(output.includes(Buffer.from('VP8 ')),true);
});
test('malformed or animated containers are rejected',()=>{
 const image=chunk('VP8 ',Buffer.from([1,2,3]));const animation=chunk('ANIM',Buffer.alloc(6));
 assert.throws(()=>stripWebpMetadata(riff(image,animation)),/unsupported/);
 assert.throws(()=>stripWebpMetadata(riff(image).subarray(0,-1)),/invalid/);
 assert.throws(()=>stripWebpMetadata(riff(image,image)),/invalid/);
 const animated=Buffer.alloc(10);animated[0]=2;assert.throws(()=>stripWebpMetadata(riff(chunk('VP8X',animated),image)),/unsupported/);
 assert.throws(()=>stripWebpMetadata(Buffer.from('<svg/>')),/invalid/);
});
