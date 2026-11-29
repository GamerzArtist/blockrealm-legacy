import test from 'node:test';import assert from 'node:assert/strict';import {createHash} from 'node:crypto';import {createPartyServer} from './server.mjs';
test('Git blob and SHA256 identify the exact served bytes; private rooms stay private',async()=>{
 const html='<!doctype html>test';const {server}=createPartyServer({html,publicDirectory:true});await new Promise(r=>server.listen(0,'127.0.0.1',r));const url='http://127.0.0.1:'+server.address().port;
 try{const response=await fetch(url+'/api/health');assert.equal(response.headers.get('access-control-allow-origin'),'*');const h=await response.json();assert.equal(h.build,createHash('sha1').update('blob '+Buffer.byteLength(html)+'\0').update(html).digest('hex'));assert.equal(h.contentHash,createHash('sha256').update(html).digest('hex'));assert.equal(await (await fetch(url)).text(),html);
 const create=(data)=>fetch(url+'/api/party/create',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(data)});
 assert.equal((await create({name:'Test',build:'bad'})).status,409);
 assert.equal((await create({name:'Private',build:h.build})).status,200);
 assert.equal((await create({name:'Public',build:h.build,public:true})).status,200);
 const list=await (await fetch(url+'/api/public/rooms')).json();assert.equal(list.rooms.length,1);assert.deepEqual(Object.keys(list.rooms[0]).sort(),['code','maxPlayers','players']);
 }finally{await new Promise(r=>server.close(r));}
});
test('Public listing disabled by default',async()=>{const {server}=createPartyServer({html:'x'});await new Promise(r=>server.listen(0,'127.0.0.1',r));try{assert.equal((await fetch('http://127.0.0.1:'+server.address().port+'/api/public/rooms')).status,404);}finally{await new Promise(r=>server.close(r));}});
