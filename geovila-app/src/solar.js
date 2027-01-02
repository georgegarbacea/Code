// Solar panels (Deye inverter): what they make now, where it goes, by day, week, month and year.
// Two ways to read them: the inverter's Wi-Fi stick, when the phone is at the house (no account), and the official API of Solarman or Deye Cloud, from anywhere.
// Both only read. The account (a hash of the password, never the password) and the numbers stay on this phone.
import { registerPlugin, CapacitorHttp } from '@capacitor/core';
import { Clipboard } from '@capacitor/clipboard';
import * as Art from './solar-art.js';

const Stick = registerPlugin('GeovilaSolar');
const MIN = 60000, DAY = 864e5;
const $sheet = document.getElementById('sheet');
const V = { r: null, err: '', busy: false, localBad: 0, seekAt: 0, near: null, joining: false, cloudAt: 0, histAt: 0, p: 'week', off: 0, sel: null, find: null, wx: null, wxAt: 0 };
let app; // helpers handed over by app.js
const cfg = () => app.store.get('solar', null) || {};
const put = (c) => app.store.set('solar', c);
const linked = () => { const c = cfg(); return !!((c.local || c.ap) && app.isNative() || c.cloud); };
export function init(a) { app = a; V.r = app.store.get('solarNow', null); }

// ---------- the inverter, through its stick ----------
const s16 = (v) => (v > 32767 ? v - 65536 : v);
// Two registers, low one first. Older inverters leave the high one at 0 also for negative numbers.
const s32 = (lo, hi) => (!hi || hi === 65535 ? s16(lo) : (hi > 32767 ? hi - 65536 : hi) * 65536 + lo);
const KIND = (t) => ([0x3, 0x300, 0x103, 0x104].includes(t) ? 'p1' : [0x5, 0x500].includes(t) ? 'p3' : [0x6, 0x7, 0x600, 0x8, 0x601].includes(t) ? 'p3hv' : [0x2, 0x200].includes(t) ? 'string' : [0x4, 0x400].includes(t) ? 'micro' : '');
const KNAME = { p1: 'Hibrid monofazat', p3: 'Hibrid trifazat', p3hv: 'Hibrid trifazat', string: 'Invertor de rețea', micro: 'Microinvertor' };
const GROUPS = { p1: [[0x46, 39], [0xA9, 22]], p3: [[0x202, 22], [0x24C, 3], [0x268, 21], [0x2A0, 37]], p3hv: [[0x202, 22], [0x24C, 3], [0x268, 21], [0x2A0, 37], [0x2D7, 4]], string: [[0x3C, 26], [0xC6, 13]], micro: [[0x3C, 26]] };
// What the house takes: as the inverter says, unless that cannot be true next to the other three (then from their sum).
function houseLoad(said, pv, batt, grid) { const sum = pv + batt + grid; return Math.max(0, said != null && said > 0 && Math.abs(said - sum) <= Math.max(400, 0.3 * Math.max(said, sum)) ? said : sum); }
export function decode(kind, regs) {
  const all = {}; for (const [k, l] of Object.entries(regs)) l.forEach((v, i) => { all[Number(k) + i] = v; });
  const r = (a) => all[a] || 0, u32 = (a) => r(a) + r(a + 1) * 65536, t = (a) => r(a) / 10, h = (a) => r(a) / 100;
  let o;
  if (kind === 'p1') {
    const pv = r(0xBA) + r(0xBB) + r(0xBC) + r(0xBD), batt = s16(r(0xBE)), grid = s16(r(0xA9));
    o = { pv, batt, grid, soc: r(0xB8), load: houseLoad(s16(r(0xB2)), pv, batt, grid), day: [t(0x6C), t(0x54), t(0x4C), t(0x4D), t(0x46), t(0x47)], total: u32(0x60) / 10 };
  } else if (kind === 'p3' || kind === 'p3hv') {
    const k = kind === 'p3hv' ? 10 : 1, pv = [0x2A0, 0x2A1, 0x2A2, 0x2A3, 0x2D7, 0x2D8, 0x2D9, 0x2DA].reduce((a, x) => a + r(x), 0) * k, batt = s16(r(0x24E)) * k, grid = s32(r(0x271), r(0x2B2));
    o = { pv, batt, grid, soc: r(0x24C), load: houseLoad(s32(r(0x27C), r(0x2B6)) + s32(r(0x26B), r(0x2C4)), pv, batt, grid), day: [t(0x211), t(0x20E), t(0x208), t(0x209), t(0x202), t(0x203)], total: u32(0x216) / 10 };
  } else {
    const pv = u32(0x50) / 10, meter = [0xC6, 0xC7, 0xC8, 0xC9, 0xCB, 0xCC, 0xCD, 0xD0].some((x) => r(x));
    let load = meter ? s32(r(0xC6), r(0xC7)) : null, grid = meter ? s32(r(0xCB), r(0xCC)) : null;
    if (meter && Math.abs(pv - grid - load) < Math.abs(pv + grid - load)) grid = -grid;             // some meters count the other way
    o = { pv, batt: null, grid, soc: null, load, day: [t(0x3C), meter ? h(0xC8) : null, meter ? h(0xD0) : null, meter ? h(0xCD) : null, null, null], total: u32(0x3F) / 10 };
  }
  if (o.pv > 3e5 || o.soc != null && o.soc > 101) throw new Error('VALUES');
  if (o.soc === 0 && !o.batt && !(o.day[4] || o.day[5])) o.soc = o.batt = null;                      // a hybrid without a battery
  return o;
}
async function readStick(l) {
  if (!l.kind) {
    const { regs } = await Stick.read({ ip: l.ip, serial: l.serial, near: !!l.near, groups: [[0, 23]] }), a = regs['0'];
    if (!a) throw new Error('NO_TYPE');
    l.kind = KIND(a[0]); if (!l.kind) throw new Error(`TYPE ${a[0]}`);
    l.rated = Math.round((l.kind === 'p1' ? a[16] + a[17] * 65536 : a[20] + a[21] * 65536) / 10); if (!(l.rated >= 300 && l.rated <= 130000) || l.kind === 'string' || l.kind === 'micro') l.rated = 0;
  }
  const { regs } = await Stick.read({ ip: l.ip, serial: l.serial, near: !!l.near, groups: GROUPS[l.kind] });
  if (GROUPS[l.kind].some(([g, n]) => g !== 0x2D7 && !regs[g])) throw new Error('VALUES');
  return { ...decode(l.kind, regs), at: Date.now(), via: 'local' };
}

