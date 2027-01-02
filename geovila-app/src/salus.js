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
