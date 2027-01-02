// Guesthouse storage and endpoints, run inside the Recorder durable object (`rec`).
import * as H from './house.js';
import { guestPage, guestGone } from './guest.js';

const LIMIT = 23.5;
const FEED_EVERY = 30 * 60 * 1000;
const fail = (status, msg, extra) => { throw Object.assign(new Error(msg), { status, extra }); };
const str = (v, n) => (v == null ? '' : String(v).trim().slice(0, n));
const num = (v, lo, hi, d = null) => { if (v === '' || v == null) return d; const n = Number(v); return Number.isFinite(n) ? Math.min(hi, Math.max(lo, n)) : d; };
const token = () => btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(16)))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=/g, '');
const https = (u) => { try { return new URL(u).protocol === 'https:'; } catch { return false; } };

export function setup(rec) {
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS units (id TEXT PRIMARY KEY, name TEXT NOT NULL, zones TEXT NOT NULL, cap INTEGER, price REAL, in_villa INTEGER NOT NULL, sort INTEGER, ical TEXT NOT NULL, feeds TEXT NOT NULL)`);
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS bookings (id TEXT PRIMARY KEY, unit TEXT NOT NULL, start TEXT NOT NULL, end TEXT NOT NULL, name TEXT, phone TEXT, email TEXT, guests INTEGER, price REAL, paid REAL,
    source TEXT NOT NULL, type TEXT NOT NULL, status TEXT NOT NULL, notes TEXT, checkin TEXT, checkout TEXT, token TEXT NOT NULL, uid TEXT, cleaned INTEGER DEFAULT 0, created INTEGER NOT NULL, updated INTEGER NOT NULL)`);
  rec.sql.exec(`CREATE UNIQUE INDEX IF NOT EXISTS bookings_token ON bookings (token)`);
  rec.sql.exec(`CREATE INDEX IF NOT EXISTS bookings_end ON bookings (end)`);
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS tasks (id TEXT PRIMARY KEY, text TEXT NOT NULL, unit TEXT, due TEXT, done INTEGER DEFAULT 0, created INTEGER NOT NULL)`);
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS feed_state (unit TEXT NOT NULL, source TEXT NOT NULL, at INTEGER, ok INTEGER, error TEXT, n INTEGER, PRIMARY KEY (unit, source))`);
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS auto (zone TEXT PRIMARY KEY, state TEXT NOT NULL, target REAL, from_t REAL, ts INTEGER, sent INTEGER DEFAULT 0, done INTEGER DEFAULT 0)`);
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS auto_events (id INTEGER PRIMARY KEY AUTOINCREMENT, zone TEXT NOT NULL, ts INTEGER NOT NULL, state TEXT, from_t REAL, to_t REAL, who TEXT)`);
  rec.sql.exec(`CREATE TABLE IF NOT EXISTS hits (k TEXT NOT NULL, ts INTEGER NOT NULL)`);
  if (!rec.sql.exec(`SELECT id FROM units WHERE id = 'villa'`).toArray().length) {
    rec.sql.exec(`INSERT INTO units (id, name, zones, cap, price, in_villa, sort, ical, feeds) VALUES ('villa', 'Toată vila', '*', NULL, NULL, 1, 0, ?, '[]')`, token());
  }
}

// ---------- reading ----------
export function settings(rec) { let s = {}; try { s = JSON.parse(rec.get('house') || '{}'); } catch { /* defaults */ } return { ...H.DEFAULTS, ...s }; }
export function units(rec) {
  const all = rec.zoneList().map((z) => z.code);
  return rec.sql.exec('SELECT * FROM units ORDER BY sort, name').toArray().map((u) => ({
    id: u.id, name: u.name, zones: u.zones === '*' ? all : JSON.parse(u.zones).filter((c) => all.includes(c) || !all.length), allZones: u.zones === '*', cap: u.cap, price: u.price, inVilla: !!u.in_villa, sort: u.sort, ical: u.ical, feeds: JSON.parse(u.feeds),
  }));
}
const row = (b) => ({ id: b.id, unit: b.unit, start: b.start, end: b.end, name: b.name || '', phone: b.phone || '', email: b.email || '', guests: b.guests, price: b.price, paid: b.paid, source: b.source, type: b.type, status: b.status, notes: b.notes || '', checkin: b.checkin, checkout: b.checkout, token: b.token, uid: b.uid, cleaned: b.cleaned ? 1 : 0, created: b.created });
export function bookings(rec, since) { return rec.sql.exec('SELECT * FROM bookings WHERE end >= ? ORDER BY start, unit', since || '0000').toArray().map(row); }

