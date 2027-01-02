// Salus Premium cloud client (verified against the live service on 2026-12-08).
import { CapacitorHttp } from '@capacitor/core';
import { CognitoUserPool, CognitoUser, AuthenticationDetails } from 'amazon-cognito-identity-js';
import { signRequest, awsEncode } from '../../geovila-service/src/sigv4.js';

const REGION = 'eu-central-1';
const USER_POOL_ID = 'eu-central-1_XGRz3CgoY';
const CLIENT_ID = '4pk5efh3v84g5dav43imsv4fbj';
const API = 'https://service-api.eu.premium.salusconnect.io/api/v1';
const IOT_HOST = 'a24u3z7zzwrtdl-ats.iot.eu-central-1.amazonaws.com';
const PROVIDER = `cognito-idp.${REGION}.amazonaws.com/${USER_POOL_ID}`;

const P = 'ep9:sIT600TH:';
export const PROP = {
  temp: P + 'LocalTemperature_x100',
  setpoint: P + 'HeatingSetpoint_x100',
  setSetpoint: P + 'SetHeatingSetpoint_x100',
  running: P + 'RunningState',
  hold: P + 'HoldType',
  battery: P + 'BatteryLevel',
  online: 'ep9:sZDOInfo:OnlineStatus_i',
};

const pool = new CognitoUserPool({ UserPoolId: USER_POOL_ID, ClientId: CLIENT_ID });

export class SalusError extends Error {}

// ---------- Login / session ----------
export function login(email, password) {
  const user = new CognitoUser({ Username: email, Pool: pool });
  return new Promise((resolve, reject) => {
    user.authenticateUser(new AuthenticationDetails({ Username: email, Password: password }), {
      onSuccess: resolve,
      onFailure: (e) => reject(new SalusError(e.code === 'NotAuthorizedException'
        ? 'Email sau parolă greșită.' : (e.message || 'Logarea a eșuat.'))),
      newPasswordRequired: () => reject(new SalusError('Contul cere schimbarea parolei în aplicația Salus.')),
    });
  });
}

export function logout() {
  const u = pool.getCurrentUser();
  if (u) u.signOut();
  creds = null;
  identityId = null;
}

export function currentEmail() {
  const u = pool.getCurrentUser();
  return u ? u.getUsername() : null;
}

// Returns a valid ID token, refreshing it with the stored refresh token when needed.
export function idToken() {
  const u = pool.getCurrentUser();
  if (!u) return Promise.reject(new SalusError('NOT_LOGGED_IN'));
  return new Promise((resolve, reject) => {
    u.getSession((err, session) => {
      if (err || !session || !session.isValid()) return reject(new SalusError('NOT_LOGGED_IN'));
      resolve(session.getIdToken().getJwtToken());
    });
  });
}

// ---------- Salus REST ----------
async function api(method, path, { params, body } = {}) {
  const token = await idToken();
  const qs = params ? '?' + Object.entries(params).map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&') : '';
  const res = await CapacitorHttp.request({
    url: `${API}/${path}${qs}`,
    method,
    headers: { Authorization: token, 'x-company-code': 'salus-eu', Accept: 'application/json', 'Content-Type': 'application/json' },
    data: body,
    connectTimeout: 15000,
    readTimeout: 20000,
  });
  const data = typeof res.data === 'string' ? safeJson(res.data) : res.data;
  if (res.status === 401) throw new SalusError('NOT_LOGGED_IN');
  if (res.status < 200 || res.status >= 300) {
    throw new SalusError(`Salus ${res.status}: ${(data && data.message) || 'eroare'}`);
  }
  return data;
}

function safeJson(s) {
  try { return JSON.parse(s); } catch { return s; }
}

let identityId = null;

