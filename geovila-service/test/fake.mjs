// A pretend Cloudflare + Salus, so the real worker can run in Node (used by the tests and by the app's screen tests).
import { DatabaseSync } from 'node:sqlite';
import { register } from 'node:module';
import crypto from 'node:crypto';
register('data:text/javascript,' + encodeURIComponent(`
export async function resolve(s, c, n) { return s === 'cloudflare:workers' ? { url: 'data:text/javascript,export class DurableObject { constructor(c, e) { this.ctx = c; } }', shortCircuit: true } : n(s, c); }
`));
const { Recorder } = await import('../src/worker.js');
export const P = 'SAWZ600GW-', ZONES = [['P1', 'Parter_GT', 'Sufragerie'], ['E1', 'Etaj1_GT', 'Etaj_1'], ['M1', 'Mansarda_GT', 'Mansarda'], ['C1', 'CasaMica_GT', 'Casa MIca']];
export function make() {
  const db = new DatabaseSync(':memory:');
  const sql = { exec(q, ...a) { const st = db.prepare(q); if (/^\s*SELECT/i.test(q)) { const r = st.all(...a).map((x) => ({ ...x })); return { toArray: () => r }; } st.run(...a); return { toArray: () => [] }; } };
  const rec = new Recorder({ storage: { sql } }, {});
  const w = { rec, db, sent: [], feeds: {}, deaf: false, z: Object.fromEntries(ZONES.map(([c]) => [c, { temp: 20, setp: 12, run: 0, online: 1 }])) };
  const { publicKey, privateKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
  const jwk = { ...publicKey.export({ format: 'jwk' }), kid: 'k1' };
  const b64 = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
  w.jwt = (sub = 'me') => { const h = b64({ kid: 'k1', alg: 'RS256' }) + '.' + b64({ sub, iss: 'https://cognito-idp.eu-central-1.amazonaws.com/eu-central-1_XGRz3CgoY', aud: '4pk5efh3v84g5dav43imsv4fbj', token_use: 'id', exp: Math.floor(Date.now() / 1000) + 3e7 }); return h + '.' + crypto.sign('sha256', Buffer.from(h), privateKey).toString('base64url'); };
  const J = (d, status = 200) => new Response(JSON.stringify(d), { status });
  const real = globalThis.fetch;
  globalThis.fetch = async (url, o = {}) => {
    url = String(url.url || url);
    if (url.includes('jwks.json')) return J({ keys: [jwk] });
    if (url.includes('cognito-idp')) return J({ AuthenticationResult: { IdToken: w.jwt() } });
    if (url.includes('slider_list')) return J({ data: ZONES.map(([c, g], i) => ({ type: 'gateway', gateway: { id: i, name: g, device_code: g, occupants_permissions: { receiver_occupant: { identity_id: 'eu:1' } } } })) });
    if (url.includes('slider_details')) { const z = ZONES[+/id=(\d)/.exec(url)[1]]; return J({ data: { items: [{ device_code: z[0], name: z[2], dashboard_attributes: { type: 'device' } }] } }); }
    if (url.includes('cognito-identity')) return J({ Credentials: { AccessKeyId: 'k', SecretKey: 's', SessionToken: 't', Expiration: Date.now() / 1000 + 9e6 } });
    if (url.includes('device_shadows')) return J({ data: { success_list: Object.entries(w.z).map(([c, z]) => ({ device_code: c, payload: JSON.stringify({ state: { reported: { 11: { properties: { 'ep9:sIT600TH:LocalTemperature_x100': Math.round(z.temp * 100), 'ep9:sIT600TH:HeatingSetpoint_x100': Math.round(z.setp * 100), 'ep9:sIT600TH:RunningState': z.run, 'ep9:sIT600TH:BatteryLevel': 5, 'ep9:sIT600TH:HoldType': 2, 'ep9:sZDOInfo:OnlineStatus_i': z.online } } } } }) })) } });
    if (url.includes('/topics/')) { const c = /things\/(\w+)\/shadow/.exec(decodeURIComponent(url))[1], t = JSON.parse(o.body).state.desired[11].properties['ep9:sIT600TH:SetHeatingSetpoint_x100'] / 100; w.sent.push([c, t]); if (!w.deaf) w.z[c].setp = t; return J({}); }
    if (w.feeds[url]) return new Response(w.feeds[url].body, { status: w.feeds[url].status || 200 });
    if (w.passthrough) return real(url, o);
    throw new Error('unexpected ' + url);
  };
  w.call = async (path, body, { auth = 'me', ip = '1.1.1.1', method } = {}) => {
    const r = await rec.fetch(new Request('https://x' + path, { method: method || (body ? 'POST' : 'GET'), headers: { ...(auth ? { Authorization: w.jwt(auth) } : {}), 'CF-Connecting-IP': ip }, body: body ? JSON.stringify(body) : undefined }));
    const text = await r.text(); let d; try { d = JSON.parse(text); } catch { d = text; }
    return { status: r.status, d, headers: r.headers };
  };
  return w;
}