// A limited number of calls per key in a period.
function allowHit(rec, key, max, ms) {
  const now = Date.now();
  rec.sql.exec('DELETE FROM hits WHERE ts < ?', now - 24 * 3600 * 1000);
  const n = rec.sql.exec('SELECT COUNT(*) n FROM hits WHERE k = ? AND ts > ?', key, now - ms).toArray()[0].n;
  if (n >= max) return false;
  rec.sql.exec('INSERT INTO hits (k, ts) VALUES (?, ?)', key, now);
  return true;
}

export function alerts(rec) {
  const now = Date.now(), set = settings(rec), us = units(rec), today = H.localDate(now), out = [];
  const all = bookings(rec, H.addDays(today, -15)), seen = H.visible(all, us);
  const unitName = (id) => (us.find((u) => u.id === id) || {}).name || 'Cameră';
  const zn = (code) => { const z = rec.zoneList().find((x) => x.code === code); const g = z ? z.gateway || z.name || '' : ''; return /parter/i.test(g) ? 'Parter' : /etaj/i.test(g) ? 'Etaj 1' : /mansard/i.test(g) ? 'Mansardă' : /casa\s*mica/i.test(g) ? 'Casa mică' : g || 'Zonă'; };
  const hm = (t) => new Date(t).toLocaleTimeString('ro-RO', { timeZone: H.TZ, hour: '2-digit', minute: '2-digit' });
  const T = (n) => String(Math.round(n * 10) / 10).replace('.', ',');

  // --- the house
  const lastOk = Number(rec.get('last_ok')) || 0;
  if (rec.get('refresh_token') && now - lastOk > 30 * 60 * 1000) out.push({ id: `service:${today}`, level: 'bad', title: 'Nu mai pot citi termostatele', text: (rec.get('last_error') || '').replace(/^\S+Z /, '') || 'Deschide aplicația ca să reînnoiești legătura.' });
  // one zone at a time: the newest row is found at once, without going through the history
  const one = (sql, ...a) => rec.sql.exec(sql, ...a).toArray()[0];
  const last = rec.sql.exec('SELECT code FROM zones').toArray().map((z) => one('SELECT zone, ts, temp, setp, run, online FROM samples WHERE zone = ? AND ts > ? ORDER BY ts DESC LIMIT 1', z.code, now - 30 * 60 * 1000)).filter(Boolean);
  const off = last.filter((z) => !z.online).map((z) => ({ ...z, since: (one('SELECT ts t FROM samples WHERE zone = ? AND online = 1 AND ts > ? ORDER BY ts DESC LIMIT 1', z.zone, now - 30 * 86400000) || {}).t })).filter((z) => now - (z.since || 0) > 40 * 60 * 1000);
  if (off.length > 1 && off.length === last.length) out.push({ id: `power:${Math.floor((off[0].since || 0) / 3600000)}`, level: 'bad', title: 'Toată casa e fără semnal', text: 'Poate e pană de curent sau a căzut internetul la Moieciu.' });
  else for (const z of off) out.push({ id: `offline:${z.zone}:${z.since || 0}`, level: 'warn', title: `${zn(z.zone)}: fără semnal`, text: z.since ? `Din ${new Date(z.since).toLocaleDateString('ro-RO', { timeZone: H.TZ, day: 'numeric', month: 'short' })}, ora ${hm(z.since)}. Verifică bateriile și internetul.` : 'Verifică bateriile și internetul.' });
  const warm = H.warmZones(now, all, us, set);
  for (const z of last) {
    if (!z.online) continue;
    if (z.temp < 6) out.push({ id: `frost:${z.zone}:${today}`, level: 'bad', title: `Risc de îngheț: ${zn(z.zone)}`, text: `Sunt ${T(z.temp)}° în cameră. Verifică centrala.` });
    const b = warm[z.zone];
    if (b && now > H.arriveAt(b, set) && z.temp < 18 && z.setp >= 19) out.push({ id: `cold:${z.zone}:${b.id}:${today}`, level: 'warn', title: `${zn(z.zone)}: ${T(z.temp)}° cu oaspeți în casă`, text: `Termostatul e pus pe ${T(z.setp)}°, dar camera nu s-a încălzit.` });
  }
  const bad = rec.sql.exec('SELECT zone, ts, target FROM auto WHERE done = 2').toArray();
  if (set.auto) for (const a of bad) out.push({ id: `auto:${a.zone}:${a.ts}`, level: 'warn', title: `${zn(a.zone)} n-a luat comanda automată`, text: `Trebuia pus pe ${T(a.target)}°. Pune-l din aplicație.` });

  // --- bookings
  for (const b of all.filter((x) => x.status === 'request' && x.end > today)) out.push({ id: `request:${b.id}`, level: 'info', title: `Cerere de pe site: ${b.name || 'fără nume'}`, text: `${unitName(b.unit)}, ${b.start} → ${b.end}`, booking: b.id });
  const done = new Set();
  for (const b of seen.filter((x) => H.active(x) && x.end > today)) for (const c of H.conflictsOf(b, seen, us)) {
    const k = [b.id, c.id].sort().join('|'); if (done.has(k)) continue; done.add(k);
    out.push({ id: `conflict:${k}`, level: 'bad', title: 'Două rezervări se suprapun', text: `${unitName(b.unit)} (${b.start} → ${b.end}) și ${unitName(c.unit)} (${c.start} → ${c.end})`, booking: b.id });
  }
  for (const b of seen.filter((x) => H.active(x) && x.type === 'stay')) {
    const days = H.nights(today, b.start);
    if (days === 1 || days === 0 && now < H.arriveAt(b, set)) out.push({ id: `arrive:${b.id}:${days}`, level: 'info', title: `${days ? 'Mâine' : 'Azi'} sosește ${b.name || 'un oaspete'}`, text: `${unitName(b.unit)}, de la ${b.checkin || set.checkin}${b.guests ? `, ${b.guests} persoane` : ''}`, booking: b.id });
  }
  for (const f of rec.sql.exec('SELECT * FROM feed_state WHERE ok = 0').toArray()) out.push({ id: `feed:${f.unit}:${f.source}:${today}`, level: 'warn', title: `Calendarul ${f.source === 'booking' ? 'Booking' : f.source === 'airbnb' ? 'Airbnb' : f.source} nu se mai citește`, text: `${unitName(f.unit)}: ${f.error}` });
  const rank = { bad: 0, warn: 1, info: 2 };
  return out.sort((a, b) => rank[a.level] - rank[b.level]);
}

