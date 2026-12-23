const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const html=fs.readFileSync('ultimate.html','utf8');
const js=html.match(/<script>([\s\S]*?)<\/script>/)[1];
new vm.Script(js);
const state=js.match(/const stateLabels=.*?;/)[0];
const pure=js.split('// BEGIN report and barcode logic')[1].split('// END report and barcode logic')[0];
const ctx=vm.createContext({});
vm.runInContext(state+pure+';this.calc=reportSummary;this.bar=code39Units;',ctx);
const o=[{created:'2026-12-01T10:00:00Z',status:'delivered',quote:30000,paid:28000,cost:15000},{created:'2026-12-02T10:00:00Z',status:'cancelled',quote:9000,paid:0,cost:1000},{created:'2026-11-30T10:00:00Z',status:'ready',quote:9000,paid:1000,cost:3000}];
const s=[{qty:2,cost:300},{qty:5,cost:200}];
const r=ctx.calc(o,s,'2026-12-01','2026-12-31','');
assert.equal(r.count,2);assert.equal(r.paid,28000);assert.equal(r.cost,15000);assert.equal(r.margin,13000);assert.equal(r.balance,2000);assert.equal(r.byState.cancelled,1);assert.equal(r.stockCost,1600);assert.equal(r.low,1);
assert.equal(ctx.calc(o,s,'2027-01-01','2026-12-31',''),null);
assert.equal(ctx.calc(o,s,'','','ready').count,1);
const b=ctx.bar('MC-ABCDEF012345');assert.equal(b.bars.length,5*('MC-ABCDEF012345'.length+2));assert.ok(b.bars[0][0]>=10);assert.ok(b.width-b.bars.at(-1)[0]-b.bars.at(-1)[1]>=10);
assert.equal(ctx.bar('abc'),null);assert.equal(ctx.bar('X*X'),null);assert.equal(ctx.bar('A'.repeat(26)),null);
for(const c of '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%'){const x=ctx.bar(c);assert.equal(x.width,68);assert.equal(x.bars.length,15)}
console.log('Report filters, cancelled exclusion, unpaid balance, inventory totals, Code 39 symbol and quiet zones passed.');
