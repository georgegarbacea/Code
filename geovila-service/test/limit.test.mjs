// Runs the real worker against a pretend Salus cloud. node --experimental-sqlite test/limit.test.mjs
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { register } from 'node:module';
register('data:text/javascript,' + encodeURIComponent(`
export async function resolve(s, c, n) { return s === 'cloudflare:workers' ? { url: 'data:text/javascript,export class DurableObject { constructor(c, e) { this.ctx = c; } }', shortCircuit: true } : n(s, c); }
`));
const { Recorder } = await import('../src/worker.js');

const db = new DatabaseSync(':memory:');
const sql = { exec(q, ...a) { const st = db.prepare(q); if (/^\s*SELECT/i.test(q)) { const r = st.all(...a); return { toArray: () => r }; } st.run(...a); return { toArray: () => [] }; } };
const rec = new Recorder({ storage: { sql } }, {});

let now = Date.UTC(2027, 0, 1, 12, 0, 0);
Date.now = () => now;
const real = { A: 21, B: 21 }, online = { A: 1, B: 1 };
let sent = [], deaf = false, refuse = false;
const J = (d, status = 200) => new Response(JSON.stringify(d), { status });
const tok = 'x.' + Buffer.from(JSON.stringify({ exp: now / 1000 + 9e6 })).toString('base64url') + '.y';
globalThis.fetch = async (url, o) => {
  if (url.includes('cognito-idp')) return J({ AuthenticationResult: { IdToken: tok } });
  if (url.includes('slider_list')) return J({ data: [{ type: 'gateway', gateway: { id: 'g', name: 'G', occupants_permissions: { receiver_occupant: { identity_id: 'eu:1' } } } }] });
  if (url.includes('slider_details')) return J({ data: { items: ['A', 'B'].map((c) => ({ device_code: c, name: c, dashboard_attributes: { type: 'device' } })) } });
  if (url.includes('cognito-identity')) return J({ Credentials: { AccessKeyId: 'k', SecretKey: 's', SessionToken: 't', Expiration: now / 1000 + 9e6 } });
  if (url.includes('device_shadows')) return J({ data: { success_list: Object.keys(real).map((c) => ({ device_code: c, payload: JSON.stringify({ state: { reported: { 11: { properties: { 'ep9:sIT600TH:LocalTemperature_x100': 2000, 'ep9:sIT600TH:HeatingSetpoint_x100': real[c] * 100, 'ep9:sZDOInfo:OnlineStatus_i': online[c] } } } } }) })) } });
  if (url.includes('/topics/')) {
    if (refuse) return J({}, 403);
    const c = decodeURIComponent(url).match(/things\/(\w+)\/shadow/)[1];
    const t = JSON.parse(o.body).state.desired[11].properties['ep9:sIT600TH:SetHeatingSetpoint_x100'] / 100;
    assert.match(o.headers.Authorization, /^AWS4-HMAC-SHA256/);
    sent.push([c, t]); if (!deaf) real[c] = t; return J({});
  }
  throw new Error('unexpected ' + url);
};
const tick = async () => { sent = []; now += 5 * 60000; await rec.tick(); assert.equal(rec.get('last_error'), ''); return sent; };
const allow = (zones, target) => rec.allow({ zones, target });

rec.set('refresh_token', 'r');
assert.deepEqual(await tick(), []);
real.A = 23.5; assert.deepEqual(await tick(), [], 'exactly the limit is fine');
real.A = 26; assert.deepEqual(await tick(), [['A', 23.5]], 'raised at the thermostat'); assert.equal(real.A, 23.5);
await tick(); assert.equal(rec.status().limitEvents[0].ok, 1);
real.A = 26; assert.deepEqual(await tick(), [['A', 23.5]], 'raised again'); await tick(); assert.equal(rec.status().limitEvents.length, 2);

assert.ok(allow(['A'], 25)); assert.deepEqual(await tick(), [], 'permission waits for the thermostat'); assert.equal(rec.status().allowed.length, 1);
real.A = 25; for (let i = 0; i < 5; i++) assert.deepEqual(await tick(), [], 'the owner value stays');
real.B = 25; assert.deepEqual(await tick(), [['B', 23.5]], 'permission is for one zone only');
real.A = 28; assert.deepEqual(await tick(), [['A', 25]], 'above the owner value: back to it');
real.A = 22; await tick(); assert.equal(rec.status().allowed.length, 0, 'permission ends once lowered');
real.A = 25; assert.deepEqual(await tick(), [['A', 23.5]]);

await tick(); deaf = true; real.A = 27; const n = rec.status().limitEvents.length;
await tick(); assert.deepEqual(await tick(), [['A', 23.5]], 'repeated until confirmed'); assert.equal(rec.status().limitEvents.filter((e) => e.from_t === 27).length, 1);
deaf = false; refuse = true; await tick(); assert.match(rec.status().limitError, /refuzat/); refuse = false;
await tick(); assert.equal(rec.status().limitError, ''); assert.equal(real.A, 23.5);
online.B = 0; real.B = 26; assert.deepEqual(await tick(), [], 'offline: wait'); online.B = 1; assert.deepEqual(await tick(), [['B', 23.5]]);
assert.equal(allow(['A'], 23), false); assert.equal(allow(['A'], 31), false); assert.equal(allow(['Z'], 25), false); assert.equal(allow([], 25), false); assert.equal(rec.allow({}), false);
const r = await rec.fetch(new Request('https://x/allow', { method: 'POST', body: '{}' })); assert.equal(r.status, 401, 'no login, no permission');
console.log('limit ok');