export function house(rec) {
  const today = H.localDate(Date.now());
  const us = units(rec), all = bookings(rec, H.addDays(today, -800)), shown = new Set(H.visible(all, us).map((b) => b.id));
  return {
    today, units: us, settings: settings(rec), bookings: all.filter((b) => b.status !== 'cancelled' || b.end > H.addDays(today, -30)).map((b) => ({ ...b, hidden: !shown.has(b.id) })),
    tasks: rec.sql.exec('SELECT id, text, unit, due, done, created FROM tasks WHERE done = 0 OR created > ? ORDER BY done, due IS NULL, due, created', Date.now() - 60 * 86400000).toArray(),
    feeds: rec.sql.exec('SELECT unit, source, at, ok, error, n FROM feed_state').toArray(),
    autoEvents: rec.sql.exec('SELECT zone, ts, state, from_t, to_t, who FROM auto_events ORDER BY id DESC LIMIT 8').toArray(), autoError: rec.get('auto_error') || '',
    alerts: alerts(rec),
  };
}

// ---------- writing (owner) ----------
function saveSettings(rec, b) {
  const s = settings(rec), was = s.auto;
  for (const k of ['checkin', 'checkout']) if (k in b) { if (!H.isTime(b[k])) fail(400, 'Ora nu e bună.'); s[k] = b[k]; }
  if ('comfort' in b) s.comfort = num(b.comfort, 15, LIMIT, 21);
  if ('eco' in b) s.eco = num(b.eco, 5, 18, 12);
  if ('preheatH' in b) s.preheatH = num(b.preheatH, 0, 48, 8);
  if ('guestMin' in b) s.guestMin = num(b.guestMin, 5, 20, 16);
  for (const k of ['auto', 'guestHeat', 'siteRequests']) if (k in b) s[k] = !!b[k];
  if ('common' in b) { const known = rec.zoneList().map((z) => z.code); s.common = (Array.isArray(b.common) ? b.common : []).filter((c) => known.includes(c)); }
  for (const [k, n] of [['wifiName', 64], ['wifiPass', 64], ['phone', 30], ['arrivalRo', 3000], ['arrivalEn', 3000], ['rulesRo', 3000], ['rulesEn', 3000], ['tipsRo', 4000], ['tipsEn', 4000]]) if (k in b) s[k] = str(b[k], n);
  for (const k of ['map', 'lightsUrl']) if (k in b) { const v = str(b[k], 500); if (v && !https(v)) fail(400, 'Linkul trebuie să înceapă cu https://'); s[k] = v; }
  rec.set('house', JSON.stringify(s));
  if (s.auto && !was) rec.sql.exec('DELETE FROM auto');
}