// All thermostats with their gateway, in a stable order.
export async function listThermostats() {
  const sl = await api('GET', 'occupants/slider_list');
  const gateways = (sl.data || []).filter((d) => d.type === 'gateway').map((d) => d.gateway);
  if (gateways[0]) {
    identityId = gateways[0].occupants_permissions?.receiver_occupant?.identity_id || identityId;
  }
  const details = await Promise.all(gateways.map((g) =>
    api('GET', 'occupants/slider_details', { params: { id: g.id, type: 'gateway' } })));
  const out = [];
  details.forEach((det, i) => {
    for (const it of det.data?.items || []) {
      if (it.dashboard_attributes?.type === 'device') {
        out.push({ gatewayName: gateways[i].name, gatewayCode: gateways[i].device_code, name: it.name, code: it.device_code, model: it.model });
      }
    }
  });
  return out;
}

// Current state for the given thermostat codes: { code: {temp, setpoint, running, hold, battery, online, desiredSetpoint} }
export async function readStates(codes) {
  const res = await api('POST', 'devices/device_shadows', { body: { device_codes: codes } });
  const out = {};
  for (const s of res.data?.success_list || []) {
    const p = typeof s.payload === 'string' ? JSON.parse(s.payload) : s.payload;
    const rep = p?.state?.reported?.['11']?.properties || {};
    const said = Object.values(p?.metadata?.reported?.['11']?.properties || {}).map((m) => m?.timestamp || 0);   // when it last reported, by itself
    const des = p?.state?.desired?.['11']?.properties || {};
    out[s.device_code] = {
      temp: num(rep[PROP.temp]),
      setpoint: num(rep[PROP.setpoint]),
      running: rep[PROP.running] === 1,
      hold: rep[PROP.hold],
      battery: rep[PROP.battery],
      online: rep[PROP.online] === 1 && p?.state?.reported?.connected !== 'false',
      desiredSetpoint: num(des[PROP.setSetpoint]),
      heard: said.length ? Math.max(...said) * 1000 : 0,
      updated: p?.timestamp ? new Date(p.timestamp * 1000) : new Date(),
    };
  }
  return out;
}

// ---------- What the Salus cloud really says about the ZigBee network ----------
// Only reading, and only through the three addresses this app already uses.  Nothing is sent to a gateway or a device.
// The result is meant to be looked at by someone else, so whatever says who or where is taken out first.
const HIDE = /token|passw|secret|credential|e-?mail|phone|postal|street|city|country|latitude|longitude|^lat$|^lng$|^lon$|ssid|psk|identity|user|first_?name|last_?name|occupant$|owner|avatar|image|photo|zip|post_?code|otp|pin_?code/i;
function cleaner() {
  const seen = new Map();
  const alias = (x) => { const k = x.replace(/[^0-9a-z]/gi, '').toLowerCase(); if (!seen.has(k)) seen.set(k, `#${seen.size + 1}`); return seen.get(k); };
  const text = (k, s) => {
    if (/^\s*[{[]/.test(s)) { try { return walk(JSON.parse(s), k); } catch { /* plain text */ } }
    if (/dBm/.test(s)) return `signal of the networks in reach: ${(s.match(/-\d+(?= dBm)/g) || []).join(', ')} dBm`;   // without the names of the networks, the neighbours' among them
    s = s.replace(/https?:\/\/([^\s/"]+)[^\s"]*/g, '(link $1)').replace(/[^\s@"]+@[^\s@"]+\.\w+/g, '(email)').replace(/\b\d{1,3}(\.\d{1,3}){3}\b/g, '(ip)');
    return /version|firmware/i.test(k) ? s : s.replace(/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}|([0-9a-f]{2}[:-]){5,7}[0-9a-f]{2}|[0-9a-f]{12,}/gi, alias);
  };
  const walk = (v, k = '') => {
    if (v == null || typeof v === 'boolean' || v === '') return v;
    if (HIDE.test(k) || /address|location/i.test(k) && !(typeof v === 'string' && /^[0-9a-fx:.-]{8,}$/i.test(v))) return '(ascuns)';
    if (typeof v === 'string') return text(k, v);
    if (Array.isArray(v)) return v.map((x) => walk(x, k));
    if (typeof v === 'object') return Object.fromEntries(Object.entries(v).map(([n, x]) => [text('', n), walk(x, n)]));
    return v;
  };
  return { walk, text };
}
const codesIn = (v, out = new Set()) => {
  if (Array.isArray(v)) v.forEach((x) => codesIn(x, out));
  else if (v && typeof v === 'object') for (const [k, x] of Object.entries(v)) { if (k === 'device_code' && typeof x === 'string' && x) out.add(x); else codesIn(x, out); }
  return out;
};
// Every value next to the moment it was last written: [value, seconds].
function stamped(v, meta) {
  if (v && typeof v === 'object' && !Array.isArray(v)) return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, stamped(x, meta && meta[k])]));
  return [v, (meta && !Array.isArray(meta) && meta.timestamp) || null];
}
function leaves(o, out = [], k = '') {
  if (Array.isArray(o)) out.push([k, o[0], o[1]]); else if (o && typeof o === 'object') for (const [n, x] of Object.entries(o)) leaves(x, out, n);
  return out;
}

