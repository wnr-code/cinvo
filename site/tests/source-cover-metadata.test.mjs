import {test} from 'node:test';
import assert from 'node:assert/strict';
import {flickreelsCovers,netshortMetadata} from '../source-cover-metadata.mjs';
test('flickreels source covers are resolved by series identity and trusted host',()=>{
 const t=[{playlet_id:1,cover:2},5294,'https://zshipubcf.farsunpteltd.com/playlet/poster.jpg',{playlet_id:4,cover:5},22,'https://bad.example/no.jpg'];
 const result=flickreelsCovers(JSON.stringify(t));assert.equal(result.get('5294'),t[2]);assert.equal(result.has('22'),false);
});
test('netshort source metadata requires matching ID, localized path and trusted cover',()=>{
 const id='2135623523889709057',row={shortPlayLibraryId:'123',shortPlayId:id,shortPlayName:'Nama Resmi',shortPlayNameUrl:'/id/episode/nama-resmi-'+id,shortPlayCover:'https://awscover.netshort.com/a.webp'};
 const script='self.__next_f.push('+JSON.stringify([1,'a:'+JSON.stringify([row])])+')';
 const result=netshortMetadata([script],'id');assert.equal(result.get(id).title,'Nama Resmi');assert.equal(result.get(id).cover,row.shortPlayCover);assert.equal(netshortMetadata([script],'en').size,0);
 row.shortPlayCover='https://bad.example/a.webp';const bad='self.__next_f.push('+JSON.stringify([1,'a:'+JSON.stringify([row])])+')';assert.equal(netshortMetadata([bad],'id').size,0);
});