function saveUnit(rec, b) {
  const known = rec.zoneList().map((z) => z.code);
  const name = str(b.name, 40); if (!name) fail(400, 'Pune un nume.');
  const zones = (Array.isArray(b.zones) ? b.zones : []).filter((c) => known.includes(c));
  const feeds = (Array.isArray(b.feeds) ? b.feeds : []).map((f) => ({ source: H.SOURCES.includes(f.source) ? f.source : 'altul', url: str(f.url, 1000).replace(/^webcal:/i, 'https:') })).filter((f) => f.url);
  for (const f of feeds) if (!https(f.url)) fail(400, 'Linkul de calendar trebuie să înceapă cu https://');
  if (new Set(feeds.map((f) => f.source)).size !== feeds.length) fail(400, 'Un singur calendar pentru fiecare site.');
  const cap = num(b.cap, 1, 60), price = num(b.price, 0, 1e6);
  const old = b.id ? rec.sql.exec('SELECT * FROM units WHERE id = ?', b.id).toArray()[0] : null;
  if (b.id && !old) fail(404, 'Camera nu mai există.');
  const zs = (b.id === 'villa' && (!zones.length || zones.length === known.length)) ? '*' : JSON.stringify(zones);
  if (old) rec.sql.exec('UPDATE units SET name = ?, zones = ?, cap = ?, price = ?, in_villa = ?, feeds = ? WHERE id = ?', name, zs, cap, price, b.id === 'villa' || b.inVilla !== false ? 1 : 0, JSON.stringify(feeds), b.id);
  else {
    if (rec.sql.exec('SELECT COUNT(*) n FROM units').toArray()[0].n >= 40) fail(400, 'Prea multe camere.');
    const n = (rec.sql.exec('SELECT MAX(sort) m FROM units').toArray()[0].m || 0) + 1;
    rec.sql.exec('INSERT INTO units (id, name, zones, cap, price, in_villa, sort, ical, feeds) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)', crypto.randomUUID(), name, zs, cap, price, b.inVilla === false ? 0 : 1, n, token(), JSON.stringify(feeds));
  }
  if (old) for (const f of JSON.parse(old.feeds)) if (!feeds.some((x) => x.source === f.source)) rec.sql.exec('DELETE FROM feed_state WHERE unit = ? AND source = ?', b.id, f.source);
  rec.set('feeds_at', 0);
}

function deleteUnit(rec, id) {
  if (id === 'villa') fail(400, 'Vila nu se poate șterge.');
  const today = H.localDate(Date.now());
  if (rec.sql.exec(`SELECT id FROM bookings WHERE unit = ? AND end > ? AND status != 'cancelled'`, id, today).toArray().length) fail(409, 'Camera are rezervări viitoare. Mută-le sau șterge-le întâi.');
  rec.sql.exec('DELETE FROM units WHERE id = ?', id);
  rec.sql.exec('DELETE FROM feed_state WHERE unit = ?', id);
}

