const vm=require("node:vm"),assert=require("node:assert/strict"),fs=require("node:fs");
const src=fs.readFileSync("interface.html","utf8").match(/<script>([\s\S]*?)<\/script>/)[1].replace("poll();setInterval(poll,1500);","");
const paired={status:"paired",seq:1,share:true,workshop:true,note:"paired"};
const ended={status:"ended",seq:0,share:false,workshop:false,note:"ended"};
const response=(data)=>({ok:true,json:async()=>data,blob:async()=>data});
const nodes=new Map();function el(id){if(!nodes.has(id))nodes.set(id,{hidden:false,disabled:false,style:{},files:[],removeAttribute(key){delete this[key]}});return nodes.get(id)}
let handler;let urls=0,revoked=0;
const ctx=vm.createContext({document:{getElementById:el,querySelectorAll:()=>[],documentElement:{style:{setProperty(){}}}},localStorage:{getItem(){return "teal"},setItem(){}},fetch:(...a)=>handler(...a),URL:{createObjectURL(){return "blob:"+ ++urls},revokeObjectURL(){revoked++}},AbortController,setTimeout,clearTimeout,console});
vm.runInContext(src,ctx);
const run=x=>vm.runInContext(x,ctx), checkHidden=()=>{assert.equal(el("frame").hidden,true);assert.equal(el("frameWrap").hidden,true);assert.equal(el("frame").src,undefined);assert.equal(el("offerFile").disabled,true);assert.equal(el("peekFile").disabled,true);assert.equal(el("workshopFields").disabled,true);assert.equal(el("received").hidden,true);assert.equal(el("verify").hidden,true);assert.equal(el("copy").disabled,true)};
(async()=>{
  handler=async path=>response(path==="/online/status"?paired:"jpeg");
  await run("poll()");assert.equal(el("frame").hidden,false);assert.equal(el("workshopFields").disabled,false);
  el("workNote").value="private";el("c0").checked=true;run('pendingFile={name:"private.txt"}');el("received").hidden=false;el("receivedName").textContent="private.txt";
  handler=async()=>{throw Error("connection lost")};await run("poll()");
  checkHidden();assert.equal(el("workNote").value,"");assert.equal(el("receivedName").textContent,"");assert.equal(el("c0").checked,false);assert.equal(revoked,1);
  console.log("PASS status failure clears visible session data");
  handler=async path=>response(path==="/online/status"?paired:"jpeg");await run("poll()");assert.equal(el("frame").hidden,false);
  let release;let requested;const frameRequest=new Promise(r=>requested=r);
  handler=async path=>{if(path==="/online/status")return response({...paired,seq:2});if(path==="/online/frame"){requested();return new Promise(r=>release=()=>r(response("late jpeg")))}if(path==="/online/stop")return response({ok:true});throw Error(path)};
  const pending=run("poll()");await frameRequest;await run("changeSession(true)");checkHidden();release();await pending;checkHidden();
  await run("poll()");checkHidden();assert.equal(el("stop").disabled,false);
  console.log("PASS stop suppresses delayed frame and stale paired status");
  handler=async()=>response(ended);await run("poll()");checkHidden();assert.equal(el("start").disabled,false);assert.equal(el("stop").disabled,true);
  console.log("PASS confirmed termination enables new invitation");
})().catch(e=>{console.error(e);process.exitCode=1});
