// Geovila Climate – recording service (Cloudflare Worker + SQLite Durable Object).
// Every 5 minutes it reads the four Salus thermostats and stores one row per zone.
// No password is stored: the phone app hands over its Salus session (refresh token) after login.
// Only the Salus account that registered first can read the data.
import { DurableObject } from 'cloudflare:workers';

const REGION = 'eu-central-1';
const USER_POOL_ID = 'eu-central-1_XGRz3CgoY';
const CLIENT_ID = '4pk5efh3v84g5dav43imsv4fbj';
const ISSUER = `https://cognito-idp.${REGION}.amazonaws.com/${USER_POOL_ID}`;
const API = 'https://service-api.eu.premium.salusconnect.io/api/v1';
const STEP = 5 * 60 * 1000;
const P = 'ep9:sIT600TH:';

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'Authorization, Content-Type',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
};
const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json', ...CORS } });

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') return new Response(null, { headers: CORS });
    return env.RECORDER.get(env.RECORDER.idFromName('main')).fetch(request);
  },
  async scheduled(event, env, ctx) {
    ctx.waitUntil(env.RECORDER.get(env.RECORDER.idFromName('main')).tick());
  },
};

// ---------- JWT (Cognito ID token) ----------
const b64url = (s) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(s.length / 4) * 4, '=')), (c) => c.charCodeAt(0));
const b64json = (s) => JSON.parse(new TextDecoder().decode(b64url(s)));
let jwks = null;

async function verifyIdToken(token) {
  const parts = (token || '').split('.');
  if (parts.length !== 3) throw new Error('token lipsă sau invalid');
  const header = b64json(parts[0]);
  const claims = b64json(parts[1]);
  if (!jwks || !jwks.find((k) => k.kid === header.kid)) {
    const r = await fetch(`${ISSUER}/.well-known/jwks.json`);
    jwks = (await r.json()).keys;
  }
  const jwk = jwks.find((k) => k.kid === header.kid);
  if (!jwk) throw new Error('cheie necunoscută');
  const key = await crypto.subtle.importKey('jwk', jwk, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['verify']);
  const ok = await crypto.subtle.verify('RSASSA-PKCS1-v1_5', key, b64url(parts[2]), new TextEncoder().encode(parts[0] + '.' + parts[1]));
  if (!ok) throw new Error('semnătură invalidă');
  if (claims.iss !== ISSUER || claims.aud !== CLIENT_ID || claims.token_use !== 'id') throw new Error('token pentru alt serviciu');
  if (claims.exp * 1000 < Date.now()) throw new Error('token expirat');
  return claims;
}