function saveBooking(rec, b) {
  const us = units(rec), old = b.id ? rec.sql.exec('SELECT * FROM bookings WHERE id = ?', b.id).toArray()[0] : null;
  if (b.id && !old) fail(404, 'Rezervarea nu mai există.');
  const n = { ...(old ? row(old) : { status: 'confirmed', source: 'direct', type: 'stay', cleaned: 0 }) };
  for (const k of ['unit', 'start', 'end', 'source', 'type', 'status']) if (k in b) n[k] = b[k];
  for (const [k, l] of [['name', 80], ['phone', 30], ['email', 120], ['notes', 2000]]) if (k in b) n[k] = str(b[k], l);
  if ('guests' in b) n.guests = num(b.guests, 1, 100);
  for (const k of ['price', 'paid']) if (k in b) n[k] = num(b[k], 0, 1e7);
  for (const k of ['checkin', 'checkout']) if (k in b) n[k] = H.isTime(b[k]) ? b[k] : null;
  if ('cleaned' in b) n.cleaned = b.cleaned ? 1 : 0;
  if (!us.some((u) => u.id === n.unit) && (!old || n.unit !== old.unit)) fail(400, 'Alege camera.');
  if (!H.isDate(n.start) || !H.isDate(n.end) || n.end <= n.start) fail(400, 'Plecarea trebuie să fie după sosire.');
  if (H.nights(n.start, n.end) > 400) fail(400, 'Perioada e prea lungă.');
  if (!H.SOURCES.includes(n.source) || !H.TYPES.includes(n.type) || !['confirmed', 'request', 'cancelled'].includes(n.status)) fail(400, 'Rezervare nevalidă.');
  const moved = !old || ['unit', 'start', 'end', 'status'].some((k) => old[k] !== n[k]);
  if (moved && n.status === 'confirmed' && !b.force) {
    const clash = H.conflictsOf({ ...n, id: b.id || '' }, H.visible(bookings(rec, n.start), us), us);
    if (clash.length) fail(409, 'Se suprapune cu altă rezervare.', { conflicts: clash.map((c) => ({ id: c.id, unit: c.unit, start: c.start, end: c.end, name: c.name })) });
  }
  const id = b.id || crypto.randomUUID(), now = Date.now();
  if (old) rec.sql.exec('UPDATE bookings SET unit=?, start=?, end=?, name=?, phone=?, email=?, guests=?, price=?, paid=?, source=?, type=?, status=?, notes=?, checkin=?, checkout=?, cleaned=?, updated=? WHERE id=?',
    n.unit, n.start, n.end, n.name || '', n.phone || '', n.email || '', n.guests ?? null, n.price ?? null, n.paid ?? null, n.source, n.type, n.status, n.notes || '', n.checkin ?? null, n.checkout ?? null, n.cleaned, now, id);
  else rec.sql.exec('INSERT INTO bookings (id, unit, start, end, name, phone, email, guests, price, paid, source, type, status, notes, checkin, checkout, token, uid, cleaned, created, updated) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,NULL,?,?,?)',
    id, n.unit, n.start, n.end, n.name || '', n.phone || '', n.email || '', n.guests ?? null, n.price ?? null, n.paid ?? null, n.source, n.type, n.status, n.notes || '', n.checkin ?? null, n.checkout ?? null, token(), n.cleaned, now, now);
  return id;
}

