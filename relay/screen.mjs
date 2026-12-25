// Attended encrypted screen and explicitly offered single-file exchange. No command endpoints.
import {randomBytes,randomInt,createHash,timingSafeEqual,createPublicKey} from 'node:crypto';
const hash=v=>createHash('sha256').update(v).digest();
const token=()=>randomBytes(32).toString('hex');
const hex=(v,n)=>typeof v==='string'&&v.length===n&&/^[0-9a-f]+$/.test(v);
const validKey=v=>{try{
 if(typeof v!=='string'||v.length>160)return false;
 const b=Buffer.from(v,'base64'), k=createPublicKey({key:b,format:'der',type:'spki'});
 return b.toString('base64')===v&&k.asymmetricKeyType==='ec'&&k.asymmetricKeyDetails.namedCurve==='prime256v1';
}catch{return false}};
const authed=(a,b)=>hex(a,64)&&b&&timingSafeEqual(hash(a),b);
export function screenHandler({now=Date.now,trustRender=false}={}){
 const rooms=new Map(),codes=new Map(),rates=new Map();
 const drop=r=>{rooms.delete(r.id);if(codes.get(r.code)===r.id)codes.delete(r.code);r.frame=null;r.offers={};r.workspace=null};
 const cleanup=()=>{const t=now();for(const r of rooms.values()){
  if(r.until<=t||r.status==='paired'&&(t-r.ownerSeen>25000||t-r.guestSeen>25000))drop(r);
 }for(const [k,v] of rates)if(v.until<=t)rates.delete(k)};
 setInterval(cleanup,5000).unref();
 const permit=(key,n)=>{let z=rates.get(key);if(!z){if(rates.size>=4096)return false;z={n:0,until:now()+60000};rates.set(key,z)}return ++z.n<=n};
 const send=(res,n,obj)=>{const b=JSON.stringify(obj);res.writeHead(n,{'Content-Type':'application/json','Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Content-Length':Buffer.byteLength(b)});res.end(b)};
 const fail=(res,n=403)=>send(res,n,{error:n===429?'rate_limited':'request_rejected'});
 const read=async(req,max)=>{if(!String(req.headers['content-type']).startsWith('application/json'))throw Error();let i=0,a=[];for await(const c of req){if((i+=c.length)>max)throw Error();a.push(c)}const x=JSON.parse(Buffer.concat(a));if(!x||Array.isArray(x)||typeof x!=='object')throw Error();return x};
 const view=(r,o)=>({id:r.id,status:r.status,expiresAt:r.until,peerKey:o?r.guestKey:r.ownerKey,localApproved:o?r.ownerApproved:r.guestApproved,peerApproved:o?r.guestApproved:r.ownerApproved,shareEnabled:r.ownerShare&&r.guestShare,workspaceSupported:r.ownerWork&&r.guestWork});
 return async(req,res)=>{
  cleanup();
  if(req.method!=='POST')return fail(res,404);
  const p=req.url.slice(3);
  const ip=trustRender?String(req.headers['x-forwarded-for']||req.socket.remoteAddress).split(',').at(-1).trim():req.socket.remoteAddress;
  if(!permit('global',1200)||!permit('ip:'+ip,360))return fail(res,429);
  let x;try{x=await read(req,p==='/frame'?300000:p==='/share-put'?730000:4096)}catch{return fail(res,400)}
  if(p==='/create'){
   if(!permit('create:'+ip,8)||rooms.size>=24)return fail(res,429);
   if(x.consent!==true||!validKey(x.publicKey))return fail(res);
   let code;do{code=String(randomInt(10000000)).padStart(7,'0')}while(codes.has(code));
   const id=token(), t=token(),r={id,code,owner:hash(t),guest:null,ownerKey:x.publicKey,guestKey:null,status:'waiting',until:now()+180000,ownerApproved:false,guestApproved:false,ownerSeen:now(),guestSeen:0,seq:0,frame:null,ownerShare:x.share===true,guestShare:false,ownerWork:x.workspace===true,guestWork:false,workspace:null,workSeq:0,offers:{},shareSeq:{owner:0,guest:0}};
   rooms.set(id,r);codes.set(code,id);return send(res,201,{id,code,token:t,expiresAt:r.until});
  }
  if(p==='/join'){
   if(!permit('join:'+ip,5)||!permit('join-global',60))return fail(res,429);
   if(x.consent!==true||!validKey(x.publicKey)||!/^\d{7}$/.test(x.code)||typeof x.code!=='string')return fail(res);
   const r=rooms.get(codes.get(x.code));
   if(!r||r.status!=='waiting'||r.ownerKey===x.publicKey)return fail(res);
   const t=token();r.guest=hash(t);r.guestKey=x.publicKey;r.guestShare=x.share===true;r.guestWork=x.workspace===true;r.guestSeen=now();r.status='pending';codes.delete(r.code);
   return send(res,200,{...view(r,false),token:t});
  }
  if(!hex(x.id,64))return fail(res);
  const r=rooms.get(x.id);if(!r)return fail(res);
  const t=String(req.headers.authorization||'').replace(/^Bearer /,'');
  const o=authed(t,r.owner),g=authed(t,r.guest);if(!o&&!g)return fail(res);
  if(o)r.ownerSeen=now();else r.guestSeen=now();
  if(p==='/close'){drop(r);return send(res,200,{closed:true})}
  if(p==='/status')return send(res,200,view(r,o));
  if(p==='/approve'){
   if(r.status!=='pending'||x.consent!==true||x.peerKey!==(o?r.guestKey:r.ownerKey))return fail(res);
   if(o)r.ownerApproved=true;else r.guestApproved=true;
   if(r.ownerApproved&&r.guestApproved){r.status='paired';r.until=now()+900000;r.ownerSeen=r.guestSeen=now()}
   return send(res,200,view(r,o));
  }
  if(r.status!=='paired')return fail(res);
  // Ephemeral shared workshop state, never a system input or device command endpoint.
  if(r.workspace&&r.workspace.until<=now())r.workspace=null;
  if(p.startsWith('/work-')){
   if(!r.ownerWork||!r.guestWork)return fail(res,404);
   if(p==='/work-enable'&&g){
    if(x.consent!==true||!hex(x.epoch,32)||!permit('work-enable:'+r.id,12))return fail(res);
    r.workspace={epoch:x.epoch,until:now()+10000,seq:0,ack:0,data:null};
    return send(res,200,{ok:true});
   }
   const w=r.workspace;
   if(p==='/work-stop'&&g){if(w&&x.epoch===w.epoch)r.workspace=null;return send(res,200,{ok:true})}
   if(!w||x.epoch!==w.epoch)return fail(res,409);
   if(p==='/work-put'&&o){
    if(!permit('work-put:'+r.id,40)||!Number.isSafeInteger(x.seq)||x.seq<=r.workSeq||x.seq>10000||typeof x.data!=='string'||x.data.length<24||x.data.length>2048||!/^[A-Za-z0-9+/]+={0,2}$/.test(x.data))return fail(res,400);
    r.workSeq=x.seq;w.seq=x.seq;w.data=x.data;
    return send(res,200,{ok:true});
   }
   if(p==='/work-poll'&&g){
    if(!Number.isSafeInteger(x.after)||x.after<0||x.after>r.workSeq)return fail(res,400);
    if(Number.isSafeInteger(x.ack)&&x.ack===w.seq&&x.ack>=w.ack)w.ack=x.ack;
    w.until=now()+10000;
    return send(res,200,{seq:w.seq,data:w.seq>x.after?w.data:null});
   }
   return fail(res,404);
  }
  // Only peers who opted into this feature may manually offer or receive one encrypted file each.
  if(p==='/share-put'||p==='/share-peek'||p==='/share-discard'){
   if(!r.ownerShare||!r.guestShare)return fail(res,404);
   const role=o?'owner':'guest', peer=o?'guest':'owner';
   for(const k of ['owner','guest'])if(r.offers[k]&&r.offers[k].until<=now())delete r.offers[k];
   if(p==='/share-put'){
    if(!permit('share:'+r.id+':'+role,12))return fail(res,429);
    if(r.offers[role])return fail(res,409);
    if(!Number.isSafeInteger(x.seq)||x.seq<=r.shareSeq[role]||x.seq>10000||typeof x.data!=='string'||x.data.length<24||x.data.length>701000||!/^[A-Za-z0-9+/]+={0,2}$/.test(x.data))return fail(res,400);
    r.shareSeq[role]=x.seq;r.offers[role]={seq:x.seq,data:x.data,until:now()+90000};return send(res,200,{ok:true});
   }
   if(p==='/share-peek'){const offer=r.offers[peer];return send(res,200,offer?{seq:offer.seq,data:offer.data}:{seq:0,data:null})}
   if(!r.offers[peer]||x.seq!==r.offers[peer].seq)return fail(res,409);
   delete r.offers[peer];return send(res,200,{ok:true});
  }
  if(p==='/frame'&&g){
   if(!Number.isSafeInteger(x.seq)||x.seq<=r.seq||x.seq>100000||typeof x.data!=='string'||x.data.length>280000||x.data.length<24||!/^[A-Za-z0-9+/]+={0,2}$/.test(x.data))return fail(res,400);
   if(r.frameAt&&now()-r.frameAt<700)return fail(res,429);
   r.seq=x.seq;r.frame=x.data;r.frameAt=now();return send(res,200,{ok:true});
  }
  if(p==='/read'&&o){
   if(!Number.isSafeInteger(x.after)||x.after<0)return fail(res,400);
   return send(res,200,{seq:r.seq,data:r.seq>x.after?r.frame:null,workspaceEpoch:r.workspace?.epoch||'',workspaceAck:r.workspace?.ack||0});
  }
  return fail(res,404);
 };
}