// The network as it is now, in a short form for the page, and the whole answer (without the private parts) for sending on.
export async function network() {
  const at = Math.floor(Date.now() / 1000), list = await api('GET', 'occupants/slider_list'), errors = [];
  const gateways = (list.data || []).filter((d) => d.type === 'gateway').map((d) => d.gateway);
  const details = await Promise.all(gateways.map((g) => api('GET', 'occupants/slider_details', { params: { id: g.id, type: 'gateway' } }).catch((e) => { errors.push(`slider_details: ${e.message}`); return null; })));
  const codes = [...codesIn([list, details])], got = [], rest = [];
  const keep = (r) => { got.push(...(r.data?.success_list || [])); for (const [k, v] of Object.entries(r.data || {})) if (k !== 'success_list' && v && v.length) rest.push({ [k]: v }); };
  try { keep(await ask(codes)); } catch { for (const c of codes) { try { keep(await ask([c])); } catch (e) { errors.push(`device_shadows: ${e.message}`); } } }
  const shadows = open(got);
  const look = gateways.map((g, i) => ({ id: g.id, name: g.name || '', code: g.device_code, zc: g.coordinator_device?.device_code || '', ...gate(shadows[g.device_code], shadows[g.coordinator_device?.device_code]), known: !!details[i], devices: devicesOf(details[i]).map((d) => ({ ...d, ...node(shadows[d.code]) })) }));
  const text = () => { const c = cleaner(); return JSON.stringify({ what: 'GeoVila: what the Salus cloud says about the network. Read only.', at, asked: codes.length, slider_list: c.walk(list), slider_details: details.map((d) => c.walk(d)), shadows: c.walk(shadows), rest: c.walk(rest), errors: errors.map((e) => c.text('', e)) }, null, 1); };
  return { at, look, text };
}
// One gateway again, while something is being added to it: two small questions, nothing else.
export async function networkPeek(g) {
  const [r, det] = await Promise.all([ask([g.code, g.zc].filter(Boolean)), api('GET', 'occupants/slider_details', { params: { id: g.id, type: 'gateway' } }).catch(() => null)]);
  const shadows = open(r.data?.success_list || []);
  return { ...gate(shadows[g.code], shadows[g.zc]), devices: det && devicesOf(det) };
}
const ask = (codes) => api('POST', 'devices/device_shadows', { body: { device_codes: codes } });
const open = (got) => {
  const out = {};
  for (const s of got) {
    const p = typeof s.payload === 'string' ? safeJson(s.payload) : s.payload;
    out[s.device_code] = { said: p?.timestamp || null, reported: stamped(p?.state?.reported || {}, p?.metadata?.reported), desired: stamped(p?.state?.desired || {}, p?.metadata?.desired) };
  }
  return out;
};
const devicesOf = (det) => (det?.data?.items || []).filter((it) => it.dashboard_attributes?.type !== 'gateway' && it.device_code && it.model).map((it) => ({ name: it.name || '', code: it.device_code, model: it.model }));
// [value, moment in ms] of the first property with this name; null when Salus does not say.
const prop = (o, name) => { const x = leaves(o || {}).find((l) => l[0] === name || l[0].endsWith(':' + name)); return x && x[1] != null ? [x[1], (x[2] || 0) * 1000] : null; };
const here = (s) => { const c = s && prop(s.reported, 'connected'); return c ? String(c[0]) !== 'false' : null; };
function gate(g, zc) {
  const net = g && prop(g.reported, 'AWSNetMsg_d'), m = net && /^(\S+Z)\s+MQTT Disconnect(?:,times:(\d+))?/.exec(String(net[0])), full = g && leaves(g.reported).find((l) => l[0].endsWith(':deviceFullList')), period = zc && prop(zc.desired, 'SetPermitJoinPeriod');
  return { on: here(g), wifi: g ? prop(g.reported, 'WiFiRSSI') : null, drop: m && Date.parse(m[1]) ? [Number(m[2]) || 1, Date.parse(m[1])] : null,
    channel: zc ? prop(zc.reported, 'Channel_d')?.[0] ?? null : null, open: zc ? prop(zc.reported, 'PermitJoinState_d') : null, asked: period,
    joined: full && Array.isArray(full[1]) ? Math.max(0, full[1].length - 2) : null };   // the list holds the gateway and its own radio too
}
const node = (s) => ({ on: s ? here(s) !== false && (prop(s.reported, 'OnlineStatus_i')?.[0] ?? 1) === 1 : null, rssi: s ? prop(s.reported, 'LastMessageRSSI_d') : null, lqi: s ? prop(s.reported, 'LastMessageLQI_d') : null,
  battery: s ? prop(s.reported, 'BatteryLevel')?.[0] ?? null : null, heard: s ? Math.max(0, ...leaves(s.reported).map((l) => l[2] || 0)) * 1000 : 0 });