// ---------- calendars from Booking, Airbnb ----------
export async function syncFeeds(rec, force) {
  const now = Date.now();
  if (!force && now - Number(rec.get('feeds_at') || 0) < FEED_EVERY) return;
  rec.set('feeds_at', now);
  const today = H.localDate(now);
  for (const u of units(rec)) for (const f of u.feeds) {
    try {
      const r = await fetch(f.url, { headers: { 'User-Agent': 'GeoVila-Calendar/1.0', Accept: 'text/calendar, */*' }, signal: AbortSignal.timeout(15000) });
      if (!r.ok) throw new Error(`răspuns ${r.status}`);
      const text = await r.text();
      if (text.length > 2e6) throw new Error('calendar prea mare');
      const events = H.parseIcs(text, f.source).filter((e) => e.end > H.addDays(today, -30)).slice(0, 1000);
      const known = rec.sql.exec('SELECT * FROM bookings WHERE unit = ? AND source = ? AND uid IS NOT NULL', u.id, f.source).toArray();
      for (const e of events) {
        const k = known.find((x) => x.uid === e.uid);
        if (!k) rec.sql.exec(`INSERT INTO bookings (id, unit, start, end, name, source, type, status, token, uid, created, updated) VALUES (?,?,?,?,?,?,?,'confirmed',?,?,?,?)`, crypto.randomUUID(), u.id, e.start, e.end, e.name, f.source, e.type, token(), e.uid, now, now);
        // Dates follow the site; what the owner wrote (name, phone, price) stays.
        else if (k.start !== e.start || k.end !== e.end || k.status === 'cancelled' && k.notes === AUTO_CANCEL) rec.sql.exec(`UPDATE bookings SET start = ?, end = ?, status = 'confirmed', notes = CASE WHEN notes = ? THEN '' ELSE notes END, updated = ? WHERE id = ?`, e.start, e.end, AUTO_CANCEL, now, k.id);
      }
      // Gone from the site before it started: cancelled there.
      for (const k of known) if (k.status === 'confirmed' && k.start > today && !events.some((e) => e.uid === k.uid)) rec.sql.exec(`UPDATE bookings SET status = 'cancelled', notes = CASE WHEN COALESCE(notes, '') = '' THEN ? ELSE notes END, updated = ? WHERE id = ?`, AUTO_CANCEL, now, k.id);
      rec.sql.exec('INSERT OR REPLACE INTO feed_state (unit, source, at, ok, error, n) VALUES (?, ?, ?, 1, NULL, ?)', u.id, f.source, now, events.length);
    } catch (e) {
      const old = rec.sql.exec('SELECT at FROM feed_state WHERE unit = ? AND source = ?', u.id, f.source).toArray()[0];
      rec.sql.exec('INSERT OR REPLACE INTO feed_state (unit, source, at, ok, error, n) VALUES (?, ?, ?, 0, ?, 0)', u.id, f.source, old ? old.at : null, e.name === 'TimeoutError' ? 'nu răspunde' : e.message);
    }
  }
}
const AUTO_CANCEL = 'Anulată pe site.';

// ---------- automatic heating ----------
// Acts only when a zone passes from "empty" to "guests coming" or back, so a change by hand in between stays.
export async function automate(rec, readings) {
  const set = settings(rec);
  if (!set.auto) return;
  const now = Date.now(), us = units(rec), all = bookings(rec, H.addDays(H.localDate(now), -2)), warm = H.warmZones(now, all, us, set);
  let error = '';
  for (const { zone, setp, online } of readings) {
    if (typeof setp !== 'number') continue;
    const b = warm[zone], want = b ? 'on' : 'off';
    let a = rec.sql.exec('SELECT * FROM auto WHERE zone = ?', zone).toArray()[0];
    if (!a || a.state !== want) {
      const target = b ? set.comfort : set.eco;
      const enough = b ? setp >= target : setp <= target || !a; // switching the automation on never cools the house
      rec.sql.exec('INSERT OR REPLACE INTO auto (zone, state, target, from_t, ts, sent, done) VALUES (?, ?, ?, ?, ?, 0, ?)', zone, want, target, setp, now, enough ? 1 : 0);
      if (!enough) rec.sql.exec('INSERT INTO auto_events (zone, ts, state, from_t, to_t, who) VALUES (?, ?, ?, ?, ?, ?)', zone, now, want, setp, target, b ? b.name || '' : '');
      a = { state: want, target, from_t: setp, sent: 0, done: enough ? 1 : 0 };
    }
    if (a.done || !online) continue;
    if (setp === a.target || a.sent && setp !== a.from_t) { rec.sql.exec('UPDATE auto SET done = 1 WHERE zone = ?', zone); continue; }
    if (a.sent >= 12) { rec.sql.exec('UPDATE auto SET done = 2 WHERE zone = ?', zone); continue; }
    try { await rec.publishSetpoint(zone, a.target); rec.sql.exec('UPDATE auto SET sent = sent + 1 WHERE zone = ?', zone); } catch (e) { error = e.message; }
  }
  rec.set('auto_error', error);
}

