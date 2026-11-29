import http from 'node:http';
import {randomBytes,createHash} from 'node:crypto';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {resolve} from 'node:path';

const clamp=(v,a,b)=>Math.max(a,Math.min(b,v));
const token=()=>randomBytes(24).toString('hex');
const code=()=>randomBytes(5).toString('hex').toUpperCase();
const cleanName=v=>typeof v==='string'&&/^[\p{L}\p{N} _-]{2,24}$/u.test(v.trim())?v.trim():null;
const fail=(status,message)=>Object.assign(new Error(message),{status});
const spawn=(i)=>({x:8.5+Math.cos(i*Math.PI/2)*5,z:8.5+Math.sin(i*Math.PI/2)*5,y:69,yaw:i*Math.PI/2,pitch:0,vy:0,hp:20,score:0,dead:0,cool:0,guard:0,input:{x:0,z:0,jump:false,attack:false,guard:false,yaw:0,pitch:0},lastInput:0,seq:0});
export function createPartyServer({html,now=Date.now,maxRooms=32,publicDirectory=false}={}){
 const game=Buffer.from(html??readFileSync(new URL('../launcher/index.html',import.meta.url)));
 const build=createHash('sha1').update('blob '+game.length+'\0').update(game).digest('hex');
 const contentHash=createHash('sha256').update(game).digest('hex');
 const rooms=new Map(),sessions=new Map(),limits=new Map();
 const publicState=(room,me)=>({code:room.code,phase:room.phase,you:me.id,host:room.host,members:[...room.members.values()].map(m=>({id:m.id,name:m.name,ready:m.ready,...(room.phase==='arena'?{x:m.body.x,y:m.body.y,z:m.body.z,yaw:m.body.yaw,pitch:m.body.pitch,hp:m.body.hp,score:m.body.score,dead:m.body.dead>0,guard:m.body.guard>0}:{})})),seed:room.seed});
 function player(name,room){
  const id=randomBytes(6).toString('hex'),key=token(),m={id,key,name,ready:false,last:now(),body:spawn(room.members.size)};
  room.members.set(id,m);sessions.set(key,{room,m});return m;
 }
 function auth(body){const v=sessions.get(body.token);if(!v||!v.room.members.has(v.m.id))throw fail(401,'Session expired');v.m.last=now();return v;}
 function remove(room,m){room.members.delete(m.id);sessions.delete(m.key);if(!room.members.size){rooms.delete(room.code);return;}if(room.host===m.id)room.host=room.members.keys().next().value;if(room.phase==='arena'&&room.members.size<2)room.phase='lobby';}
 function handle(action,body){
  if(action==='create'){
   const name=cleanName(body.name);if(!name)throw fail(400,'Use 2–24 letters, digits, spaces, _ or -');if(rooms.size>=maxRooms)throw fail(503,'Server capacity reached');
   let id=code();while(rooms.has(id))id=code();const room={code:id,host:null,phase:'lobby',public:publicDirectory&&body.public===true,seed:randomBytes(4).readUInt32LE(0)&0x7fffffff,members:new Map()};rooms.set(id,room);const m=player(name,room);room.host=m.id;return {token:m.key,...publicState(room,m)};
  }
  if(action==='join'){
   const name=cleanName(body.name),room=rooms.get(String(body.code||'').toUpperCase());
   if(!name)throw fail(400,'Invalid display name');if(!room)throw fail(404,'Party not found');if(room.phase!=='lobby')throw fail(409,'Arena already in progress');if(room.members.size>=4)throw fail(409,'Party full');
   const m=player(name,room);return {token:m.key,...publicState(room,m)};
  }
  const {room,m}=auth(body);
  if(action==='leave'){remove(room,m);return {ok:true};}
  if(action==='ready'){if(room.phase!=='lobby')throw fail(409,'Not in lobby');m.ready=body.ready===true;}
  else if(action==='start'){if(room.host!==m.id||room.phase!=='lobby'||room.members.size<2||![...room.members.values()].every(x=>x.ready))throw fail(409,'Host can start when 2–4 members are ready');room.phase='arena';let i=0;for(const x of room.members.values())x.body=spawn(i++);}
  else if(action==='input'){
   if(room.phase!=='arena')throw fail(409,'Arena ended');const b=m.body,u=body.input;
   if(!u||![u.x,u.z,u.yaw,u.pitch].every(Number.isFinite)||!Number.isSafeInteger(u.seq)||u.seq<=b.seq)throw fail(400,'Invalid or replayed input');
   b.seq=u.seq;b.lastInput=now();b.input={x:clamp(u.x,-1,1),z:clamp(u.z,-1,1),yaw:((u.yaw% (Math.PI*2))+Math.PI*2)%(Math.PI*2),pitch:clamp(u.pitch,-1.54,1.54),jump:u.jump===true,attack:u.attack===true,guard:u.guard===true};
  }else if(action!=='state')throw fail(404,'Unknown endpoint');
  return publicState(room,m);
 }
 function step(){
  const t=now();
  for(const room of rooms.values()){
   for(const m of [...room.members.values()])if(t-m.last>30000)remove(room,m);
   if(room.phase!=='arena')continue;
   const ms=[...room.members.values()];
   for(const [i,m] of ms.entries()){
    let b=m.body;b.cool=Math.max(0,b.cool-.05);b.guard=Math.max(0,b.guard-.05);
    if(b.dead>0){b.dead-=.05;if(b.dead<=0){const score=b.score,seq=b.seq;m.body=spawn(i);m.body.score=score;m.body.seq=seq;}continue;}
    const u=t-b.lastInput<600?b.input:{x:0,z:0,yaw:b.yaw,pitch:b.pitch};
    b.yaw=u.yaw;b.pitch=u.pitch;
    const length=Math.max(1,Math.hypot(u.x,u.z)),a=u.x/length,c=u.z/length;
    b.x=clamp(b.x+(Math.cos(b.yaw)*a+Math.sin(b.yaw)*c)*.23, -7.5,24.5);
    b.z=clamp(b.z+(Math.sin(b.yaw)*a-Math.cos(b.yaw)*c)*.23, -7.5,24.5);
    if(u.jump&&b.y<=69.001)b.vy=6.7;
    b.vy-=.95;b.y=Math.max(69,b.y+b.vy*.05);if(b.y===69)b.vy=0;
    if(u.guard&&b.guard<=0&&b.cool<=0){b.guard=.8;b.cool=1.1;}
    if(!u.attack||b.cool>0)continue;
    b.cool=.52;
    const dir=[Math.sin(b.yaw)*Math.cos(b.pitch),Math.sin(b.pitch),-Math.cos(b.yaw)*Math.cos(b.pitch)];
    let victim=null,best=3.6;
    for(const other of ms){if(other===m||other.body.dead>0)continue;const o=other.body,v=[o.x-b.x,o.y-b.y-.25,o.z-b.z],d=Math.hypot(...v);if(d<best&&d>.2&&v.reduce((n,x,j)=>n+x*dir[j],0)/d>.70){best=d;victim=other;}}
    if(victim){const o=victim.body;o.hp=Math.max(0,o.hp-(o.guard>0?1:5));if(!o.hp){o.dead=3;b.score++;}}
   }
  }
  for(const [k,l] of limits)if(t-l.time>60000)limits.delete(k);
 }
 const interval=setInterval(step,50);interval.unref?.();
 const server=http.createServer(async(req,res)=>{
  const reply=(status,value)=>{res.writeHead(status,{'content-type':'application/json; charset=utf-8','cache-control':'no-store','x-content-type-options':'nosniff'});res.end(JSON.stringify(value));};
  try{
   const url=new URL(req.url,'http://localhost');
   if(req.method==='GET'&&url.pathname==='/'){res.writeHead(200,{'content-type':'text/html; charset=utf-8','x-content-type-options':'nosniff','cache-control':'no-store'});res.end(game);return;}
   if(req.method==='GET'&&url.pathname==='/api/health'){res.setHeader('Access-Control-Allow-Origin','*');reply(200,{name:'BlockRealm Arena',protocol:1,build,contentHash,rooms:rooms.size,maxPlayers:4,publicDirectory});return;}
   if(req.method==='GET'&&url.pathname==='/api/public/rooms'){if(!publicDirectory)throw fail(404,'Public matchmaking disabled');reply(200,{rooms:[...rooms.values()].filter(r=>r.public&&r.phase==='lobby'&&r.members.size<4).map(r=>({code:r.code,players:r.members.size,maxPlayers:4}))});return;}
   if(req.method!=='POST'||!url.pathname.startsWith('/api/party/')){reply(404,{error:'Not found'});return;}
   if(req.headers.origin&&req.headers.origin!=='http://'+req.headers.host&&req.headers.origin!=='https://'+req.headers.host)throw fail(403,'Open the launcher from this server address');
   if(!String(req.headers['content-type']||'').startsWith('application/json'))throw fail(415,'JSON required');
   const ip=req.socket.remoteAddress||'unknown',time=now();let l=limits.get(ip);if(!l||time-l.time>1000){l={time,count:0};limits.set(ip,l);}if(++l.count>90)throw fail(429,'Too many requests');
   let buf='',bytes=0;for await(const data of req){bytes+=data.length;if(bytes>8192)throw fail(413,'Request too large');buf+=data.toString('utf8');}
   let body;try{body=JSON.parse(buf);}catch{throw fail(400,'Invalid JSON');}if(!body||typeof body!=='object'||Array.isArray(body))throw fail(400,'Invalid body');
   if(body.build!==undefined&&body.build!==build)throw fail(409,'Game build mismatch. Reload the launcher from this server.');
   reply(200,handle(url.pathname.slice('/api/party/'.length),body));
  }catch(e){if(!res.headersSent)reply(e.status||500,{error:e.status?e.message:'Server error'});else res.end();}
 });
 server.on('close',()=>clearInterval(interval));
 return {server,step,rooms};
}
if(process.argv[1]&&resolve(process.argv[1])===fileURLToPath(import.meta.url)){
 const host=process.env.HOST||'127.0.0.1',port=Number(process.env.PORT||8080);const {server}=createPartyServer({publicDirectory:process.env.PUBLIC_ROOMS==='true'});server.listen(port,host,()=>console.log('BlockRealm Arena: http://'+host+':'+port));
}
