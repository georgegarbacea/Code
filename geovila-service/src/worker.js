// Geovila Climate – recording service (Cloudflare Worker + SQLite Durable Object).
// Every 5 minutes it reads the four Salus thermostats and stores one row per zone.
// No password is stored: the phone app hands over its Salus session (refresh token) after login.
// Only the Salus account that registered first can read the data.
// It also enforces a ceiling: a zone set above LIMIT (at the thermostat or in the Salus app) is brought
// back to LIMIT, unless the Geovila app announced that value first (POST /allow).
import { DurableObject } from 'cloudflare:workers';
import { signRequest, awsEncode } from './sigv4.js'; // same file as geovila-termo/src/sigv4.js
import * as rental from './rental.js'; // rooms, bookings, calendars, automatic heating, the guests' page

const REGION = 'eu-central-1';
const USER_POOL_ID = 'eu-central-1_XGRz3CgoY';
const CLIENT_ID = '4pk5efh3v84g5dav43imsv4fbj';
const ISSUER = `https://cognito-idp.${REGION}.amazonaws.com/${USER_POOL_ID}`;
const API = 'https://service-api.eu.premium.salusconnect.io/api/v1';
const STEP = 5 * 60 * 1000;
const P = 'ep9:sIT600TH:';
const IOT_HOST = 'a24u3z7zzwrtdl-ats.iot.eu-central-1.amazonaws.com';
const LIMIT = 23.5;
const MAX = 30;
const ALLOW_GRACE = 10 * 60 * 1000; // time for a permitted value to reach the thermostat

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'Authorization, Content-Type',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
};
const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json', ...CORS } });

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') return new Response(null, { headers: CORS });
    try { return await env.RECORDER.get(env.RECORDER.idFromName('main')).fetch(request); }
    catch (e) {   // the recorder could not even start: the free plan's daily allowance is used up, or Cloudflare has a problem
      return json({ error: /exceed|limit|quota/i.test(e.message || '') ? 'Serverul a ajuns la limita gratuită de azi. Istoricul e păstrat; revine singur după ora 02:00.' : 'Serverul de istoric nu răspunde acum. Istoricul e păstrat.' }, 503);
    }
  },
  async scheduled(event, env, ctx) {
    ctx.waitUntil(env.RECORDER.get(env.RECORDER.idFromName('main')).run());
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
    this.sql.exec(`CREATE TABLE IF NOT EXISTS allowed (zone TEXT PRIMARY KEY, target REAL NOT NULL, ts INTEGER NOT NULL)`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS limit_events (id INTEGER PRIMARY KEY AUTOINCREMENT, zone TEXT NOT NULL, ts INTEGER NOT NULL, from_t REAL, to_t REAL, ok INTEGER DEFAULT 0)`);
    // code = the zone's thermostat; kind = w: the gateway's Wi-Fi (dBm), z: ZigBee (dBm), q: ZigBee quality, g / t: gateway / thermostat reachable (1) or not (0), o: the same from before the two were told apart, d: short break of the gateway's internet
    this.sql.exec(`CREATE TABLE IF NOT EXISTS net (code TEXT NOT NULL, kind TEXT NOT NULL, ts INTEGER NOT NULL, v INTEGER, PRIMARY KEY (code, kind, ts)) WITHOUT ROWID`);
    rental.setup(this);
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
    const who = gateways.map((g) => g.occupants_permissions && g.occupants_permissions.receiver_occupant && g.occupants_permissions.receiver_occupant.identity_id).find(Boolean);
    if (who) this.set('identity_id', who);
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

  // ---------- ceiling ----------
  async awsCreds() {
    if (this.creds && this.creds.expiration - Date.now() > 5 * 60 * 1000) return this.creds;
    if (!this.get('identity_id')) await this.loadZones();
    const identity = this.get('identity_id');
    if (!identity) throw new Error('Nu am găsit identitatea AWS a contului.');
    const r = await fetch(`https://cognito-identity.${REGION}.amazonaws.com/`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-amz-json-1.1', 'X-Amz-Target': 'AWSCognitoIdentityService.GetCredentialsForIdentity' },
      body: JSON.stringify({ IdentityId: identity, Logins: { [ISSUER.slice(8)]: await this.idToken() } }),
    });
    const c = ((await r.json()) || {}).Credentials;
    if (!r.ok || !c) throw new Error(`AWS ${r.status}: fără chei`);
    this.creds = {
      accessKeyId: c.AccessKeyId, secretAccessKey: c.SecretKey, sessionToken: c.SessionToken,
      expiration: (typeof c.Expiration === 'number' ? c.Expiration * 1000 : Date.parse(c.Expiration)) || Date.now() + 30 * 60 * 1000,
    };
    return this.creds;
  }

  async publishSetpoint(code, celsius) {
    const path = '/topics/' + awsEncode(`$aws/things/${code}/shadow/update`);
    const body = JSON.stringify({ state: { desired: { 11: { properties: { [P + 'SetHeatingSetpoint_x100']: Math.round(celsius * 100) } } } } });
    const signed = await signRequest({ method: 'POST', host: IOT_HOST, path, query: 'qos=1', body, region: REGION, service: 'iotdata', creds: await this.awsCreds() });
    delete signed.host;
    const r = await fetch(`https://${IOT_HOST}${path}?qos=1`, { method: 'POST', headers: { ...signed, 'Content-Type': 'text/plain' }, body });
    if (r.status === 403) this.creds = null;
    if (!r.ok) throw new Error(`Comanda a fost refuzată (${r.status}).`);
  }

  // The highest value accepted for a zone right now.
  cap(zone) {
    const a = this.sql.exec('SELECT target FROM allowed WHERE zone = ?', zone).toArray()[0];
    return Math.max(LIMIT, a ? a.target : 0);
  }

  // readings: [{ zone, setp, online }]
  async enforceLimit(readings) {
    let error = '';
    for (const { zone, setp, online } of readings) {
      if (typeof setp !== 'number' || !online) continue;
      // Back at or under the ceiling: the permission has been used up.
      if (setp <= LIMIT) this.sql.exec('DELETE FROM allowed WHERE zone = ? AND ts < ?', zone, Date.now() - ALLOW_GRACE);
      const cap = this.cap(zone);
      if (setp <= cap) { this.sql.exec('UPDATE limit_events SET ok = 1 WHERE zone = ? AND ok = 0', zone); continue; }
      try {
        await this.publishSetpoint(zone, cap);
        // One entry for each raise, even if the command has to be repeated.
        const open = this.sql.exec('SELECT id FROM limit_events WHERE zone = ? AND ok = 0 AND from_t = ?', zone, setp).toArray()[0];
        if (!open) this.sql.exec('INSERT INTO limit_events (zone, ts, from_t, to_t) VALUES (?, ?, ?, ?)', zone, Date.now(), setp, cap);
      } catch (e) { error = `${new Date().toISOString()} ${e.message}`; }
    }
    this.set('limit_error', error);
  }

  allow(body) {
    const t = Number(body && body.target);
    const known = this.zoneList().map((z) => z.code);
    const codes = ((body && body.zones) || []).filter((c) => known.includes(c));
    if (!(t > LIMIT && t <= MAX) || !codes.length || codes.length !== body.zones.length) return false;
    for (const c of codes) this.sql.exec('INSERT INTO allowed (zone, target, ts) VALUES (?, ?, ?) ON CONFLICT(zone) DO UPDATE SET target = excluded.target, ts = excluded.ts', c, t, Date.now());
    return true;
  }

  // Every 5 minutes: the thermostats, then the booking calendars (a slow site must not delay the heating).
  async run() { await this.tick(); await this.network(); await rental.syncFeeds(this); }

  async tick() {
    try {
      if (!this.get('refresh_token')) return;
      if (Date.now() - Number(this.get('zones_at') || 0) > 24 * 3600 * 1000) await this.loadZones();
      const zones = this.sql.exec('SELECT code FROM zones').toArray().map((z) => z.code);
      if (!zones.length) throw new Error('Nu am găsit termostate.');
      const res = await this.salus('POST', 'devices/device_shadows', { device_codes: zones });
      const ts = Math.floor(Date.now() / STEP) * STEP;
      let n = 0;
      const readings = [];
      for (const s of (res.data && res.data.success_list) || []) {
        const p = typeof s.payload === 'string' ? JSON.parse(s.payload) : s.payload;
        const rep = (((p || {}).state || {}).reported || {});
        const pr = (rep['11'] || {}).properties || {};
        const temp = pr[P + 'LocalTemperature_x100'], setp = pr[P + 'HeatingSetpoint_x100'];
        if (typeof temp !== 'number') continue;
        const online = pr['ep9:sZDOInfo:OnlineStatus_i'] === 1 && rep.connected !== 'false' ? 1 : 0;
        this.sql.exec('INSERT OR REPLACE INTO samples (zone, ts, temp, setp, run, online) VALUES (?, ?, ?, ?, ?, ?)',
          s.device_code, ts, temp / 100, typeof setp === 'number' ? setp / 100 : null, pr[P + 'RunningState'] === 1 ? 1 : 0, online);
        readings.push({ zone: s.device_code, setp: typeof setp === 'number' ? setp / 100 : null, online });
        n++;
      }
      this.set('last_ok', Date.now());
      this.set('last_error', '');
      await this.enforceLimit(readings);
      await rental.automate(this, readings);
      return n;
    } catch (e) {
      this.set('last_error', `${new Date().toISOString()} ${e.message}`);
      this.set('last_error_at', Date.now());
    }
  }

  // Diagnostics: how well the gateways and thermostats are heard. Reads only, stores only what changed, and never gets in the way of the heating.
  async network() {
    try {
      const zones = this.zoneList().map((z) => z.code);
      if (!this.get('refresh_token') || !zones.length) return;
      if (!this.get('net_since')) {   // what was already recorded, once
        this.sql.exec(`INSERT OR IGNORE INTO net (code, kind, ts, v) SELECT zone, 'o', ts, online FROM (SELECT zone, ts, online, LAG(online, 1, 1) OVER (PARTITION BY zone ORDER BY ts) prev FROM samples) WHERE online <> prev`);
        for (const code of zones) { const l = this.sql.exec(`SELECT v FROM net WHERE code = ? AND kind = 'o' ORDER BY ts DESC LIMIT 1`, code).toArray()[0]; if (l && l.v === 0) this.sql.exec(`INSERT OR IGNORE INTO net (code, kind, ts, v) VALUES (?, 'o', ?, 1)`, code, Date.now()); }   // from here on 'g' and 't' tell it
        this.set('net_since', Date.now());
      }
      const gateway = (code) => code.split('-').slice(0, 2).join('-');   // SAWZ600GW-<mac>-IT700TX-<id>
      const res = await this.salus('POST', 'devices/device_shadows', { device_codes: [...new Set([...zones.map(gateway), ...zones])] });
      const said = {};
      for (const s of (res.data && res.data.success_list) || []) {
        const p = typeof s.payload === 'string' ? JSON.parse(s.payload) : s.payload, rep = ((p || {}).state || {}).reported || {}, meta = ((p || {}).metadata || {}).reported || {}, all = {};
        for (const [k, x] of Object.entries(rep)) if (x && x.properties) for (const [n, v] of Object.entries(x.properties)) all[n.split(':').pop()] = [v, ((((meta[k] || {}).properties || {})[n] || {}).timestamp || 0) * 1000];
        said[s.device_code] = { all, connected: String(rep.connected) !== 'false' };
      }
      for (const code of zones) {
        const g = said[gateway(code)], t = said[code], on = (k, v) => this.note(code, k, Date.now(), v ? 1 : 0, true);
        if (g) {
          on('g', g.connected);
          if (g.all.WiFiRSSI) this.note(code, 'w', g.all.WiFiRSSI[1], g.all.WiFiRSSI[0]);
          const m = /^(\S+Z)\s+MQTT Disconnect(?:,times:(\d+))?/.exec(String((g.all.AWSNetMsg_d || [''])[0]));
          if (m) this.note(code, 'd', Date.parse(m[1]), Number(m[2]) || 1);
        }
        if (t) {
          if (!g || g.connected) on('t', t.connected && (t.all.OnlineStatus_i || [1])[0] === 1);   // behind a silent gateway nothing is known about it
          if (t.all.LastMessageRSSI_d) this.note(code, 'z', t.all.LastMessageRSSI_d[1], t.all.LastMessageRSSI_d[0]);
          if (t.all.LastMessageLQI_d) this.note(code, 'q', t.all.LastMessageLQI_d[1], t.all.LastMessageLQI_d[0]);
        }
      }
      this.set('net_error', '');
    } catch (e) { try { this.set('net_error', `${new Date().toISOString()} ${e.message}`); } catch { /* the day's allowance is used up */ } }
  }
  // A reading is kept once, at the moment Salus wrote it; a state (reachable or not) only when it changes, and the first one only if it is bad.
  note(code, kind, ts, v, state = false) {
    if (!(ts > 0) || typeof v !== 'number') return;
    const last = this.sql.exec('SELECT ts, v FROM net WHERE code = ? AND kind = ? ORDER BY ts DESC LIMIT 1', code, kind).toArray()[0];
    if (state ? (last ? last.v === v : v === 1) : last && last.ts >= ts) return;
    this.sql.exec('INSERT OR REPLACE INTO net (code, kind, ts, v) VALUES (?, ?, ?, ?)', code, kind, ts, v);
    this.sql.exec('DELETE FROM net WHERE code = ? AND kind = ? AND ts < ?', code, kind, Date.now() - 180 * 24 * 3600 * 1000);
  }

  // Fresh states for the guests' page, asked from Salus at most every 20 seconds: { code: { temp, setp, run, online } }
  async liveStates() {
    if (this.live && Date.now() - this.live.at < 20000) return this.live.z;
    const res = await this.salus('POST', 'devices/device_shadows', { device_codes: this.zoneList().map((z) => z.code) });
    const z = {};
    for (const s of (res.data && res.data.success_list) || []) {
      const p = typeof s.payload === 'string' ? JSON.parse(s.payload) : s.payload, rep = (((p || {}).state || {}).reported || {}), pr = (rep['11'] || {}).properties || {};
      const v = (k) => (typeof pr[P + k] === 'number' ? pr[P + k] / 100 : null);
      z[s.device_code] = { temp: v('LocalTemperature_x100'), setp: v('HeatingSetpoint_x100'), run: pr[P + 'RunningState'] === 1, online: pr['ep9:sZDOInfo:OnlineStatus_i'] === 1 && rep.connected !== 'false' };
    }
    this.live = { at: Date.now(), z };
    return z;
  }

  // ---------- HTTP ----------
  async fetch(request) {
    const url = new URL(request.url);
    try {
      if (url.pathname === '/') return json({ ok: true, service: 'geovila-climate', connected: !!this.get('owner') });
      const pub = await rental.open(this, url.pathname, request, url, request.headers.get('CF-Connecting-IP') || '');
      if (pub) return pub;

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
      if (url.pathname === '/allow' && request.method === 'POST') {
        return this.allow(await request.json()) ? json({ ok: true }) : json({ error: 'Zonă sau temperatură nevalidă.' }, 400);
      }

      const mine = await rental.owner(this, url.pathname, request, url);
      if (mine) return mine;

      const now = Date.now();
      const from = Number(url.searchParams.get('from')) || now - 24 * 3600 * 1000;
      const to = Number(url.searchParams.get('to')) || now;

      if (url.pathname === '/stats') return json({ from, to, step: STEP, zones: this.zoneList(), stats: this.once(`stats ${Math.floor(from / STEP)} ${Math.floor(to / STEP)}`, () => this.stats(from, to)) });
      if (url.pathname === '/series') {
        const bucket = Math.max(STEP, Number(url.searchParams.get('bucket')) || STEP);
        const tz = Number(url.searchParams.get('tz')) || 0; // minutes east of UTC, for day-aligned buckets
        return json({ from, to, bucket, zones: this.zoneList(), rows: this.once(`series ${Math.floor(from / STEP)} ${Math.floor(to / STEP)} ${bucket} ${tz}`, () => this.series(from, to, bucket, tz * 60000)) });
      }
      if (url.pathname === '/net') return json({ from, since: Number(this.get('net_since')) || null, error: this.get('net_error') || '', zones: this.zoneList(), rows: this.once(`net ${Math.floor(from / STEP)}`, () => this.sql.exec(NET_SQL, from).toArray()) });
      return json({ error: 'Nu există.' }, 404);
    } catch (e) {
      return json({ error: e.message, ...(e.extra || {}) }, e.status || 500);
    }
  }

  // The same question within five minutes has the same answer: nothing new was recorded, so nothing is read again.
  once(key, make) {
    this.kept = this.kept || new Map();
    const k = `${key} ${this.get('last_ok')}`, have = this.kept.get(k);
    if (have) return have;
    const v = make();
    if (this.kept.size >= 24) this.kept.delete(this.kept.keys().next().value);
    this.kept.set(k, v);
    return v;
  }

  // Counting goes through the whole history, so once a day is enough.
  counted() {
    if (Date.now() - Number(this.get('count_at') || 0) > 24 * 3600 * 1000) {
      const c = this.sql.exec('SELECT COUNT(*) n, MIN(ts) first FROM samples').toArray()[0];
      this.set('count_n', c.n); this.set('count_first', c.first || ''); this.set('count_at', Date.now());
    }
    return { n: Number(this.get('count_n')) || 0, first: Number(this.get('count_first')) || null };
  }

  zoneList() { return this.sql.exec('SELECT code, name, gateway FROM zones').toArray(); }

  status() {
    const c = this.counted(), last = this.sql.exec('SELECT MAX((SELECT MAX(ts) FROM samples WHERE zone = code)) t FROM zones').toArray()[0];
    return { connected: !!this.get('refresh_token'), samples: c.n, first: c.first, last: last ? last.t : null, lastOk: Number(this.get('last_ok')) || null, lastError: this.get('last_error') || '', zones: this.zoneList(),
      limit: LIMIT, limitError: this.get('limit_error') || '', allowed: this.sql.exec('SELECT zone, target FROM allowed').toArray(),
      limitEvents: this.sql.exec('SELECT zone, ts, from_t, to_t, ok FROM limit_events ORDER BY id DESC LIMIT 5').toArray() };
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

// The table is ordered by zone, then time. Naming the zones lets SQLite go straight to the period asked for;
// without them every question reads the whole history, and the free plan allows 5 million rows a day.
const MINE = 'zone IN (SELECT code FROM zones) AND';
export const STATS_SQL = `SELECT zone, COUNT(*) n, SUM(run) * 5 heatMin, AVG(temp) avgTemp, MIN(temp) minTemp, MAX(temp) maxTemp,
  AVG(setp) avgSet, AVG(CASE WHEN run = 1 THEN setp END) avgSetHeating, AVG(CASE WHEN run = 1 THEN temp END) avgTempHeating,
  MIN(ts) first, MAX(ts) last FROM samples WHERE ${MINE} ts >= ? AND ts < ? GROUP BY zone`;
export const NET_SQL = `SELECT code, kind, ts, v FROM net WHERE code IN (SELECT code FROM zones) AND kind IN ('w', 'z', 'q', 'g', 't', 'o', 'd') AND ts >= ?`;
export const STARTS_SQL = `SELECT zone, COUNT(*) starts FROM (
  SELECT zone, run, LAG(run, 1, 0) OVER (PARTITION BY zone ORDER BY ts) prev FROM samples WHERE ${MINE} ts >= ? AND ts < ?
) WHERE run = 1 AND prev = 0 GROUP BY zone`;
export const SERIES_SQL = `SELECT zone, ((ts + ?) / ?) * ? - ? t, AVG(temp) temp, AVG(setp) setp, SUM(run) * 5 heatMin, COUNT(*) n
  FROM samples WHERE ${MINE} ts >= ? AND ts < ? GROUP BY zone, t ORDER BY t`;