// ---------- HTTP ----------
const json = (d, status = 200, h = {}) => new Response(JSON.stringify(d), { status, headers: { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*', 'Cache-Control': 'no-store', ...h } });

// Owner endpoints; the caller has already checked the account.
export async function owner(rec, path, request, url) {
  if (path === '/house' && request.method === 'GET') return json(house(rec));
  if (path === '/alerts') return json({ alerts: alerts(rec) });
  if (path === '/house/stay') {
    const b = rec.sql.exec('SELECT * FROM bookings WHERE id = ?', url.searchParams.get('id') || '').toArray()[0];
    if (!b) fail(404, 'Rezervarea nu mai există.');
    const set = settings(rec), zs = H.zonesOf(b, units(rec), { ...set, common: [] }), from = H.arriveAt(b, set), to = Math.min(Date.now(), H.leaveAt(b, set));
    return json({ zones: to > from ? rec.stats(from, to).filter((s) => zs.includes(s.zone)) : [] });
  }
  if (request.method !== 'POST') return null;
  const b = await request.json().catch(() => fail(400, 'Date nevalide.'));
  let id;
  if (path === '/house/settings') saveSettings(rec, b);
  else if (path === '/house/unit') saveUnit(rec, b);
  else if (path === '/house/unit/delete') deleteUnit(rec, b.id);
  else if (path === '/house/booking') id = saveBooking(rec, b);
  else if (path === '/house/booking/delete') {
    const o = rec.sql.exec('SELECT uid FROM bookings WHERE id = ?', b.id || '').toArray()[0];
    if (!o) fail(404, 'Rezervarea nu mai există.');
    if (o.uid) fail(400, 'Rezervarea vine din calendarul site-ului. Anuleaz-o acolo și dispare și de aici.');
    rec.sql.exec('DELETE FROM bookings WHERE id = ?', b.id);
  } else if (path === '/house/booking/link') rec.sql.exec('UPDATE bookings SET token = ? WHERE id = ?', token(), b.id || '');
  else if (path === '/house/task') {
    if (b.id) rec.sql.exec('UPDATE tasks SET done = ?, text = COALESCE(?, text) WHERE id = ?', b.done ? 1 : 0, b.text ? str(b.text, 300) : null, b.id);
    else { const t = str(b.text, 300); if (!t) fail(400, 'Scrie ce e de făcut.'); rec.sql.exec('INSERT INTO tasks (id, text, unit, due, done, created) VALUES (?, ?, ?, ?, 0, ?)', crypto.randomUUID(), t, str(b.unit, 60) || null, H.isDate(b.due) ? b.due : null, Date.now()); }
  } else if (path === '/house/task/delete') rec.sql.exec('DELETE FROM tasks WHERE id = ?', b.id || '');
  else if (path === '/house/sync') await syncFeeds(rec, true);
  else return null;
  return json({ ok: true, id, house: house(rec) });
}

// Calendars for Booking and Airbnb, the guests' page, and what the villa's web site needs.
export async function open(rec, path, request, url, ip) {
  let m = /^\/ical\/([\w-]{20,30})\.ics$/.exec(path);
  if (m) {
    const us = units(rec), u = us.find((x) => x.ical === m[1]);
    if (!u) return new Response('Nu există.', { status: 404 });
    const from = H.addDays(H.localDate(Date.now()), -30);
    return new Response(H.buildIcs(u.name, H.busy(u.id, bookings(rec, from), us, { from, skip: url.searchParams.get('fara') || '' })), { headers: { 'Content-Type': 'text/calendar; charset=utf-8', 'Cache-Control': 'no-store' } });
  }

  m = /^\/g\/([\w-]{20,30})(\/data|\/heat)?$/.exec(path);
  if (m) {
    const r = rec.sql.exec('SELECT * FROM bookings WHERE token = ?', m[1]).toArray()[0], set = settings(rec), now = Date.now();
    const b = r && row(r);
    if (!b || b.status !== 'confirmed' || b.type === 'block' || now > H.leaveAt(b, set) + 86400000) return m[2] ? json({ error: 'gone' }, 404) : guestGone();
    if (!m[2]) return guestPage();
    const us = units(rec), u = us.find((x) => x.id === b.unit), from = H.arriveAt(b, set), to = H.leaveAt(b, set), here = now >= from - 2 * 3600000 && now < to;
    const zones = here && set.guestHeat && u ? u.zones : [];
    if (m[2] === '/heat') {
      if (request.method !== 'POST') return json({ error: 'method' }, 405);
      const q = await request.json().catch(() => ({})), t = Math.round(Number(q.target) * 2) / 2;
      if (!zones.includes(q.zone)) return json({ error: 'zone' }, 403);
      if (!(t >= set.guestMin && t <= LIMIT)) return json({ error: 'range' }, 400);
      if (!allowHit(rec, `g:${b.id}`, 8, 60000) || !allowHit(rec, `gd:${b.id}`, 150, 86400000)) return json({ error: 'slow' }, 429);
      await rec.publishSetpoint(q.zone, t);
      rec.live = null;
      return json({ ok: true, target: t });
    }
    const names = rec.zoneList(), live = zones.length ? await rec.liveStates().catch(() => ({})) : {};
    return json({
      name: b.name, unit: u ? u.name : '', start: b.start, end: b.end, checkin: b.checkin || set.checkin, checkout: b.checkout || set.checkout, guests: b.guests, here, over: now >= to,
      phone: set.phone, map: set.map, arrival: [set.arrivalRo, set.arrivalEn], rules: [set.rulesRo, set.rulesEn], tips: [set.tipsRo, set.tipsEn],
      wifi: here && set.wifiName ? { name: set.wifiName, pass: set.wifiPass } : null, lights: here && set.lightsUrl ? set.lightsUrl : '',
      min: set.guestMin, max: LIMIT, zones: zones.map((c) => ({ code: c, gateway: (names.find((z) => z.code === c) || {}).gateway || '', ...(live[c] || {}) })),
    });
  }

  if (path === '/public/availability') {
    const today = H.localDate(Date.now()), us = units(rec), all = bookings(rec, today);
    return json({ today, requests: settings(rec).siteRequests, units: us.map((u) => ({ id: u.id, name: u.name, cap: u.cap, price: u.price, busy: H.busy(u.id, all, us, { from: today }) })) });
  }
  if (path === '/public/request' && request.method === 'POST') {
    if (!settings(rec).siteRequests) return json({ error: 'Cererile de pe site nu sunt pornite.' }, 403);
    const q = await request.json().catch(() => ({}));
    if (q.website) return json({ ok: true }); // a field people do not see; only robots fill it in
    const today = H.localDate(Date.now()), us = units(rec), name = str(q.name, 80), phone = str(q.phone, 30), email = str(q.email, 120);
    if (!us.some((u) => u.id === q.unit) || !H.isDate(q.start) || !H.isDate(q.end) || q.end <= q.start || q.start < today || H.nights(q.start, q.end) > 60 || H.nights(today, q.start) > 730) return json({ error: 'Perioada nu e bună.' }, 400);
    if (!name || !/\d{6,}/.test(phone.replace(/\D/g, '')) && !/^\S+@\S+\.\S+$/.test(email)) return json({ error: 'Lasă numele și un telefon sau un e-mail.' }, 400);
    if (H.busy(q.unit, bookings(rec, today), us).some((p) => p.start < q.end && q.start < p.end)) return json({ error: 'Perioada s-a ocupat între timp.' }, 409);
    if (!allowHit(rec, `r:${ip}`, 5, 3600000) || !allowHit(rec, 'r', 100, 86400000)) return json({ error: 'Prea multe cereri. Sună-ne, te rugăm.' }, 429);
    const now = Date.now();
    rec.sql.exec(`INSERT INTO bookings (id, unit, start, end, name, phone, email, guests, source, type, status, notes, token, created, updated) VALUES (?,?,?,?,?,?,?,?,'site','stay','request',?,?,?,?)`,
      crypto.randomUUID(), q.unit, q.start, q.end, name, phone, email, num(q.guests, 1, 100), str(q.message, 1000), token(), now, now);
    return json({ ok: true });
  }
  return null;
}