// What the recording service wrote down: signal readings and the moments when a gateway or a thermostat went silent and came back.
export const serviceNetwork = (from) => service('GET', '/net', { params: { from } });

function num(x100) {
  return typeof x100 === 'number' ? x100 / 100 : null;
}

// ---------- Commands (AWS IoT publish, same message the Salus app sends) ----------
let creds = null;

async function awsCreds() {
  if (creds && creds.expiration - Date.now() > 5 * 60 * 1000) return creds;
  if (!identityId) await listThermostats();
  if (!identityId) throw new SalusError('Nu am găsit identitatea AWS a contului.');
  const res = await CapacitorHttp.request({
    url: `https://cognito-identity.${REGION}.amazonaws.com/`,
    method: 'POST',
    headers: { 'Content-Type': 'application/x-amz-json-1.1', 'X-Amz-Target': 'AWSCognitoIdentityService.GetCredentialsForIdentity' },
    data: JSON.stringify({ IdentityId: identityId, Logins: { [PROVIDER]: await idToken() } }),
  });
  const data = typeof res.data === 'string' ? safeJson(res.data) : res.data;
  const c = data?.Credentials;
  if (res.status !== 200 || !c) throw new SalusError(`AWS ${res.status}: ${(data && (data.message || data.__type)) || 'fără chei'}`);
  creds = {
    accessKeyId: c.AccessKeyId,
    secretAccessKey: c.SecretKey,
    sessionToken: c.SessionToken,
    expiration: (typeof c.Expiration === 'number' ? c.Expiration * 1000 : Date.parse(c.Expiration)) || Date.now() + 30 * 60 * 1000,
  };
  return creds;
}

