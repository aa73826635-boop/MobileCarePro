import {screenHandler} from './screen.mjs';
import {createServer} from 'node:http';
import {randomInt,randomBytes,createHash,timingSafeEqual} from 'node:crypto';
const INVITE_MS=180000, SESSION_MS=1800000, MAX_ROOMS=128, MAX_RATE_KEYS=4096;
const digest = value => createHash('sha256').update(value).digest();
const ticket = () => randomBytes(32).toString('hex');
const isHex = (s,n) => typeof s==='string' && s.length===n && /^[0-9a-f]+$/.test(s);
const validCode=s => typeof s==='string' && /^[0-9]{7}$/.test(s);
const equals=(a,b)=>typeof a==='string' && isHex(a,64) && b && timingSafeEqual(digest(a),b);
export function createPairingServer({now=Date.now,trustRender=false}={}){
  const screen=screenHandler({now,trustRender});
  const rooms=new Map(), codes=new Map(), rates=new Map();
  const cleanup=()=>{
    const t=now();
    for(const [id,r] of rooms) if(r.expires<=t){rooms.delete(id);if(codes.get(r.code)===id)codes.delete(r.code);}
    for(const [k,v] of rates) if(v.until<=t)rates.delete(k);
  };
  const rate=(key,limit,ms)=>{
    const t=now();let r=rates.get(key);
    if(!r||r.until<=t){if(!r&&rates.size>=MAX_RATE_KEYS)return false;r={count:0,until:t+ms};rates.set(key,r);}
    return ++r.count<=limit;
  };
  const send=(res,status,body)=>{
    const data=JSON.stringify(body);res.writeHead(status,{'Content-Type':'application/json; charset=utf-8','Content-Length':Buffer.byteLength(data),'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer'});res.end(data);
  };
  const fail=(res,status=400)=>send(res,status,{error:status===429?'rate_limited':status===403?'not_authorized':status===404?'not_found':'invalid_request'});
  async function read(req){
    if(!String(req.headers['content-type']||'').startsWith('application/json'))throw Error();
    let n=0, chunks=[];for await(const c of req){n+=c.length;if(n>4096)throw Error();chunks.push(c);}
    let x=JSON.parse(Buffer.concat(chunks).toString('utf8'));if(!x||typeof x!=='object'||Array.isArray(x))throw Error();return x;
  }
  function publicView(r,owner){
    return {id:r.id,expiresAt:r.expires,status:r.status,peerFingerprint:owner?r.guestFingerprint:r.ownerFingerprint,peerVerified:owner?r.guestApproved:r.ownerApproved,localVerified:owner?r.ownerApproved:r.guestApproved};
  }
  const server=createServer(async(req,res)=>{
    cleanup();
    if(req.url?.startsWith('/v2/'))return screen(req,res);
    if(req.method==='GET'&&req.url==='/health')return send(res,200,{service:'MobileCare Pro pairing',version:2,stage:'attended-encrypted-screen',dataRelayEnabled:true,manualFileShare:true,sharedWorkshop:true});
    if(req.method!=='POST'||!req.url?.startsWith('/v1/'))return fail(res,404);
    const ip=trustRender?String(req.headers['x-forwarded-for']||req.socket.remoteAddress).split(',').at(-1).trim():req.socket.remoteAddress;
    if(!rate('global',480,60000)||!rate('ip:'+ip,90,60000))return fail(res,429);
    let x;try{x=await read(req);}catch{return fail(res);}
    if(req.url==='/v1/create'){
      if(x.consent!==true||!isHex(x.fingerprint,64))return fail(res,403);
      if(!rate('create:'+ip,8,60000)||rooms.size>=MAX_ROOMS)return fail(res,429);
      let code;do{code=String(randomInt(10000000)).padStart(7,'0');}while(codes.has(code));
      const id=ticket(), owner=ticket(), r={id,code,owner:digest(owner),guest:null,ownerFingerprint:x.fingerprint,guestFingerprint:null,ownerApproved:false,guestApproved:false,status:'waiting',expires:now()+INVITE_MS};
      rooms.set(id,r);codes.set(code,id);return send(res,201,{id,code,token:owner,expiresAt:r.expires});
    }
    if(req.url==='/v1/join'){
      if(!rate('join:'+ip,5,60000)||!rate('join-global',60,60000))return fail(res,429);
      if(x.consent!==true||!isHex(x.fingerprint,64)||!validCode(x.code))return fail(res,403);
      const r=rooms.get(codes.get(x.code));if(!r||r.status!=='waiting'||r.ownerFingerprint===x.fingerprint)return fail(res,403);
      const guest=ticket();r.guest=digest(guest);r.guestFingerprint=x.fingerprint;r.status='pending';codes.delete(r.code);
      return send(res,200,{...publicView(r,false),token:guest});
    }
    if(!isHex(x.id,64))return fail(res,403);
    const r=rooms.get(x.id), bearer=String(req.headers.authorization||'').replace(/^Bearer /,'');
    const owner=r&&equals(bearer,r.owner), guest=r&&equals(bearer,r.guest);
    if(!r||(!owner&&!guest))return fail(res,403);
    if(req.url==='/v1/status')return send(res,200,publicView(r,owner));
    if(req.url==='/v1/close'){
      rooms.delete(r.id);if(codes.get(r.code)===r.id)codes.delete(r.code);return send(res,200,{closed:true});
    }
    if(req.url==='/v1/approve'){
      if(r.status!=='pending'||x.consent!==true||x.peerFingerprint!==(owner?r.guestFingerprint:r.ownerFingerprint))return fail(res,403);
      if(owner)r.ownerApproved=true;else r.guestApproved=true;
      if(r.ownerApproved&&r.guestApproved){r.status='paired';r.expires=now()+SESSION_MS;}
      return send(res,200,publicView(r,owner));
    }
    // Intentionally fail closed: the public prototype has no frame, file,
    // keyboard, or remote-command endpoints. Enable no data plane until
    // clients prove mutual authentication and end-to-end encryption.
    return fail(res,404);
  });
  server.requestTimeout=5000;server.headersTimeout=5000;server.keepAliveTimeout=3000;
  return server;
}
if(process.argv[1]&&new URL(import.meta.url).pathname===process.argv[1]){
  createPairingServer({trustRender:process.env.RENDER==='true'}).listen(Number(process.env.PORT||8080),'0.0.0.0',()=>console.log('MobileCare pairing-only service ready'));
}

