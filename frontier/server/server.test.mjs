import test from 'node:test';
import assert from 'node:assert/strict';
import {createPartyServer} from './server.mjs';
test('invite party, authenticated ready/start, server-authoritative combat and replay rejection',async()=>{
 let t=1000;const {server,rooms,step}=createPartyServer({html:'test',now:()=>t});
 await new Promise(r=>server.listen(0,'127.0.0.1',r));const base='http://127.0.0.1:'+server.address().port;
 const api=async(a,b)=>{let r=await fetch(base+'/api/party/'+a,{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(b)});return [r.status,await r.json()];};
 try{
  const [a,x]=await api('create',{name:'Host'});assert.equal(a,200);
  const [b,y]=await api('join',{name:'Friend',code:x.code});assert.equal(b,200);
  assert.equal((await api('start',{token:y.token}))[0],409);
  assert.equal((await api('state',{token:'invalid'}))[0],401);
  await api('ready',{token:x.token,ready:true});await api('ready',{token:y.token,ready:true});
  assert.equal((await api('start',{token:x.token}))[1].phase,'arena');
  const room=rooms.get(x.code),host=room.members.get(x.you),friend=room.members.get(y.you);
  Object.assign(host.body,{x:8,y:69,z:8});Object.assign(friend.body,{x:8,y:69,z:5.5});
  const input={x:0,z:0,yaw:0,pitch:0,attack:true,seq:1};
  assert.equal((await api('input',{token:x.token,input}))[0],200);step();assert.equal(friend.body.hp,15);
  assert.equal((await api('input',{token:x.token,input}))[0],400);
  assert.equal((await api('input',{token:y.token,input:{...input,seq:1,attack:false,guard:true}}))[0],200);
  for(let i=0;i<11;i++){t+=50;step();}assert.equal(friend.body.hp,14);
  assert.equal((await api('leave',{token:y.token}))[0],200);
  assert.equal((await api('state',{token:x.token}))[1].phase,'lobby');
 }finally{await new Promise(r=>server.close(r));}
});
test('untrusted request rejected; lobby expires',async()=>{
 let t=0;const {server,rooms,step}=createPartyServer({html:'test',now:()=>t});
 await new Promise(r=>server.listen(0,'127.0.0.1',r));const base='http://127.0.0.1:'+server.address().port;
 try{let r=await fetch(base+'/api/party/create',{method:'POST',headers:{'content-type':'application/json','origin':'https://invalid.example'},body:'{"name":"Host"}'});assert.equal(r.status,403);
 r=await fetch(base+'/api/party/create',{method:'POST',headers:{'content-type':'application/json'},body:'{"name":"Host"}'});assert.equal(r.status,200);assert.equal(rooms.size,1);t=31000;step();assert.equal(rooms.size,0);
 }finally{await new Promise(r=>server.close(r));}
});
