// Defensive WebP container cleanup after a trusted image decoder/re-encoder.
// This is not an image decoder: never call it on a raw user upload.
const tag=(b,i)=>String.fromCharCode(...b.subarray(i,i+4));
const u32=(b,i)=>(b[i]|b[i+1]<<8|b[i+2]<<16|b[i+3]<<24)>>>0;
const put32=(b,i,n)=>{b[i]=n&255;b[i+1]=(n>>>8)&255;b[i+2]=(n>>>16)&255;b[i+3]=(n>>>24)&255};
export function stripWebpMetadata(value,maxBytes=512*1024){
 const b=value instanceof Uint8Array?value:new Uint8Array(value);
 if(b.length<20||b.length>maxBytes||tag(b,0)!=='RIFF'||tag(b,8)!=='WEBP'||u32(b,4)!==b.length-8)throw Error('invalid_webp');
 const kept=[];let i=12,images=0,extended=0;
 while(i<b.length){
  if(i+8>b.length)throw Error('invalid_webp');
  const name=tag(b,i),len=u32(b,i+4),end=i+8+len+(len&1);
  if(end>b.length||end<i+8)throw Error('invalid_webp');
  if(name==='EXIF'||name==='XMP '||name==='ICCP'){i=end;continue}
  if(!['VP8 ','VP8L','VP8X','ALPH'].includes(name))throw Error('unsupported_webp');
  if(name==='VP8 '||name==='VP8L')images++;
  if(name==='VP8X'){
   if(++extended!==1||len!==10||(b[i+8]&0x02)!==0)throw Error('unsupported_webp');
   const chunk=b.slice(i,end);chunk[8]&=~(0x20|0x08|0x04);kept.push(chunk);
  }else kept.push(b.slice(i,end));
  i=end;
 }
 if(i!==b.length||images!==1)throw Error('invalid_webp');
 const size=12+kept.reduce((n,p)=>n+p.length,0);if(size>maxBytes)throw Error('invalid_webp');
 const out=new Uint8Array(size);out.set([82,73,70,70],0);put32(out,4,size-8);out.set([87,69,66,80],8);
 let offset=12;for(const chunk of kept){out.set(chunk,offset);offset+=chunk.length}return out;
}