export class Recorder extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.sql = ctx.storage.sql;
    this.sql.exec(`CREATE TABLE IF NOT EXISTS samples (zone TEXT NOT NULL, ts INTEGER NOT NULL, temp REAL, setp REAL, run INTEGER, online INTEGER, PRIMARY KEY (zone, ts)) WITHOUT ROWID`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS kv (k TEXT PRIMARY KEY, v TEXT)`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS zones (code TEXT PRIMARY KEY, name TEXT, gateway TEXT)`);
  }

  get(k) { const r = this.sql.exec('SELECT v FROM kv WHERE k = ?', k).toArray()[0]; return r ? r.v : null; }
  set(k, v) { this.sql.exec('INSERT INTO kv (k, v) VALUES (?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v', k, String(v)); }

  // ---------- Salus ----------
  async idToken() {
    const cached = this.get('id_token');
    if (cached && Number(this.get('id_exp')) - Date.now() > 5 * 60 * 1000) return cached;
    const refresh = this.get('refresh_token');
    if (!refresh) throw new Error('Aplicația nu a conectat încă serviciul.');
    const r = await fetch(`https://cognito-idp.${REGION}.amazonaws.com/`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-amz-json-1.1', 'X-Amz-Target': 'AWSCognitoIdentityProviderService.InitiateAuth' },
      body: JSON.stringify({ AuthFlow: 'REFRESH_TOKEN_AUTH', ClientId: CLIENT_ID, AuthParameters: { REFRESH_TOKEN: refresh } }),
    });
    const d = await r.json();
    const tok = d && d.AuthenticationResult && d.AuthenticationResult.IdToken;
    if (!tok) throw new Error(`Sesiunea Salus a expirat (${(d && (d.__type || d.message)) || r.status}). Deschide aplicația ca să o reînnoiești.`);
    this.set('id_token', tok);
    this.set('id_exp', b64json(tok.split('.')[1]).exp * 1000);
    return tok;
  }

  async salus(method, path, body) {
    const r = await fetch(`${API}/${path}`, {
      method,
      headers: { Authorization: await this.idToken(), 'x-company-code': 'salus-eu', Accept: 'application/json', 'Content-Type': 'application/json' },
      body: body ? JSON.stringify(body) : undefined,
    });
    if (!r.ok) throw new Error(`Salus ${r.status} la ${path.split('?')[0]}`);
    return r.json();
  }

  async loadZones() {
    const sl = await this.salus('GET', 'occupants/slider_list');
    const gateways = (sl.data || []).filter((d) => d.type === 'gateway').map((d) => d.gateway);
    const found = [];
    for (const g of gateways) {
      const det = await this.salus('GET', `occupants/slider_details?id=${encodeURIComponent(g.id)}&type=gateway`);
      for (const it of (det.data && det.data.items) || []) {
        if (it.dashboard_attributes && it.dashboard_attributes.type === 'device') found.push({ code: it.device_code, name: it.name, gateway: g.name });
      }
    }
    if (found.length) {
      this.sql.exec('DELETE FROM zones');
      for (const z of found) this.sql.exec('INSERT INTO zones (code, name, gateway) VALUES (?, ?, ?)', z.code, z.name, z.gateway);
      this.set('zones_at', Date.now());
    }
  }

  async tick() {
    try {
      if (!this.get('refresh_token')) return;
      if (Date.now() - Number(this.get('zones_at') || 0) > 24 * 3600 * 1000) await this.loadZones();
      const zones = this.sql.exec('SELECT code FROM zones').toArray().map((z) => z.code);
      if (!zones.length) throw new Error('Nu am găsit termostate.');
      const res = await this.salus('POST', 'devices/device_shadows', { device_codes: zones });
      const ts = Math.floor(Date.now() / STEP) * STEP;
      let n = 0;
      for (const s of (res.data && res.data.success_list) || []) {
        const p = typeof s.payload === 'string' ? JSON.parse(s.payload) : s.payload;
        const rep = (((p || {}).state || {}).reported || {});
        const pr = (rep['11'] || {}).properties || {};
        const temp = pr[P + 'LocalTemperature_x100'], setp = pr[P + 'HeatingSetpoint_x100'];
        if (typeof temp !== 'number') continue;
        const online = pr['ep9:sZDOInfo:OnlineStatus_i'] === 1 && rep.connected !== 'false' ? 1 : 0;
        this.sql.exec('INSERT OR REPLACE INTO samples (zone, ts, temp, setp, run, online) VALUES (?, ?, ?, ?, ?, ?)',
          s.device_code, ts, temp / 100, typeof setp === 'number' ? setp / 100 : null, pr[P + 'RunningState'] === 1 ? 1 : 0, online);
        n++;
      }
      this.set('last_ok', Date.now());
      this.set('last_error', '');
      return n;
    } catch (e) {
      this.set('last_error', `${new Date().toISOString()} ${e.message}`);
      this.set('last_error_at', Date.now());
    }
  }

  // ---------- HTTP ----------
  async fetch(request) {
    const url = new URL(request.url);
    try {
      if (url.pathname === '/') return json({ ok: true, service: 'geovila-climate', connected: !!this.get('owner') });

      const claims = await verifyIdToken(request.headers.get('Authorization')).catch((e) => { throw Object.assign(e, { status: 401 }); });
      const owner = this.get('owner');

      if (url.pathname === '/register' && request.method === 'POST') {
        if (owner && owner !== claims.sub) return json({ error: 'Serviciul aparține altui cont.' }, 403);
        const body = await request.json();
        if (!body.refresh_token) return json({ error: 'refresh_token lipsă' }, 400);
        if (!owner) this.set('owner', claims.sub);
        this.set('refresh_token', body.refresh_token);
        this.set('id_token', ''); this.set('id_exp', 0);
        await this.tick();
        return json(this.status());
      }

      if (!owner || owner !== claims.sub) return json({ error: 'Acces interzis.' }, 403);
      if (url.pathname === '/status') return json(this.status());

      const now = Date.now();
      const from = Number(url.searchParams.get('from')) || now - 24 * 3600 * 1000;
      const to = Number(url.searchParams.get('to')) || now;

      if (url.pathname === '/stats') return json({ from, to, step: STEP, zones: this.zoneList(), stats: this.stats(from, to) });
      if (url.pathname === '/series') {
        const bucket = Math.max(STEP, Number(url.searchParams.get('bucket')) || STEP);
        const tz = Number(url.searchParams.get('tz')) || 0; // minutes east of UTC, for day-aligned buckets
        return json({ from, to, bucket, zones: this.zoneList(), rows: this.series(from, to, bucket, tz * 60000) });
      }
      return json({ error: 'Nu există.' }, 404);
    } catch (e) {
      return json({ error: e.message }, e.status || 500);
    }
  }

  zoneList() { return this.sql.exec('SELECT code, name, gateway FROM zones').toArray(); }

  status() {
    const c = this.sql.exec('SELECT COUNT(*) n, MIN(ts) first, MAX(ts) last FROM samples').toArray()[0];
    return { connected: !!this.get('refresh_token'), samples: c.n, first: c.first, last: c.last, lastOk: Number(this.get('last_ok')) || null, lastError: this.get('last_error') || '', zones: this.zoneList() };
  }

  stats(from, to) {
    const rows = this.sql.exec(STATS_SQL, from, to).toArray();
    const starts = this.sql.exec(STARTS_SQL, from, to).toArray();
    const expected = Math.max(1, Math.floor((Math.min(to, Date.now()) - from) / STEP));
    return rows.map((r) => ({ ...r, starts: (starts.find((s) => s.zone === r.zone) || {}).starts || 0, coverage: Math.min(1, r.n / expected) }));
  }

  series(from, to, bucket, tzMs) {
    return this.sql.exec(SERIES_SQL, tzMs, bucket, bucket, tzMs, from, to).toArray();
  }
}

export const STATS_SQL = `SELECT zone, COUNT(*) n, SUM(run) * 5 heatMin, AVG(temp) avgTemp, MIN(temp) minTemp, MAX(temp) maxTemp,
  AVG(setp) avgSet, AVG(CASE WHEN run = 1 THEN setp END) avgSetHeating, AVG(CASE WHEN run = 1 THEN temp END) avgTempHeating,
  MIN(ts) first, MAX(ts) last FROM samples WHERE ts >= ? AND ts < ? GROUP BY zone`;
export const STARTS_SQL = `SELECT zone, COUNT(*) starts FROM (
  SELECT zone, run, LAG(run, 1, 0) OVER (PARTITION BY zone ORDER BY ts) prev FROM samples WHERE ts >= ? AND ts < ?
) WHERE run = 1 AND prev = 0 GROUP BY zone`;
export const SERIES_SQL = `SELECT zone, ((ts + ?) / ?) * ? - ? t, AVG(temp) temp, AVG(setp) setp, SUM(run) * 5 heatMin, COUNT(*) n
  FROM samples WHERE ts >= ? AND ts < ? GROUP BY zone, t ORDER BY t`;