export async function setSetpoint(code, celsius) {
  const t = Math.round(Math.min(30, Math.max(5, celsius)) * 2) / 2;
  const topic = `$aws/things/${code}/shadow/update`;
  const path = '/topics/' + awsEncode(topic);
  const query = 'qos=1';
  const body = JSON.stringify({ state: { desired: { 11: { properties: { [PROP.setSetpoint]: Math.round(t * 100) } } } } });
  const c = await awsCreds();
  const signed = await signRequest({ method: 'POST', host: IOT_HOST, path, query, body, region: REGION, service: 'iotdata', creds: c });
  delete signed.host;
  // text/plain keeps the body byte-for-byte as signed (the native layer re-serializes JSON bodies).
  const res = await CapacitorHttp.request({
    url: `https://${IOT_HOST}${path}?${query}`,
    method: 'POST',
    headers: { ...signed, 'Content-Type': 'text/plain' },
    data: body,
  });
  if (res.status === 403) creds = null;
  if (res.status < 200 || res.status >= 300) {
    const d = typeof res.data === 'string' ? safeJson(res.data) : res.data;
    throw new SalusError(`Comanda a fost refuzată (${res.status}${d && d.message ? ': ' + d.message : ''}).`);
  }
  return t;
}

// ---------- Geovila recording service (continuous history and statistics) ----------
export const SERVICE = 'https://geovila-climate.george-garbacea.workers.dev';

function refreshToken() {
  const u = pool.getCurrentUser();
  if (!u) return Promise.reject(new SalusError('NOT_LOGGED_IN'));
  return new Promise((resolve, reject) => {
    u.getSession((err, session) => {
      if (err || !session) return reject(new SalusError('NOT_LOGGED_IN'));
      resolve(session.getRefreshToken().getToken());
    });
  });
}

async function service(method, path, { params, body } = {}) {
  const qs = params ? '?' + Object.entries(params).map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&') : '';
  const res = await CapacitorHttp.request({
    url: `${SERVICE}${path}${qs}`,
    method,
    headers: { Authorization: await idToken(), 'Content-Type': 'application/json', Accept: 'application/json' },
    data: body,
    connectTimeout: 15000,
    readTimeout: 25000,
  });
  const data = typeof res.data === 'string' ? safeJson(res.data) : res.data;
  if (res.status < 200 || res.status >= 300) throw Object.assign(new SalusError((data && data.error) || (res.status >= 500 ? 'Serverul de istoric nu răspunde acum. Istoricul tău e păstrat acolo și revine singur.' : `Serviciul nu răspunde (${res.status}).`)), { status: res.status, data });
  return data;
}

// Hands the current Salus session to the service so it can keep recording while the app is closed.
export async function registerService() {
  return service('POST', '/register', { body: { refresh_token: await refreshToken() } });
}
export const serviceStats = (from, to) => service('GET', '/stats', { params: { from, to } });
export const serviceSeries = (from, to, bucket, tz) => service('GET', '/series', { params: { from, to, bucket, tz } });

// Above this, the service brings a zone back down by itself, unless this app announced the value first.
export const LIMIT = 23.5;
export async function setTarget(codes, celsius) {
  if (celsius > LIMIT) {
    try { await service('POST', '/allow', { body: { zones: codes, target: celsius } }); }
    catch (e) {
      if (e.message === 'NOT_LOGGED_IN') throw e;
      throw new SalusError('Nu am putut anunța serviciul că treci peste 23,5°, așa că nu am trimis comanda. Încearcă din nou.');
    }
  }
  return Promise.allSettled(codes.map((c) => setSetpoint(c, celsius)));
}

// Session details for the home-screen widget (it refreshes the Salus session on its own).
export async function widgetCreds() {
  const u = pool.getCurrentUser();
  if (!u) throw new SalusError('NOT_LOGGED_IN');
  const token = await refreshToken();
  let deviceKey = '';
  try { deviceKey = localStorage.getItem(`CognitoIdentityServiceProvider.${CLIENT_ID}.${u.getUsername()}.deviceKey`) || ''; } catch { /* none */ }
  return { refreshToken: token, deviceKey };
}

// Rooms, bookings, calendars, guests (see geovila-service/src/rental.js)
export const house = (path, body) => service(body ? 'POST' : 'GET', '/house' + path, { body });