// ---------- the account: Solarman Smart (globalapi.solarmanpv.com) or Deye Cloud (developer.deyecloud.com) ----------
// The two speak almost the same language: this is where they differ.
const CLOUD = {
  solarman: { name: 'Solarman Smart', url: () => 'https://globalapi.solarmanpv.com', token: '/account/v1.0/token', list: '/station/v1.0/list', now: '/station/v1.0/realTime', past: '/station/v1.0/history', ask: (g, from, to) => ({ timeType: g, startTime: from, endTime: to || from }) },
  deye: { name: 'Deye Cloud', url: (c) => `https://${c.region === 'us' ? 'us1' : 'eu1'}-developer.deyecloud.com/v1.0`, token: '/account/token', list: '/station/list', now: '/station/latest', past: '/station/history', ask: (g, from, to) => ({ granularity: g, startAt: from, ...(to ? { endAt: to } : {}) }) },
};
const cloudOf = (c) => CLOUD[c.kind] || CLOUD.deye;
async function post(c, path, data, auth) {
  const res = await CapacitorHttp.request({ url: cloudOf(c).url(c) + path, method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json', ...(auth ? { Authorization: `bearer ${c.token}` } : {}) }, data, connectTimeout: 15000, readTimeout: 25000 });
  let d = res.data; if (typeof d === 'string') try { d = JSON.parse(d); } catch { d = {}; }
  if (res.status === 401 || res.status < 300 && d && d.success === false && /token|auth/i.test(d.msg || '')) throw Object.assign(new Error(d && d.msg || 'token'), { auth: true });
  if (res.status >= 300 || !d || d.success === false) throw new Error(d && d.msg || `HTTP ${res.status}`);
  return d;
}
async function signIn(c) {
  const who = c.user.includes('@') ? { email: c.user } : { username: c.user };
  const d = await post(c, `${cloudOf(c).token}?appId=${encodeURIComponent(c.id)}&language=en`, { appSecret: c.secret, ...who, password: c.hash });
  c.token = d.accessToken || d.access_token;
  if (!c.token) throw new Error(d.msg || 'token');
}
async function call(path, data) {
  const all = cfg(), c = all.cloud;
  if (!c.token) { await signIn(c); put({ ...cfg(), cloud: c }); }
  try { return await post(c, path, data, true); } catch (e) {
    if (!e.auth) throw e;
    await signIn(c); put({ ...cfg(), cloud: c });
    return post(c, path, data, true);
  }
}
const n0 = (v) => (v == null || v === '' || !Number.isFinite(Number(v)) ? null : Number(v));
// One signed number for the grid, whose sign is not the same everywhere: the one that adds up with the house is right.
const wire = (w, own, load) => (load == null ? w : Math.abs(own + w - load) <= Math.abs(own - w - load) ? w : -w);
async function readCloud() {
  const d = await call(cloudOf(cfg().cloud).now, { stationId: cfg().cloud.station.id }), a = (v) => Math.abs(n0(v) || 0);
  const pv = n0(d.generationPower) || 0, soc = n0(d.batterySOC ?? d.batterySoc), load = n0(d.consumptionPower ?? d.usePower), has = (...k) => k.some((x) => n0(d[x]) != null);
  const batt = a(d.dischargePower) || a(d.chargePower) ? a(d.dischargePower) - a(d.chargePower) : has('batteryPower', 'chargePower', 'dischargePower') && soc != null ? n0(d.batteryPower) || 0 : null;
  const grid = a(d.purchasePower) || a(d.gridPower) ? a(d.purchasePower) - a(d.gridPower) : has('wirePower', 'purchasePower', 'gridPower') ? wire(n0(d.wirePower) || 0, pv + (batt || 0), load) : null;
  const t = n0(d.lastUpdateTime), old = V.r && V.r.day && dayKey(V.r.at) === dayKey(Date.now()) ? V.r : {};
  return { pv, batt, grid, soc, load: load ?? (grid == null ? null : Math.max(0, pv + (batt || 0) + grid)), day: old.day || null, total: old.total || null, at: t ? (t > 1e12 ? t : t * 1000) : Date.now(), via: 'cloud' };
}
const when = (x) => { const v = x.timeStamp ?? x.dateTime ?? x.timestamp ?? x.time ?? x.collectionTime ?? x.date; if (v == null) return null; const n = Number(v); if (Number.isFinite(n) && n > 1e8) return n > 1e12 ? n : n * 1000; const t = Date.parse(String(v).replace(/\//g, '-').replace(' ', 'T')); return Number.isNaN(t) ? null : t; };
const six = (x) => [n0(x.generationValue), n0(x.consumptionValue ?? x.useValue), n0(x.purchaseValue ?? x.buyValue), n0(x.gridValue), n0(x.chargeValue), n0(x.dischargeValue)];
// Days, months and today's curve. Solarman counts the last day too; Deye does not, and answers nothing when that day is in a month that has not begun.
async function history() {
  const c = cfg().cloud, api = cloudOf(c), id = c.station.id, now = new Date(), day = (k) => new Date(now.getFullYear(), now.getMonth(), now.getDate() + k), incl = c.kind === 'solarman', next = !incl && day(1).getMonth() === now.getMonth() ? day(1) : day(0);
  const ask = (g, from, to) => call(api.past, { stationId: id, ...api.ask(g, from, to) }).then((r) => r.stationDataItems || []);
  const days = app.store.get('solarDays', {}), months = app.store.get('solarMonths', {});
  const parts = [[day(-29), next], [day(-59), day(incl ? -30 : -29)]];
  for (const [a, b] of V.histAt ? parts.slice(0, 1) : parts) try {
    const l = await ask(2, iso(+a), iso(+b)), plain = l.every((x) => !x.day && when(x) == null);
    l.forEach((x, i) => { const k = x.year && x.month && x.day ? key3(x.year, x.month, x.day) : when(x) != null ? iso(when(x)) : plain ? iso(+new Date(a.getFullYear(), a.getMonth(), a.getDate() + i)) : ''; const v = six(x); if (k && v.some((y) => y != null)) days[k] = v; });
  } catch (e) { if (e.auth) throw e; }
  for (const y of V.histAt ? [now.getFullYear()] : [3, 2, 1, 0].map((k) => now.getFullYear() - k)) try { // the years before only once; one without the panels is just empty
    const to = y === now.getFullYear() ? iso(+now).slice(0, 7) : `${y}-12`;
    for (const x of await ask(3, `${y}-01`, to)) if (x.year && x.month) months[key3(x.year, x.month, 1).slice(0, 7)] = six(x);
  } catch (e) { if (e.auth) throw e; }
  app.store.set('solarDays', days); app.store.set('solarMonths', months);
  const t = days[iso(+now)]; if (t && V.r && V.r.via === 'cloud') { V.r.day = t; app.store.set('solarNow', V.r); }
  try {
    const pts = (await ask(1, iso(+now))).map((x) => [when(x), n0(x.generationPower), n0(x.consumptionPower ?? x.usePower), n0(x.batterySOC ?? x.batterySoc)]).filter((p) => p[0] && p[1] != null && dayKey(p[0]) === dayKey(+now)).sort((a, b) => a[0] - b[0]);
    if (pts.length > 2) app.store.set('solarCurve', { day: dayKey(+now), pts });
  } catch { /* today's curve then comes only from what the phone has seen */ }
  V.histAt = Date.now();
}

// ---------- reading, whichever way works ----------
const iso = (t) => { const d = new Date(t); return key3(d.getFullYear(), d.getMonth() + 1, d.getDate()); };
const key3 = (y, m, d) => `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
const dayKey = (t) => iso(t);
function keep(r) {
  V.r = r; V.err = ''; app.store.set('solarNow', r); if (!late(r)) roll(r);
  if (r.via === 'local' && r.day) { const d = app.store.get('solarDays', {}), old = d[iso(r.at)]; if (!old || r.day[0] >= (old[0] || 0)) { d[iso(r.at)] = r.day; app.store.set('solarDays', d); } }
  if (dayKey(r.at) !== dayKey(Date.now())) return;
  const c = app.store.get('solarCurve', null), cur = c && c.day === dayKey(r.at) ? c : { day: dayKey(r.at), pts: [] }, last = cur.pts[cur.pts.length - 1];
  if (!last || r.at - last[0] >= 4 * MIN) { cur.pts.push([r.at, r.pv, r.load, r.soc]); app.store.set('solarCurve', cur); }
}
const why = (e) => { const m = e && e.message || String(e); return /NO_WIFI/.test(m) ? 'Telefonul nu e pe Wi-Fi.' : /NO_STICK/.test(m) ? 'Nu mai sunt legat la stick.' : /timed? ?out|Unreachable|refused|EHOST|ENET|ConnectException|SocketTimeout|NoRoute/i.test(m) ? 'Invertorul nu răspunde.' : /TYPE|VALUES/.test(m) ? 'Invertorul răspunde, dar nu îi cunosc modelul.' : /unable to resolve|network|failed to fetch/i.test(m) ? 'Fără internet.' : m; };
// The router gives the stick another address now and then, and a stick first met through its own Wi-Fi has none yet: looked for by its number.
async function seek(serial, was) {
  if (Date.now() - V.seekAt < 10 * MIN) return '';
  V.seekAt = Date.now();
  const s = ((await Stick.find()).sticks || []).find((x) => x.serial === serial);
  return s && s.ip !== was ? s.ip : '';
}
// Next to the inverter, on the stick's own Wi-Fi.
async function joinStick(a) {
  const { ips } = await Stick.join({ serial: a.serial, pass: a.pass }); let last;
  for (const ip of ips) {
    const l = { ip, serial: a.serial, near: true, kind: a.kind, rated: a.rated };
    try { const r = await readStick(l); V.near = l; V.find = null; V.err = ''; put({ ...cfg(), ap: { serial: a.serial, pass: a.pass, kind: l.kind, rated: l.rated } }); keep(r); return; } catch (e) { last = e; }
  }
  throw Object.assign(last || new Error('timeout'), { joined: true });
}
const whyNear = (e) => { const m = e && e.message || String(e); return e && e.joined ? (/TYPE/.test(m) ? `M-am legat la stick, dar nu cunosc modelul invertorului (${m}).` : `M-am legat la Wi-Fi-ul stickului, dar el nu se lasă citit direct. Trimite-mi o poză cu mesajul acesta: ${m}`) : /OLD_ANDROID/.test(m) ? 'Merge doar pe telefoane cu Android 10 sau mai nou.' : /ARGS/.test(m) ? 'Parola are cel puțin 8 semne.' : 'Nu m-am putut lega la Wi-Fi-ul stickului. Stai lângă el și verifică parola de pe etichetă.'; };
export async function read(force) {
  const c = cfg(); if (V.busy || !linked()) return;
  V.busy = true;
  try {
    let bad = '';
    if (V.near) {
      try { keep(await readStick(V.near)); V.nearBad = 0; V.busy = false; return show(); } catch (e) { V.nearBad = (V.nearBad || 0) + 1; if (V.nearBad > 2 || /NO_STICK/.test(e.message || '')) { V.near = null; V.nearBad = 0; } bad = why(e); }
    }
    if (c.ap && !c.local && !V.near && app.isNative()) {
      try { const ip = await seek(c.ap.serial); if (ip) { const l = { ip, serial: c.ap.serial, kind: c.ap.kind, rated: c.ap.rated }, r = await readStick(l); put({ ...cfg(), local: l }); keep(r); } else bad = 'Îl văd doar lângă invertor, direct prin stick.'; } catch (e) { bad = 'Îl văd doar lângă invertor, direct prin stick.'; }
    }
    if (c.local && !V.near && app.isNative() && (force || Date.now() - V.localBad > 2 * MIN)) {
      try { const l = { ...c.local }, r = await readStick(l); if (l.kind !== c.local.kind) put({ ...cfg(), local: l }); keep(r); V.localBad = 0; } catch (e) {
        V.localBad = Date.now(); bad = why(e);
        try { const ip = /NO_WIFI/.test(e.message || '') ? '' : await seek(c.local.serial, c.local.ip); if (ip) { const l = { ...c.local, ip }; keep(await readStick(l)); put({ ...cfg(), local: l }); V.localBad = 0; bad = ''; } } catch { /* next time */ }
      }
    }
    if (c.cloud && (!c.local || V.localBad || !app.isNative()) && (force || Date.now() - V.cloudAt > 3 * MIN)) {
      V.cloudAt = Date.now();
      try { keep(await readCloud()); } catch (e) { bad = why(e); }
    }
    if (c.cloud && (force && Date.now() - V.histAt > MIN || Date.now() - V.histAt > 15 * MIN)) await history().catch((e) => { V.histAt = Date.now() - 12 * MIN; bad = bad || why(e); });
    if (bad && !(V.r && Date.now() - V.r.at < 12 * MIN)) V.err = bad;
  } finally { V.busy = false; }
  show();
}
const show = () => { if (['solar', 'home'].includes(app.state.view) && !document.body.classList.contains('locked')) app.render(); };
let turn = 0;
setInterval(() => { turn++; if (!app || document.hidden || !linked()) return; if (app.state.view === 'solar' || app.state.view === 'home' && turn % 3 === 0) read(); }, 10000);
export function opened() { V.sel = null; V.demo = false; V.step = 0; seen = {}; roll(linked() && V.r ? V.r : DEMO[0]); if (V.find !== 'busy') V.find = null; read(true); loadSun(); }

// The sun of the last two weeks and of the next days; with what the panels made, it says what tomorrow should bring.
async function loadSun() {
  if (Date.now() - V.wxAt < 3 * 3600e3) return;
  V.wxAt = Date.now();
  try {
    const p = app.place, r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}&elevation=${p.elev}&daily=shortwave_radiation_sum&past_days=14&forecast_days=3&timezone=Europe%2FBucharest`), d = (await r.json()).daily;
    V.wx = Object.fromEntries(d.time.map((t, i) => [t, d.shortwave_radiation_sum[i]])); show();
  } catch { V.wxAt = 0; }
}
function forecast() {
  if (!V.wx) return null;
  const days = app.store.get('solarDays', {}), t = iso(Date.now()), past = Object.keys(V.wx).filter((k) => k < t && V.wx[k] > 0.5 && days[k] && days[k][0] > 0);
  if (past.length < 3) return { wait: 3 - past.length };
  const k = past.reduce((a, x) => a + days[x][0], 0) / past.reduce((a, x) => a + V.wx[x], 0), at = (n) => { const x = V.wx[iso(Date.now() + n * DAY)]; return x == null ? null : x * k; };
  return { today: at(0), next: at(1), after: at(2) };
}

// ---------- words ----------
const kw = (w) => (w == null ? '–' : Math.abs(w) < 995 ? `${Math.round(Math.abs(w) / 10) * 10} W` : `${(Math.abs(w) / 1000).toFixed(Math.abs(w) < 9950 ? 2 : 1).replace('.', ',')} kW`);
const kwh = (v) => (v == null ? '–' : `${v < 100 ? app.fmt1(v) : Math.round(v).toLocaleString('ro-RO')} kWh`);
const lei = (n) => `${n < 10 ? app.fmt1(n) : Math.round(n).toLocaleString('ro-RO')} lei`;
const ON = 30; // below this, in watts, nothing flows
function sentence(r) {
  const sun = r.pv > ON, sell = r.grid != null && r.grid < -ON, buy = r.grid != null && r.grid > ON, ch = r.batt != null && r.batt < -ON, dis = r.batt != null && r.batt > ON;
  if (!sun) return dis && buy ? 'Casa merge din baterie și din rețea.' : dis ? 'Casa merge din baterie.' : buy ? 'Nu e soare. Casa merge din rețea.' : 'Panourile nu produc acum.';
  if (sell && ch) return 'Soarele duce casa, încarcă bateria și trimite în rețea.';
  if (sell) return `Soarele duce toată casa și trimite ${kw(r.grid)} în rețea.`;
  if (ch) return buy ? 'Bateria se încarcă din soare și din rețea.' : 'Soarele duce casa și încarcă bateria.';
  return buy && dis ? 'Soarele, bateria și rețeaua duc casa împreună.' : buy ? `Soarele acoperă o parte. Din rețea iei ${kw(r.grid)}.` : dis ? 'Soarele și bateria duc casa.' : r.load == null ? 'Panourile produc.' : 'Soarele duce toată casa.';
}
const ago = (t) => { const m = Math.round((Date.now() - t) / MIN); return m < 1 ? 'acum' : m < 60 ? `acum ${m} min` : m < 1440 ? `acum ${Math.round(m / 60)} h` : new Date(t).toLocaleDateString('ro-RO', { day: 'numeric', month: 'short' }); };
const I = (p) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${p}</svg>`;
const P = { sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.300 5.300l1.700 1.700M17 17l1.700 1.700M5.300 18.700 7 17M17 7l1.700-1.700"/>', home: '<path d="M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z"/>', right: '<path d="M9 6l6 6-6 6"/>', left: '<path d="M15 18l-6-6 6-6"/>', wifi: '<path d="M2.500 9a14 14 0 0 1 19 0M6 12.700a9 9 0 0 1 12 0M9.500 16.200a4 4 0 0 1 5 0M12 19.500h.01"/>', cloud: '<path d="M7 18.500a4.500 4.500 0 0 1-.600-9A6 6 0 0 1 18 10.500a4 4 0 0 1-.500 8z"/>', coin: '<circle cx="12" cy="12" r="9"/><path d="M12 7.500v9M9 10h4.500a1.800 1.800 0 0 1 0 3.500H9"/>' };
export const icon = () => I(P.sun);
const COL = { pv: '#3FDC86', load: '#F472B6', batt: '#5AB0FF', grid: '#FFC53D' }; // green: sun, yellow: grid, blue: battery, pink: what the house takes

// ---------- the picture of now: the house, the battery and the grid around the inverter, and what flows between them ----------
const LATE = 40 * MIN;                                             // the cloud is refreshed every few minutes: older than this, the inverter has stopped sending
const late = (r) => Date.now() - r.at > LATE;
function flow(r, old) {
  const f = old ? { pv: 0, batt: r.batt == null ? null : 0, grid: 0, load: 0 } : { pv: r.pv, batt: r.batt, grid: r.grid, load: r.load == null ? null : -r.load }, on = (k) => Math.abs(f[k] || 0) > ON;
  // each cable from where the energy comes to where it goes, lit in the colour of its source
  const mix = blend(f), sunGrid = f.grid > ON && -f.batt > f.pv ? [COL.pv, COL.grid].slice(f.pv > ON ? 0 : 1) : [COL.pv];
  const light = { pv: [COL.pv], batt: f.batt > 0 ? [COL.batt] : sunGrid, grid: [f.grid > 0 ? COL.grid : f.pv > ON ? COL.pv : COL.batt], load: mix };
  const way = { pv: 'M170 124V176', batt: f.batt < 0 ? 'M138 226H74Q58 226 58 242V250' : 'M58 250V242Q58 226 74 226H138', load: 'M202 226H266Q282 226 282 242V258', grid: f.grid > 0 ? 'M170 306V260' : 'M170 260V306' };
  const lines = Object.keys(way).filter((k) => f[k] != null).map((k) => `<path d="${way[k]}" fill="none" stroke="#2B3853" stroke-width="9" stroke-linecap="round"/>${on(k) ? `<path d="${way[k]}" fill="none" stroke="${light[k][0]}" stroke-width="9" stroke-linecap="round" opacity=".18"/>${Art.run(way[k], light[k], f[k])}` : ''}`).join('');
  const put3 = (x, y, art, off) => `<g transform="translate(${x} ${y})" ${off ? 'opacity=".72"' : ''}>${art}</g>`, edge = (k) => (on(k) ? light[k][0] : '');
  const say = (x, y, k, name, a = 'middle') => `<text data-n="${k}" x="${x}" y="${y}" text-anchor="${a}" font-size="16" font-weight="800" fill="${on(k) ? '#FFFFFF' : '#9AA8BF'}">${old ? '–' : kw(f[k])}</text><text x="${x}" y="${y + 16}" text-anchor="${a}" font-size="12" fill="#B4BFCE">${name}</text>`;
  const sunny = !old && r.pv > ON, pct = r.soc == null || old ? '' : `${Math.round(r.soc)}%`;
  return `<svg class="s-pic" viewBox="0 0 340 440" width="100%" role="img" aria-label="${app.esc(old ? 'Fără date noi' : sentence(r))}">${Art.defs}${sunny ? Art.sun(74, 50) : old ? '' : Art.moon(70, 46)}${lines}
    ${put3(170, 78, Art.tile(37, edge('pv')) + Art.panel(sunny, sunny), old)}${sunny ? Art.beams(r.pv) : ''}${put3(170, 234, Art.tile(20, old ? '' : '#5B6C8C') + Art.inverter(!old))}
    ${f.batt == null ? '' : put3(58, 326, Art.tile(25, edge('batt')) + Art.battery(old ? null : r.soc, on('batt') ? f.batt : 0), old)}${f.load == null ? '' : put3(282, 326, Art.tile(30, edge('load')) + Art.house(on('load')), old)}${f.grid == null ? '' : put3(170, 394, Art.tile(19, edge('grid')) + `<g transform="scale(.88)">${Art.pylon(on('grid'), on('grid') ? f.grid : 0, light.grid[0])}</g>`, old)}
    ${say(252, 66, 'pv', 'Panouri', 'start')}${f.batt == null ? '' : say(58, 380, 'batt', pct ? `${pct}${on('batt') ? f.batt > 0 ? ', se descarcă' : ', se încarcă' : ' baterie'}` : 'Baterie')}${f.load == null ? '' : say(282, 380, 'load', 'Casa')}
    ${f.grid == null ? '' : `<text x="170" y="432" text-anchor="middle" font-size="12" fill="#B4BFCE"><tspan data-n="grid" font-size="16" font-weight="800" fill="${on('grid') ? '#FFFFFF' : '#9AA8BF'}">${old ? '–' : kw(f.grid)}</tspan> ${on('grid') ? f.grid > 0 ? 'iei din rețea' : 'dai în rețea' : 'Rețea'}</text>`}</svg>`;
}
// Four lights in a row for the house, shared between sun, battery and grid as they feed it now.
function blend(f) {
  const s = [['pv', Math.max(0, f.pv || 0)], ['batt', Math.max(0, f.batt || 0)], ['grid', Math.max(0, f.grid || 0)]].filter((x) => x[1] > ON), sum = s.reduce((a, x) => a + x[1], 0);
  if (!s.length) return [COL.load];
  if (s.length === 1) return [COL[s[0][0]]];
  const out = []; let err = s.map(() => 0);
  for (let i = 0; i < 4; i++) { err = err.map((e, j) => e + s[j][1] / sum); const j = i < s.length && err.every((e) => e < 0.9) ? i : err.indexOf(Math.max(...err)); err[j] -= 1; out.push(COL[s[j][0]]); }
  return out;
}
const key = (r) => `<p class="s-key">${[['pv', 'din panouri'], r.batt == null ? 0 : ['batt', 'din baterie'], r.grid == null ? 0 : ['grid', 'din rețea']].filter(Boolean).map(([k, l]) => `<span><i style="background:${COL[k]}"></i>${l}</span>`).join('')}</p>`;
// Every redraw of the page starts its animations again: tied to one clock, the light goes on from where it was.
document.addEventListener('animationstart', (e) => { if (/^s[A-Z]/.test(e.animationName)) for (const a of e.target.getAnimations()) a.startTime = 0; });
// The numbers glide from the old reading to the new one.
let seen = {}, rolling = 0;
function roll(r) {
  const from = { ...seen }, t0 = performance.now(), id = ++rolling;
  const step = (t) => {
    if (id !== rolling) return;
    const k = Math.min(1, Math.max(0, (t - t0) / 1100)), e = 1 - (1 - k) ** 3;
    for (const n of ['pv', 'batt', 'grid', 'load']) { if (r[n] == null) continue; seen[n] = (from[n] || 0) + (r[n] - (from[n] || 0)) * e; for (const el of document.querySelectorAll(`[data-n="${n}"]`)) if (el.textContent !== '–') el.textContent = kw(seen[n]); }
    if (k < 1) requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}
// An example, always said to be one: for the page without an inverter, or with one that is silent.
const DEMO = [{ pv: 4200, batt: -1600, grid: -900, soc: 62, load: 1700 }, { pv: 900, batt: 700, grid: 600, soc: 71, load: 2200 }, { pv: 0, batt: 0, grid: 1450, soc: 20, load: 1450 }, { pv: 0, batt: 1300, grid: 0, soc: 48, load: 1300 }];
const demoOn = () => app.state.view === 'solar' && (!linked() || V.demo && V.r && late(V.r));
function demo() { const r = { ...DEMO[(V.step || 0) % DEMO.length], at: Date.now() }; return `<div class="card soft s-flow"><span class="s-ex">Exemplu, nu cifrele tale</span><p class="s-say">${sentence(r)}</p>${flow(r)}${key(r)}</div>`; }
setInterval(() => { if (!app || document.hidden || !demoOn() || V.find === 'busy' || document.body.classList.contains('locked')) return; V.step = (V.step || 0) + 1; roll(DEMO[V.step % DEMO.length]); app.render(); }, 7000);

// ---------- charts ----------
function curve() {
  const c = app.store.get('solarCurve', null), W = 340, H = 140, L = 30, T = 8, B = 18;
  if (!c || c.day !== dayKey(Date.now()) || c.pts.length < 3) return '';
  const t0 = +new Date(new Date().setHours(0, 0, 0, 0)), top0 = Math.max(...c.pts.map((p) => Math.max(p[1] || 0, p[2] || 0))) / 1000, top = [0.5, 1, 2, 3, 4, 6, 8, 10, 15, 20, 30, 50, 80].find((x) => x >= top0) || Math.ceil(top0);
  const x = (t) => L + (t - t0) / DAY * (W - L), y = (w) => T + (top - w / 1000) / top * (H - T - B);
  const path = (i) => { let d = '', prev = 0; for (const p of c.pts) { if (p[i] == null) continue; d += `${!prev || p[0] - prev > 50 * MIN ? 'M' : 'L'}${x(p[0]).toFixed(1)} ${y(p[i]).toFixed(1)}`; prev = p[0]; } return d; };
  const area = path(1).split('M').filter(Boolean).map((s) => { const a = s.split('L'), x0 = a[0].split(' ')[0], x1 = a[a.length - 1].split(' ')[0]; return `M${s}L${x1} ${y(0).toFixed(1)}L${x0} ${y(0).toFixed(1)}Z`; }).join('');
  let g = ''; for (const v of [0, top / 2, top]) g += `<line x1="${L}" x2="${W}" y1="${y(v * 1000).toFixed(1)}" y2="${y(v * 1000).toFixed(1)}" stroke="#2A3750"/><text x="${L - 5}" y="${(y(v * 1000) + 3.5).toFixed(1)}" text-anchor="end" font-size="10" fill="#9AA8BF">${app.fmt1(v).replace(',0', '')}</text>`;
  for (const h of [0, 6, 12, 18, 24]) g += `<text x="${x(t0 + h * 3600e3).toFixed(1)}" y="${H - 4}" text-anchor="${h === 0 ? 'start' : h === 24 ? 'end' : 'middle'}" font-size="10" fill="#9AA8BF">${h}</text>`;
  return `<div class="card soft"><h3 class="h">Azi, oră cu oră</h3><svg viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Producția și consumul de azi, în kW">${g}<path d="${area}" fill="${COL.pv}" opacity=".28"/><path d="${path(1)}" fill="none" stroke="${COL.pv}" stroke-width="2.2" stroke-linejoin="round"/><path d="${path(2)}" fill="none" stroke="${COL.load}" stroke-width="2" stroke-linejoin="round"/></svg>
    <div class="legend small muted"><span class="row" style="gap:5px"><i class="swatch" style="background:${COL.pv}"></i>Panouri</span><span class="row" style="gap:5px"><i class="swatch" style="background:${COL.load}"></i>Casa</span><span>în kW</span></div></div>`;
}
const SP = [['week', 'Săptămână'], ['month', 'Lună'], ['year', 'An']];
function period() {
  const n = new Date(), y = n.getFullYear(), m = n.getMonth(), d = n.getDate(), o = V.off, mon = d - (n.getDay() + 6) % 7 + 7 * o, days = app.store.get('solarDays', {}), months = app.store.get('solarMonths', {}), dt = (t, f) => new Date(t).toLocaleDateString('ro-RO', f).replace(/\.(?= |$)/g, '');
  const out = [];
  if (V.p === 'year') { for (let i = 0; i < 12; i++) { const k = key3(y + o, i + 1, 1).slice(0, 7); let v = months[k]; if (!v) { const l = Object.keys(days).filter((x) => x.startsWith(k)).map((x) => days[x]); if (l.length) v = l.reduce((a, x) => a.map((z, j) => (x[j] == null ? z : (z || 0) + x[j])), Array(6).fill(null)); } out.push({ k, v, lab: dt(+new Date(y + o, i, 1), { month: 'short' }).slice(0, 3), name: dt(+new Date(y + o, i, 1), { month: 'long' }) }); } return { title: String(y + o), list: out }; }
  const from = V.p === 'week' ? new Date(y, m, mon) : new Date(y, m + o, 1), end = V.p === 'week' ? new Date(y, m, mon + 7) : new Date(y, m + o + 1, 1);
  for (let t = from, i = 0; t < end; i++, t = new Date(from.getFullYear(), from.getMonth(), from.getDate() + i)) out.push({ k: iso(+t), v: days[iso(+t)], lab: V.p === 'week' ? dt(+t, { weekday: 'short' }) : i % 7 ? '' : i + 1, name: dt(+t, { weekday: 'long', day: 'numeric', month: 'short' }) });
  return { title: V.p === 'month' ? dt(+from, { month: 'long', year: 'numeric' }) : o === 0 ? 'Săptămâna asta' : o === -1 ? 'Săptămâna trecută' : `${dt(+from, { day: 'numeric', month: 'short' })} – ${dt(+end - 3600e3, { day: 'numeric', month: 'short' })}`, list: out };
}
function periodCard() {
  const { title, list } = period(), W = 340, H = 140, L = 30, T = 8, B = 20, max = Math.max(0, ...list.flatMap((b) => (b.v ? [b.v[0] || 0, b.v[1] || 0] : []))), step = (W - L) / list.length, two = list.some((b) => b.v && b.v[1] != null), bw = Math.min(14, step * (two ? 0.38 : 0.66));
  const top0 = `<div class="row between"><h3 class="h">Pe perioade</h3></div><div class="seg two">${SP.map(([k, l]) => `<button data-act="s:p" data-p="${k}" class="${k === V.p ? 'active' : ''}" aria-pressed="${k === V.p}">${l}</button>`).join('')}</div><div class="eper"><button class="mini-i" data-act="s:go" data-n="-1" aria-label="Perioada dinainte">${I(P.left)}</button><b>${title}</b><button class="mini-i" data-act="s:go" data-n="1" ${V.off >= 0 ? 'disabled' : ''} aria-label="Perioada următoare">${I(P.right)}</button></div>`;
  if (!max) return `<div class="card soft ehero">${top0}<p class="muted center" style="padding:16px 0">Nu am date din perioada asta.${cfg().cloud ? '' : ' Prin Wi-Fi le strâng de acum înainte; prin cont vin și cele vechi.'}</p></div>`;
  const pow = 10 ** Math.floor(Math.log10(max)), top = [1, 1.5, 2, 3, 4, 5, 6, 8, 10].map((x) => x * pow).find((x) => x >= max), y = (v) => T + (top - v) / top * (H - T - B), sel = list.find((b) => b.k === V.sel && b.v);
  let g = ''; for (const v of [0, top / 2, top]) g += `<line x1="${L}" x2="${W}" y1="${y(v).toFixed(1)}" y2="${y(v).toFixed(1)}" stroke="#2A3750"/><text x="${L - 5}" y="${(y(v) + 3.5).toFixed(1)}" text-anchor="end" font-size="10" fill="#9AA8BF">${v < 10 ? app.fmt1(v).replace(',0', '') : Math.round(v)}</text>`;
  const bar = (v, x, c) => (v ? `<rect x="${x.toFixed(1)}" y="${y(v).toFixed(1)}" width="${bw.toFixed(1)}" height="${Math.max(1, y(0) - y(v)).toFixed(1)}" rx="${Math.min(3, bw / 3).toFixed(1)}" fill="${c}"/>` : '');
  list.forEach((b, i) => { const cx = L + step * (i + 0.5), v = b.v || []; g += `<g data-act="s:bar" data-k="${b.k}" opacity="${sel && b !== sel ? 0.38 : 1}"><rect x="${(cx - step / 2).toFixed(1)}" y="0" width="${step.toFixed(1)}" height="${H}" fill="transparent"/>${two ? bar(v[0], cx - bw - 0.6, COL.pv) + bar(v[1], cx + 0.6, COL.load) : bar(v[0], cx - bw / 2, COL.pv)}${b.lab === '' ? '' : `<text x="${cx.toFixed(1)}" y="${H - 5}" text-anchor="middle" font-size="10" fill="#9AA8BF">${b.lab}</text>`}</g>`; });
  const use = sel ? [sel] : list, sum = (i) => { const l = use.filter((b) => b.v && b.v[i] != null); return l.length ? l.reduce((a, b) => a + b.v[i], 0) : null; };
  return `<div class="card soft ehero">${top0}<svg class="ebars" viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Producție și consum, în kWh">${g}</svg>
    <p class="ebar">${sel ? `<b>${sel.name}</b>` : 'Toată perioada'}${sel ? '' : ' <em>apasă o bară pentru o singură zi</em>'.replace('o singură zi', V.p === 'year' ? 'o lună' : 'o zi')}</p>${facts([0, 1, 2, 3, 4, 5].map(sum), true)}</div>`;
}
// Made, used, bought, sold – and how much of it was the sun. Big tiles for today, small ones for a period.
function facts([pv, load, buy, sell, ch, dis], small) {
  const k = (v, l, kind, mark) => (v == null ? '' : `<div class="s-tile">${Art.mini(kind, mark)}<b>${kwh(v)}</b><span>${l}</span></div>`);
  const own = pv > 0.05 && sell != null ? Math.max(0, Math.min(1, (pv - sell) / pv)) : null, cover = load > 0.05 && buy != null ? Math.max(0, Math.min(1, 1 - buy / load)) : null, c = cfg().price;
  const bar = (v, l, col) => (v == null ? '' : `<div class="s-bar"><p><span>${l}</span><b>${Math.round(v * 100)}%</b></p><span class="s-track"><i style="width:${Math.round(v * 100)}%;background:${col}"></i></span></div>`);
  const won = c && c.buy && load != null && buy != null ? Math.max(0, load - buy) * c.buy + (sell || 0) * (c.sell || 0) : null;
  return `<div class="s-tiles${small ? ' small' : ''}">${k(pv, 'au produs panourile', 'pv')}${k(load, 'a consumat casa', 'load')}${k(buy, 'luat din rețea', 'grid', 'in')}${k(sell, 'dat în rețea', 'grid', 'out')}${ch || dis ? k(ch, 'intrat în baterie', 'batt', 'in') + k(dis, 'scos din baterie', 'batt', 'out') : ''}</div>${bar(cover, 'Consum acoperit fără rețea', COL.load)}${bar(own, 'Soare folosit în casă', COL.pv)}${won == null ? '' : `<p class="s-won">Câștigat: cam <b>${lei(won)}</b></p>`}`;
}

// ---------- advice ----------
function advice(r) {
  const out = [], f = forecast(), fresh = Date.now() - r.at < 15 * MIN, t = (i, b, p, c = '') => out.push(`<div class="etip ${c}"><i>${I(P[i])}</i><div><b>${b}</b><p>${p}</p></div></div>`);
  if (fresh && r.grid != null && r.grid < -700) t('sun', `Ai ${kw(r.grid)} în plus acum`, 'E momentul bun pentru mașina de spălat, boiler, cuptor sau încărcat mașina.', 't-save');
  else if (fresh && r.pv > 800 && r.batt != null && r.batt < -700) t('sun', 'Bateria prinde soarele', `Se încarcă acum cu ${kw(r.batt)}. Ce pornești tu ia tot din soare, dar bateria se umple mai încet.`, 't-save');
  if (fresh && r.soc != null && r.soc < 25 && r.pv < 200) t('sun', `Bateria e la ${Math.round(r.soc)}%`, 'Până răsare soarele, restul vine din rețea. Ce poate aștepta, lasă pe mâine la prânz.', 't-warn');
  if (f && f.next != null) t('sun', `Mâine: cam ${kwh(Math.round(f.next))}`, `Azi, în total, cam ${kwh(Math.round(f.today))}${f.after == null ? '' : `, iar poimâine ${kwh(Math.round(f.after))}`}. După prognoza de soare și cât au produs panourile în ultimele zile.`);
  else if (f && f.wait) t('sun', 'Prognoza pentru mâine', `O pot face după încă ${f.wait === 1 ? 'o zi' : `${f.wait} zile`} de citiri.`);
  return out.length ? `<div class="card soft"><h3 class="h">Sfaturi</h3>${out.join('')}</div>` : '';
}

// ---------- pages ----------
function linkCard() {
  const c = cfg(), row = (act, ic, b, em, cls = '') => `<button class="nav1" data-act="${act}"><i>${I(P[ic])}</i><span><b>${b}</b><em class="${cls}">${em}</em></span>${I(P.right)}</button>`;
  return `<div class="card soft"><h3 class="h">Legătura</h3>${app.isNative() ? row('s:find', 'wifi', 'Prin Wi-Fi-ul vilei', V.find === 'busy' ? 'caut invertorul…' : c.local ? `${c.local.kind ? KNAME[c.local.kind] : 'legat'}${c.local.rated ? `, ${app.fmt1(c.local.rated / 1000).replace(',0', '')} kW` : ''}${V.localBad ? ': nu răspunde acum' : ''}` : 'nelegat: apasă ca să îl caut', c.local && V.localBad ? 's-bad' : '') : ''}${app.isNative() ? row('s:near', 'wifi', 'Direct la stick, lângă invertor', V.joining ? 'mă leg…' : V.near ? 'legat acum' : c.ap ? 'apasă când ești lângă el' : 'când Wi-Fi-ul vilei ajunge slab la el') : ''}${row('s:cloud', 'cloud', 'Prin cont, de oriunde', c.cloud ? `${cloudOf(c.cloud).name}${c.cloud.station.name ? `: ${app.esc(c.cloud.station.name)}` : ''}` : 'Solarman Smart sau Deye Cloud')}${row('s:price', 'coin', 'Prețul curentului', c.price && c.price.buy ? `cumperi cu ${String(c.price.buy).replace('.', ',')} lei${c.price.sell ? `, vinzi cu ${String(c.price.sell).replace('.', ',')} lei` : ''}` : 'ca să vezi câștigul în lei')}</div>`;
}
const found = () => (V.find === 'none' ? `<p class="s-found">Nu am găsit invertorul. De obicei Wi-Fi-ul vilei ajunge prea slab la el. Mergi lângă invertor și leagă-te direct la stick.</p><button class="ghost wide" data-act="s:hand">Știu adresa, o scriu eu</button>` : V.find === 'nowifi' ? '<p class="s-found">Telefonul nu e pe Wi-Fi. Leagă-l la Wi-Fi-ul vilei și încearcă din nou.</p>' : V.find === 'mute' ? '<p class="s-found">Am găsit stickul invertorului, dar nu se lasă citit prin Wi-Fi. La unele stickuri noi e închis. Merge prin cont.</p>' : V.find && V.find.type ? `<p class="s-found">Am găsit invertorul, dar nu îi cunosc modelul (${app.esc(V.find.type)}). Trimite-mi o poză cu eticheta lui.</p>` : '');
export function view() {
  const page = (x) => `<section class="screen">${app.head('Panouri solare', linked() ? `<button class="chipbtn soft" data-act="s:now" aria-label="Actualizează"><span>${V.busy ? 'se citește' : V.r ? ago(V.r.at) : 'citește'}</span></button>` : '')}${x}</section>`;
  if (!linked()) return page(`
    ${demo()}<p class="s-lead">Leagă invertorul Deye și vezi aici curentul tău, în timp real.</p>
    ${app.isNative() ? `<div class="card soft stack"><h3 class="h">Ești la vilă?</h3><p class="muted">Îl caut prin Wi-Fi. Nu îți trebuie cont sau parolă.</p>${found()}<button class="primary" data-act="s:find" ${V.find === 'busy' ? 'disabled' : ''}>${V.find === 'busy' ? 'Caut…' : 'Caută invertorul'}</button><button class="ghost wide" data-act="s:near">Direct la stick, lângă invertor</button></div>` : ''}
    <div class="card soft stack"><h3 class="h">De oriunde</h3><p class="muted">Cu contul tău Solarman Smart sau Deye Cloud. Vin și datele din lunile trecute.</p><button class="ghost wide" data-act="s:cloud">Leagă contul</button></div>`);
  const r = V.r, err = V.err ? `<p class="zlost">${app.esc(V.err)}${r ? ` Arăt ce știam ${ago(r.at)}.` : ''}</p>` : '';
  if (!r) return page(`${err || '<div class="card soft"><p class="muted">Citesc invertorul…</p></div>'}${found()}${linkCard()}`);
  const d = dayKey(r.at) === dayKey(Date.now()) && r.day ? r.day : app.store.get('solarDays', {})[iso(Date.now())];
  const old = late(r);
  return page(`${old ? '' : err}
    ${old ? gone(r) : ''}
    ${old && V.demo ? demo() : `<div class="card soft s-flow">${old ? '' : `<p class="s-say">${sentence(r)}</p>`}${flow(r, old)}${old ? '' : key(r)}</div>`}
    ${d ? `<div class="card soft"><h3 class="h">Azi</h3>${facts(d)}</div>` : ''}
    ${old ? '' : advice(r)}${curve()}${periodCard()}${found()}${linkCard()}
    <p class="small muted center">${r.via === 'local' ? 'Citit direct din invertor.' : `Din ${cloudOf(cfg().cloud || {}).name}, care se actualizează la câteva minute.`}${r.total ? ` De la instalare: ${kwh(r.total)}.` : ''}</p>`);
}
// Is the villa's internet alive? The thermostats use it too: if they have spoken since the inverter went silent, the fault is at the inverter or its stick.
function net(r) {
  const z = Object.values(app.state.live || {}), seen = app.state.lastUpdate; if (!z.length || !seen || Date.now() - seen > 20 * MIN) return null;
  const at = Math.max(0, ...z.map((x) => x.heard || 0));
  return at ? { ok: at > r.at + 60 * MIN, at } : { ok: z.some((x) => x.online), at: 0 };
}
// Nothing new for a while: through the cloud it is the inverter that went silent, through Wi-Fi it is usually the phone that is away.
function gone(r) {
  const t = new Date(r.at).toLocaleString('ro-RO', { day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' }), box = (b, p) => `<div class="card soft s-late"><b>${b}</b><p>${p}</p><button class="ghost" data-act="s:demo">${V.demo ? 'Ascunde exemplul' : 'Vezi cum curge energia, pe un exemplu'}</button></div>`;
  if (r.via === 'cloud') {
    const n = net(r), stick = 'Vezi dacă ecranul invertorului e aprins. Dacă da, scoate stickul Wi-Fi din el și pune-l la loc.';
    if (n && n.ok) return box('Invertorul nu mai trimite date', `Ultima veste: ${t}. Internetul vilei pare bun: termostatele ${n.at ? `au trimis date la ${new Date(n.at).toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' })}` : 'sunt conectate'}. Deci caută la invertor sau la stickul lui. ${stick}`);
    if (n) return box('Vila pare fără internet', `Ultima veste de la invertor: ${t}. Nici termostatele nu mai trimit nimic, deci cel mai probabil a căzut internetul sau curentul la vilă.`);
    return box('Invertorul nu mai trimite date', `Ultima veste: ${t}. Vezi dacă merge internetul la vilă. ${stick}`);
  }
  if (cfg().ap && !cfg().local) return box('Nu sunt lângă invertor', `Ultima citire: ${t}. Direct prin stick îl văd doar de aproape. Ca să îl văd din toată vila, pune un router mai aproape de el; îl găsesc singur după aceea.`);
  return box('Nu ajung la invertor', `${app.esc(V.err || 'Îl citesc din nou…')} Ultima citire: ${t}. Prin Wi-Fi îl văd doar de la vilă${cfg().cloud ? '.' : '; de departe, leagă și contul, mai jos.'}`);
}
// What feeds the house most now: the widget is lit in its colour.
const source = (r) => { const s = [['pv', r.pv], ['batt', r.batt || 0], ['grid', r.grid || 0]].sort((a, b) => b[1] - a[1])[0]; return s[1] > ON ? s[0] : ''; };
export const makes = () => (V.r && linked() && !late(V.r) ? source(V.r) && `by-${source(V.r)}` : '');
export function widget() {
  if (!linked()) return ['<p class="w-none">Cât produc panourile și cât consumă casa.</p><div class="w-foot"><button class="w-btn" data-act="solar">Leagă panourile</button></div>'];
  const r = V.r; if (!r) return [`<p class="w-none">${V.err ? app.esc(V.err) : 'Citesc invertorul…'}</p>`];
  const d = dayKey(r.at) === dayKey(Date.now()) && r.day ? r.day : app.store.get('solarDays', {})[iso(Date.now())];
  if (late(r)) return [`<span class="w-art low">${Art.mini('pv')}</span><p class="w-sub s-warn">Fără date din ${new Date(r.at).toLocaleDateString('ro-RO', { day: 'numeric', month: 'short' }).replace('.', '')}</p><p class="w-sub">${r.via === 'cloud' ? 'Invertorul nu mai trimite.' : 'Se citește de la vilă.'}</p>`];
  const from = source(r), load = r.load == null ? r.pv : r.load;
  const k = from || 'pv', lab = { pv: 'din panouri', batt: 'din baterie', grid: 'din rețea' }[k];
  return [`<p class="w-big" data-n="${k}">${kw(r[k])}</p><p class="w-sub">${from ? lab : 'panourile nu produc'}${r.load == null ? '' : `, <span class="s-one">casa <span data-n="load">${kw(r.load)}</span></span>`}</p><div class="w-run">${Art.mini(from || 'pv')}<svg viewBox="0 0 60 20" aria-hidden="true"><path d="M5 10H55" stroke="#1B2436" stroke-width="9" stroke-linecap="round"/>${from ? Art.run('M5 10H55', blend(r), load) : ''}</svg>${Art.mini('load')}</div>${r.soc == null ? '' : `<p class="w-sub s-soc"><span class="w-vol" role="img" aria-label="Baterie ${Math.round(r.soc)}%"><i class="${r.batt < -ON ? 's-fill' : ''}" style="width:${Math.min(100, r.soc)}%;background-color:${COL.batt}"></i></span>${Math.round(r.soc)}%</p>`}`];
}

// ---------- sheets ----------
const X = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18"/></svg>';
function sheet(id, title, body, ok, extra = '') { $sheet.innerHTML = `<div class="shade" data-act="v:close"></div><form class="sheet" id="${id}" novalidate autocomplete="off"><div class="row between sh-head"><h2 class="title">${title}</h2><button type="button" class="iconbtn soft" data-act="v:close" aria-label="Închide">${X}</button></div>${body}<div class="sh-foot">${extra}<button class="primary" type="submit">${ok}</button></div></form>`; $sheet.hidden = false; document.body.classList.add('locked'); }
const fld = (k, l, v = '', a = '') => `<label class="field"><span>${l}</span><input name="${k}" value="${app.esc(v)}" autocapitalize="off" autocorrect="off" spellcheck="false" ${a}></label>`;
const ASK = 'Hello, I am an individual user of SOLARMAN Smart, with one plant. My account e-mail is: (write it here). I would like the free version of the OpenAPI, only to see the data of my own plant in my private home app. I have read and accept the SOLARMAN OpenAPI Developer Agreement. Please send me an APP ID and APP SECRET. Thank you!';
const steps = (k) => (k === 'deye' ? `<ol class="s-steps"><li>Deschide <a href="https://developer.deyecloud.com/app" target="_blank" rel="noopener">developer.deyecloud.com</a> și intră cu același cont ca în aplicația Deye Cloud.</li><li>Creează acolo o aplicație („Create Application”), cu orice nume.</li><li>Copiază „AppId” și „AppSecret” în câmpurile de mai jos.</li></ol>`
  : `<ol class="s-steps"><li>Solarman dă accesul gratuit, dar trebuie cerut o dată. Deschide <a href="https://helpcenter.solarmanpv.com/portal/en/kb/articles/i-want-to-open-api-how-can-i-open-api" target="_blank" rel="noopener">pagina lor de ajutor</a> și trimite un tichet.</li><li>Cererea e gata scrisă; pui doar e-mailul tău. <button type="button" class="ghost" data-scopy>Copiază cererea</button></li><li>Când îți răspund cu APP ID și APP SECRET, le scrii mai jos.</li></ol>`);
function openCloud() {
  const c = cfg().cloud || {}, k = c.kind || (c.hash ? 'deye' : 'solarman');
  sheet('scloud', 'Leagă contul', `
    <label class="field"><span>Ce aplicație folosești acum?</span><select name="kind"><option value="solarman">Solarman Smart</option><option value="deye" ${k === 'deye' ? 'selected' : ''}>Deye Cloud</option></select></label>
    <div id="ssteps">${steps(k)}</div>
    ${fld('user', 'E-mailul contului', c.user || '', 'inputmode="email"')}${fld('pass', c.hash ? 'Parola (goală = rămâne cea de acum)' : 'Parola contului', '', 'type="password" autocomplete="new-password"')}${fld('appid', 'APP ID', c.id || '')}${fld('secret', 'APP SECRET', c.secret || '')}
    <label class="field" id="sregion" ${k === 'deye' ? '' : 'hidden'}><span>Serverul</span><select name="region"><option value="eu">Europa</option><option value="us" ${c.region === 'us' ? 'selected' : ''}>America</option></select></label>
    <p class="small muted">Rămân doar pe telefonul acesta. Parola nu se salvează, doar o amprentă a ei.</p><p class="error" id="serr" hidden></p>`, 'Leagă', c.hash ? '<button type="button" class="ghost" data-act="v:close" data-sdrop="cloud">Deconectează</button>' : '');
}
$sheet.addEventListener('change', (ev) => { if (ev.target.name !== 'kind') return; document.getElementById('ssteps').innerHTML = steps(ev.target.value); document.getElementById('sregion').hidden = ev.target.value !== 'deye'; });
$sheet.addEventListener('click', async (ev) => { const b = ev.target.closest('[data-scopy]'); if (!b) return; ev.preventDefault(); try { await Clipboard.write({ string: ASK }); b.textContent = 'Copiat'; } catch { b.outerHTML = `<textarea readonly rows="6">${ASK}</textarea>`; } });
const openNear = (err = '') => {
  const c = cfg(), a = c.ap || c.local || {};
  sheet('snear', 'Direct la stick', `<p class="muted">Stai lângă invertor. Stickul Wi-Fi de sub el are o etichetă cu două rânduri: SN și PWD. Telefonul o să te întrebe dacă te legi la „AP_…”: apasă Conectare. Rămâi și pe Wi-Fi-ul tău.</p>${fld('serial', 'SN (10 cifre)', a.serial || '', 'inputmode="numeric"')}${fld('pass', 'PWD', a.pass || '', 'autocapitalize="none" autocomplete="off" spellcheck="false"')}<p class="error" id="serr" ${err ? '' : 'hidden'}>${app.esc(err)}</p>`, 'Leagă', c.ap ? '<button type="button" class="ghost" data-act="v:close" data-sdrop="ap">Uită stickul</button>' : '');
};
async function goNear() {
  const a = cfg().ap; if (V.joining) return; if (!a) { openNear(); return; }
  V.joining = true; app.render(true);
  try { await joinStick(a); app.toast('Legat la stick. Citesc direct din invertor.'); } catch (e) { openNear(whyNear(e)); } finally { V.joining = false; app.render(); }
}
const openHand = () => sheet('shand', 'Datele de pe stick', `<p class="muted">Stickul Wi-Fi are numărul lui, pe eticheta lui sau în Solarman, la Colector („Embedded Device SN”). Nu e numărul invertorului, deși seamănă. Adresa o vezi în aplicația routerului; dacă o lași goală, o caut eu.</p>${fld('serial', 'Numărul stickului', (cfg().local || {}).serial || '', 'inputmode="numeric"')}${fld('ip', 'Adresa, dacă o știi', (cfg().local || {}).ip || '', 'inputmode="decimal"')}<p class="error" id="serr" hidden></p>`, 'Leagă');
const openPrice = () => { const p = cfg().price || {}, v = (x) => (x ? String(x).replace('.', ',') : ''); sheet('sprice', 'Prețul curentului', `<p class="muted">Din factură, în lei pentru 1 kWh, cu tot cu taxe.</p><div class="two">${fld('buy', 'Cumperi cu', v(p.buy), 'inputmode="decimal"')}${fld('sell', 'Vinzi cu', v(p.sell), 'inputmode="decimal"')}</div>`, 'Salvează'); };
$sheet.addEventListener('click', (ev) => { const b = ev.target.closest('[data-sdrop]'); if (b) { const c = cfg(); delete c[b.dataset.sdrop]; put(c); V.err = ''; setTimeout(() => app.render()); } }, true);
const sha = async (s) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)))].map((b) => b.toString(16).padStart(2, '0')).join('');
document.addEventListener('submit', async (ev) => {
  const f = ev.target; if (!['scloud', 'shand', 'snear', 'sprice'].includes(f.id)) return;
  ev.preventDefault();
  const v = Object.fromEntries([...f.querySelectorAll('[name]')].map((x) => [x.name, x.name === 'pass' ? x.value : x.value.trim()])), btn = f.querySelector('.primary'), bad = (t) => { const e = f.querySelector('#serr'); e.textContent = t; e.hidden = false; btn.disabled = false; btn.textContent = 'Leagă'; e.scrollIntoView({ block: 'center' }); };
  if (f.id === 'sprice') { const n = (s) => { const x = Number(String(s).replace(',', '.')); return x > 0 && x < 100 ? x : 0; }; put({ ...cfg(), price: { buy: n(v.buy), sell: n(v.sell) } }); app.closeSheet(); app.render(); return; }
  if (f.id === 'snear') {
    if (!/^\d{8,10}$/.test(v.serial)) return bad('SN are 10 cifre.');
    btn.disabled = true; btn.textContent = 'Apasă Conectare în fereastra telefonului…'; V.joining = true;
    try { await joinStick({ serial: v.serial, pass: v.pass.trim() }); app.closeSheet(); app.render(); app.toast('Legat la stick. Citesc direct din invertor.'); } catch (e) { bad(whyNear(e)); } finally { V.joining = false; }
    return;
  }
  if (f.id === 'shand') {
    if (!/^\d{8,10}$/.test(v.serial)) return bad('Numărul de serie are 10 cifre.');
    if (v.ip && !/^\d{1,3}(\.\d{1,3}){3}$/.test(v.ip)) return bad('Adresa arată ca 192.168.1.50.');
    btn.disabled = true; btn.textContent = 'Încerc…';
    if (!v.ip) try { V.seekAt = 0; v.ip = await seek(v.serial); } catch { /* said below */ }
    if (!v.ip) return bad('Nu îl găsesc în rețea. Încearcă „Direct la stick”, lângă invertor.');
    const l = { ip: v.ip, serial: v.serial };
    try { const r = await readStick(l); put({ ...cfg(), local: l }); V.find = null; V.localBad = 0; keep(r); app.closeSheet(); app.render(); app.toast('Legat. Citesc direct din invertor.'); } catch (e) { const m = why(e); bad(/nu răspunde/.test(m) ? /^10\.10\.100\./.test(v.ip) ? 'Telefonul nu mai e pe Wi-Fi-ul stickului. Închide și apasă „Direct la stick, lângă invertor”.' : 'Nu răspunde nimic. Vezi dacă telefonul e pe Wi-Fi-ul vilei și dacă numărul e al stickului, nu al invertorului.' : m); }
    return;
  }
  const old = cfg().cloud || {};
  if (!v.user || !v.appid || !v.secret || !v.pass && !(old.hash && old.user === v.user)) return bad('Completează toate câmpurile.');
  btn.disabled = true; btn.textContent = 'Mă leg…';
  const c = { kind: v.kind, user: v.user, hash: v.pass ? await sha(v.pass) : old.hash, id: v.appid, secret: v.secret, region: v.region };
  try {
    await signIn(c);
    const l = (await post(c, cloudOf(c).list, { page: 1, size: 20 }, true)).stationList || [];
    if (!l.length) return bad('Contul e bun, dar nu văd nicio instalație în el. Verifică ce aplicație ai ales sus.');
    c.station = { id: l[0].id ?? l[0].stationId, name: l[0].name || l[0].stationName || '' };
    put({ ...cfg(), cloud: c }); V.cloudAt = V.histAt = 0; app.closeSheet(); app.render(); app.toast(`Legat la ${cloudOf(c).name}.`); read(true);
  } catch (e) { bad(/fetch|resolve|network|timeout/i.test(e.message || '') ? 'Nu ajung la ei. Verifică internetul.' : `${cloudOf(c).name} spune: ${e.message}`); }
});

// ---------- events ----------
async function find() {
  if (V.find === 'busy') return;
  V.find = 'busy'; app.render(true);
  try {
    const { sticks } = await Stick.find(); let type = '', got = false;
    for (const s of sticks) { const l = { ip: s.ip, serial: s.serial }; try { const r = await readStick(l); put({ ...cfg(), local: l }); V.localBad = 0; keep(r); got = true; break; } catch (e) { if (/^TYPE/.test(e.message || '')) type = e.message.slice(5); } }
    V.find = got ? null : type ? { type } : sticks.length ? 'mute' : 'none';
    if (got) app.toast('Am găsit invertorul. Citesc direct din el.');
  } catch (e) { V.find = /NO_WIFI/.test(e.message || '') ? 'nowifi' : 'none'; }
  app.render();
}
export function click(act, el) {
  if (!act.startsWith('s:')) return false;
  if (act === 's:find') find();
  else if (act === 's:hand') openHand();
  else if (act === 's:near') goNear();
  else if (act === 's:cloud') openCloud();
  else if (act === 's:price') openPrice();
  else if (act === 's:demo') { V.demo = !V.demo; V.step = 0; if (V.demo) roll(DEMO[0]); app.render(); }
  else if (act === 's:now') { read(true); app.render(); }
  else if (act === 's:p') { V.p = el.dataset.p; V.off = 0; V.sel = null; app.vibrate(6); app.render(); }
  else if (act === 's:go') { V.off = Math.min(0, V.off + Number(el.dataset.n)); V.sel = null; app.vibrate(6); app.render(); }
  else if (act === 's:bar') { V.sel = V.sel === el.dataset.k ? null : el.dataset.k; app.vibrate(6); app.render(); }
  return true;
}
