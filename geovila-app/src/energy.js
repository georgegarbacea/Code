// Energy: where the heat goes. Hours of heating by day, week, month and year, compared with the period before (and with the weather),
// split by zone and by "guests or empty house", with what can be changed. Hours are measured; savings and money are estimates, and say so.
import * as salus from './salus.js';

const MIN = 60000, HOUR = 3600e3, BASE = 18, NIGHT = 19;    // BASE: degree-days; NIGHT: a usual temperature for sleeping
const PS = [['day', 'Zi'], ['week', 'Săptămână'], ['month', 'Lună'], ['year', 'An']];
const E = { p: 'week', off: null, zone: '', sel: null, less: 1, d: {}, busy: new Set(), error: '' };
const $sheet = document.getElementById('sheet');
let app; // helpers handed over by app.js
export function reset() { E.d = {}; app.store.set('energy', {}); }
export function init(a) { app = a; E.d = app.store.get('energy', {}); }

// ---------- periods ----------
function span(p, off) {
  const n = new Date(), y = n.getFullYear(), m = n.getMonth(), d = n.getDate(), mon = d - (n.getDay() + 6) % 7;
  const at = (k) => +(p === 'day' ? new Date(y, m, d + k) : p === 'week' ? new Date(y, m, mon + 7 * k) : p === 'month' ? new Date(y, m + k, 1) : new Date(y + k, 0, 1));
  const from = at(off), end = at(off + 1), now = +n, live = end > now, to = Math.min(end, now), pfrom = at(off - 1);
  return { p, off, from, end, to, live, pfrom, pto: live ? Math.min(from, pfrom + (to - from)) : from };
}
// A period that has only just begun says nothing yet: then the one before it is shown first.
function first(p) { const s = span(p, 0); return (s.to - s.from) / (s.end - s.from) < 0.12 ? -1 : 0; }
const dt = (t, o) => new Date(t).toLocaleDateString('ro-RO', o).replace(/\.(?= |$)/g, '');
function name(s) {
  if (s.p === 'day') return s.off === 0 ? 'Azi' : s.off === -1 ? 'Ieri' : dt(s.from, { weekday: 'short', day: 'numeric', month: 'short' });
  if (s.p === 'week') return s.off === 0 ? 'Săptămâna asta' : s.off === -1 ? 'Săptămâna trecută' : `${dt(s.from, { day: 'numeric', month: 'short' })} – ${dt(s.end - HOUR, { day: 'numeric', month: 'short' })}`;
  return s.p === 'month' ? dt(s.from, { month: 'long', year: 'numeric' }) : dt(s.from, { year: 'numeric' });
}
function versus(s) {
  if (s.p === 'day') return s.live ? 'față de ieri, până la aceeași oră' : 'față de ziua dinainte';
  if (s.p === 'week') return s.live ? 'față de săptămâna trecută, până la aceeași oră' : 'față de săptămâna dinainte';
  if (s.p === 'month') return `față de ${dt(s.pfrom, { month: 'long' })}${s.live ? ', până la aceeași zi' : ''}`;
  return `față de ${dt(s.pfrom, { year: 'numeric' })}${s.live ? ', până la aceeași zi' : ''}`;
}
const now = () => span(E.p, E.off ?? first(E.p)), keyOf = (s) => `${s.p}:${s.from}`;

// ---------- reading ----------
export async function load(force, s = now()) {
  const k = keyOf(s), have = E.d[k];
  if (E.busy.has(k) || !force && have && (have.at > s.end + 6 * MIN || Date.now() - have.at < 10 * MIN)) return;
  E.busy.add(k); app.render();
  try {
    const bucket = s.p === 'year' ? 6 * HOUR : HOUR;
    const [rows, cur, prev] = await Promise.all([salus.serviceSeries(s.from, s.to, bucket, -new Date(s.from).getTimezoneOffset()), salus.serviceStats(s.from, s.to), salus.serviceStats(s.pfrom, s.pto)]);
    E.d[k] = { s, bucket, rows: rows.rows || [], cur: cur.stats || [], prev: prev.stats || [], at: Date.now() };
    app.store.set('energy', Object.fromEntries(Object.entries(E.d).sort((a, b) => b[1].at - a[1].at).slice(0, 4)));
    E.error = '';
  } catch (e) { if (e.message !== 'NOT_LOGGED_IN') E.error = /network|failed to fetch|timeout|unable to resolve/i.test(e.message || '') ? 'Fără internet. Încearcă din nou puțin mai târziu.' : e.message || String(e); }
  E.busy.delete(k); app.render();
}
export function opened() { E.sel = null; if (!app.state.outsideLong.length) app.outsideLong(); load(); }
// The widget and the card on Climate always show the week.
const week = () => E.d[keyOf(span('week', first('week')))];
export function loadWeek() { if (!app.state.outsideLong.length) app.outsideLong(); load(false, span('week', first('week'))); }

// ---------- weather ----------
let wxSig = '', wxHour = new Map(), wxDay = new Map();
const dayKey = (t) => { const d = new Date(t); return d.getFullYear() * 10000 + (d.getMonth() + 1) * 100 + d.getDate(); };
function outside(t) {
  const h = app.state.outsideHist, l = app.state.outsideLong, sig = `${h.length}|${l.length}|${h.length ? h[h.length - 1][0] : 0}`;
  if (sig !== wxSig) { wxSig = sig; wxHour = new Map(h.map((p) => [Math.round(p[0] / HOUR), p[1]])); wxDay = new Map(l.map((p) => [dayKey(p[0]), p[1]])); }
  return wxHour.get(Math.floor(t / HOUR)) ?? wxDay.get(dayKey(t)) ?? null;
}
function weather(from, to) {
  let n = 0, all = 0, sum = 0, dd = 0;
  for (let t = Math.ceil(from / HOUR) * HOUR; t < to; t += HOUR) { all++; const v = outside(t); if (v != null) { n++; sum += v; dd += Math.max(0, BASE - v); } }
  return n && n / all > 0.7 ? { t: sum / n, dd: dd / n } : null;
}

// ---------- money: from one bill, no boiler data needed ----------
const bill = () => app.store.get('energyBill', null);
function weights() { const a = (bill() || {}).area || {}, zs = app.state.zones, all = zs.length && zs.every((z) => a[z.code] > 0); return (c) => (all ? a[c] : 1); }
function perUnit() {
  const b = bill(); if (!b || !b.lei || !b.z) return null;
  const w = weights(), zs = Object.entries(b.z), cov = zs.length ? zs.reduce((a, [, x]) => a + x.c, 0) / zs.length : 0;
  const u = zs.reduce((a, [c, x]) => a + x.m / Math.max(0.05, x.c) * w(c), 0);
  return cov >= 0.5 && u >= 300 ? b.lei / u : null;
}

// ---------- what the numbers say ----------
const share = (x) => (x && x.n ? (x.heatMin || 0) / (x.n * 5) : null);
function look(d) {
  const sig = JSON.stringify([app.state.outsideHist.length, app.state.outsideLong.length, app.housed(), app.state.zones.length, bill()]);
  if (d.sig === sig) return d.out;
  const { s, rows, bucket } = d, w = weights(), zs = app.state.zones, at = (l, c) => l.find((x) => x.zone === c);
  const o = { zones: zs.map((z, i) => ({ code: z.code, label: z.label, color: app.colors[i % app.colors.length], now: at(d.cur, z.code), was: at(d.prev, z.code), empty: 0, guests: 0 })) };
  const Z = Object.fromEntries(o.zones.map((z) => [z.code, z]));
  for (const z of o.zones) { z.min = (z.now || {}).heatMin || 0; z.units = z.min * w(z.code); const a = share(z.now), b = share(z.was); z.delta = a != null && b != null && z.was.coverage > 0.7 && b * (s.pto - s.pfrom) > 30 * MIN ? a / b - 1 : null; }
  o.min = o.zones.reduce((a, z) => a + z.min, 0); o.units = o.zones.reduce((a, z) => a + z.units, 0) || 1;
  const cov = o.zones.map((z) => (z.now || {}).coverage ?? 0); o.cover = cov.length ? Math.min(...cov) : 0;
  const both = o.zones.filter((z) => share(z.now) != null && share(z.was) != null && z.was.coverage > 0.7), a = both.reduce((x, z) => x + share(z.now), 0), b = both.reduce((x, z) => x + share(z.was), 0);
  o.delta = both.length && both.length === o.zones.length && b * (s.pto - s.pfrom) > 30 * MIN ? a / b - 1 : null;
  o.wx = weather(s.from, s.to); o.wxp = weather(s.pfrom, s.pto);
  o.adj = o.delta != null && o.wx && o.wxp && o.wxp.dd > 3 && o.wx.dd > 1 ? (1 + o.delta) / (o.wx.dd / o.wxp.dd) - 1 : null;

  // one pass over the rows: guests or empty, night, hours of the day
  const house = app.stays(s.from, s.to), eco = house ? house.eco : 12, hours = Array(24).fill(0);
  let save = 0, setSum = 0, setMin = 0, night = 0, nSave = 0, nSum = 0, nMin = 0, seen = 0;
  for (const r of rows) {
    const z = Z[r.zone], m = r.heatMin || 0; if (!z || !m) continue;
    const mid = Math.min(r.t + bucket / 2, s.to), out = outside(mid) ?? (o.wx && o.wx.t), h = new Date(r.t).getHours(), set = r.setp, wz = w(r.zone);
    let empty = false;
    if (house && mid >= house.since) {
      seen += m; empty = !house.list.some((x) => mid >= x.from && mid < x.to && x.zones.includes(r.zone));
      z[empty ? 'empty' : 'guests'] += m;
      if (empty && set > eco + 1) { setSum += set * m; setMin += m; if (out != null) save += m * wz * Math.min(1, (set - eco) / Math.max(1, set - out)); }
    }
    if (bucket === HOUR) { hours[h] += m; if (h >= 23 || h < 6) { night += m; if (!empty && set > NIGHT + 0.4) { nSum += set * m; nMin += m; if (out != null) nSave += m * wz * Math.min(1, (set - NIGHT) / Math.max(1, set - out)); } } }
  }
  o.house = house; o.empty = o.zones.reduce((x, z) => x + z.empty, 0); o.guests = seen - o.empty; o.hours = bucket === HOUR && s.p !== 'day' ? hours : null; o.night = night;
  o.waste = { min: setMin, set: setMin ? setSum / setMin : 0, save }; o.cool = { min: nMin, set: nMin ? nSum / nMin : 0, save: nSave };
  o.keeps = bucket === HOUR && s.p !== 'day' ? keeps(rows, Z) : [];
  d.sig = sig; d.out = o;
  return o;
}
// How fast each zone cools with the heating off, only at night (no sun): share of the difference to outside lost in an hour.
function keeps(rows, Z) {
  const by = {}; for (const r of rows) (by[r.zone] || (by[r.zone] = [])).push(r);
  const out = [];
  for (const [c, l] of Object.entries(by)) {
    if (!Z[c] || (app.state.live[c] || {}).online === false) continue;
    let drop = 0, load = 0, h = 0;
    for (let i = 2; i < l.length; i++) {
      const a = l[i - 1], b = l[i], hr = new Date(b.t).getHours(), t = outside(b.t);
      if (b.t - a.t !== HOUR || a.t - l[i - 2].t !== HOUR || l[i - 2].heatMin || a.heatMin || b.heatMin || a.n < 8 || b.n < 8 || (hr > 7 && hr < 21) || t == null || a.temp == null || b.temp == null || a.temp - t < 5) continue;
      drop += a.temp - b.temp; load += a.temp - t; h++;
    }
    if (h >= 8 && drop >= 1) out.push({ z: Z[c], k: drop / load, h });
  }
  return out.sort((a, b) => b.k - a.k);
}

// ---------- words ----------
const pct = (x) => `${Math.abs(x) < 0.1 ? app.fmt1(Math.abs(x) * 100).replace(',0', '') : Math.round(Math.abs(x) * 100)}%`;
const times = (x) => (x >= 0.95 ? `de ${app.fmt1(x + 1).replace(',0', '')} ori` : `cu ${pct(x)}`);
const est = (min) => (min < 60 ? `${Math.max(5, Math.round(min / 5) * 5)} min` : min < 600 ? `${app.fmt1(min / 60).replace(',0', '')} h` : `${Math.round(min / 60)} h`);
const lei = (n) => `${n < 10 ? app.fmt1(n) : Math.round(n).toLocaleString('ro-RO')} lei`;
function change(x, less = 'mai puțin', more = 'mai mult') {
  if (x == null) return '';
  const k = Math.abs(x) < 0.03 ? 'same' : x < 0 ? 'down' : 'up';
  return `<span class="edelta ${k}">${k === 'same' ? 'la fel' : `${k === 'up' ? '▲' : '▼'} ${x >= 0.95 ? times(x) : pct(x)} <em>${k === 'up' ? more : less}</em>`}</span>`;
}
function weatherLine(o) {
  if (!o.wx) return '';
  const t = app.fmt1(o.wx.t);
  if (!o.wxp || o.delta == null) return `Afară au fost în medie ${t}°.`;
  const d = o.wx.t - o.wxp.t, cold = Math.abs(d) < 0.5 ? `Afară a fost la fel de frig (${t}°)` : `Afară a fost cu ${app.fmt1(Math.abs(d))}° mai ${d < 0 ? 'frig' : 'cald'} (${t}°)`;
  if (o.adj == null) return `${cold}.`;
  if (Math.abs(o.adj) < 0.06) return `${cold}. Ai consumat cât era de așteptat pe vremea asta.`;
  return `${cold}. Ținând cont de vreme, ai consumat <b>${times(o.adj)} ${o.adj > 0 ? 'mai mult' : 'mai puțin'}</b>.`;
}

// ---------- the bars ----------
function bins(d) {
  const { s, rows } = d, out = [], start = new Date(s.from), y = start.getFullYear(), m = start.getMonth(), day = start.getDate();
  for (let i = 0; i < 400; i++) {
    const t = +(s.p === 'day' ? new Date(y, m, day, i) : s.p === 'year' ? new Date(y, i, 1) : new Date(y, m, day + i)); if (t >= s.end) break;
    if (!out.length || t > out[out.length - 1].t) out.push({ t, z: {}, min: 0 });
  }
  let i = 0;
  for (const r of [...rows].sort((a, b) => a.t - b.t)) {
    if (!r.heatMin || E.zone && r.zone !== E.zone) continue;
    const t = Math.max(r.t, s.from); while (i < out.length - 1 && out[i + 1].t <= t) i++;
    out[i].z[r.zone] = (out[i].z[r.zone] || 0) + r.heatMin; out[i].min += r.heatMin;
  }
  return out;
}
const binName = (s, t) => (s.p === 'day' ? `ora ${new Date(t).getHours()}–${new Date(t).getHours() + 1}` : s.p === 'year' ? dt(t, { month: 'long' }) : dt(t, { weekday: 'long', day: 'numeric', month: 'short' }));
function bars(d, o, list) {
  const s = d.s, max = Math.max(...list.map((b) => b.min)) / 60, W = 340, H = 148, L = 30, T = 8, B = 20, n = list.length, step = (W - L) / n, bw = Math.min(26, step * 0.7);
  if (!max) return '<p class="muted center" style="padding:22px 0">Nu s-a încălzit deloc în perioada asta.</p>';
  const top = [0.5, 1, 2, 3, 4, 6, 8, 12, 16, 20, 24, 32, 40, 48, 64, 80, 96].find((x) => x >= max) || Math.ceil(max / 100) * 100, y = (v) => T + (top - v) / top * (H - T - B), sel = list.some((b) => b.t === E.sel);
  let g = '';
  for (const v of [0, top / 2, top]) g += `<line x1="${L}" x2="${W}" y1="${y(v).toFixed(1)}" y2="${y(v).toFixed(1)}" stroke="#2A3750" stroke-width="1"/><text x="${L - 5}" y="${(y(v) + 3.5).toFixed(1)}" text-anchor="end" font-size="10" fill="#9AA8BF">${v && v < 1 ? Math.round(v * 60) + 'm' : app.fmt1(v).replace(',0', '') + (v ? 'h' : '')}</text>`;
  list.forEach((b, i) => {
    const cx = L + step * (i + 0.5), x = (cx - bw / 2).toFixed(1), lab = s.p === 'day' ? (i % 6 ? '' : `${i}:00`) : s.p === 'week' ? dt(b.t, { weekday: 'short' }) : s.p === 'month' ? (i % 7 ? '' : i + 1) : dt(b.t, { month: 'short' }).slice(0, 3);
    let acc = 0, bar = '';
    for (const z of o.zones) { const v = (b.z[z.code] || 0) / 60; if (!v) continue; const h = y(acc) - y(acc + v); acc += v; bar += `<rect x="${x}" y="${y(acc).toFixed(1)}" width="${bw.toFixed(1)}" height="${Math.max(0.8, h - (h > 3 ? 1.2 : 0)).toFixed(1)}" rx="${Math.min(2.5, bw / 3).toFixed(1)}" fill="${z.color}"/>`; }
    g += `<g data-act="e:bar" data-t="${b.t}" opacity="${sel && b.t !== E.sel ? 0.38 : 1}"><rect x="${(cx - step / 2).toFixed(1)}" y="0" width="${step.toFixed(1)}" height="${H}" fill="transparent"/>${bar}${lab === '' ? '' : `<text x="${cx.toFixed(1)}" y="${H - 5}" text-anchor="${s.p === 'day' && !i ? 'start' : 'middle'}" font-size="10" fill="#9AA8BF">${lab}</text>`}</g>`;
  });
  return `<svg class="ebars" viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Ore de încălzire">${g}</svg>`;
}
function barText(d, o, list) {
  const top = list.reduce((a, b) => (b.min > a.min ? b : a), list[0]), b = list.find((x) => x.t === E.sel) || top; if (!top.min) return '';
  const t = d.s.p === 'day' ? outside(b.t) : d.s.p === 'year' ? null : (weather(b.t, Math.min(b.t + 24 * HOUR, Date.now())) || {}).t;
  const parts = E.zone ? '' : o.zones.filter((z) => b.z[z.code]).map((z) => `<span><i class="swatch" style="background:${z.color}"></i>${app.esc(z.label)} ${app.heatText(b.z[z.code])}</span>`).join('');
  return `<div class="ebar"><p>${b.t === E.sel ? '' : 'Cel mai mult: '}<b>${binName(d.s, b.t)}</b>, ${app.heatText(b.min)}${t == null ? '' : ` <em>afară ${app.fmt1(t)}°</em>`}</p>${parts ? `<div class="eparts">${parts}</div>` : ''}</div>`;
}

// ---------- what can be changed ----------
function tips(d, o) {
  const out = [], k = perUnit(), s = d.s, money = (u) => (k ? `, ${lei(u * k)}` : ''), big = o.zones.reduce((a, z) => (z.units > a.units ? z : a), o.zones[0]), un = (u) => u / (o.units / (o.min || 1));
  const lost = o.zones.filter((z) => (app.state.live[z.code] || {}).online === false);
  if (lost.length) out.push({ i: 'warn', t: `${lost.map((z) => app.esc(z.label)).join(', ')}: fără semnal`, x: 'Până revine, orele de aici nu sunt sigure. De obicei sunt bateriile termostatului.' });
  const list = [];
  if (o.waste.min >= 30 && un(o.waste.save) >= 20) {
    const z = [...o.zones].sort((a, b) => b.empty - a.empty)[0];
    list.push({ i: 'home', v: o.waste.save, t: 'Casa goală, dar caldă', x: `${app.heatText(o.waste.min)} de încălzire fără rezervare, la ${app.fmt1(o.waste.set)}° în medie${z.empty > o.empty * 0.5 ? `, mai ales la ${app.esc(z.label)}` : ''}. La ${app.fmt(o.house.eco)}° ajungea mult mai puțin.`, b: o.house.auto ? ['auto', 'Vezi încălzirea automată'] : ['auto', 'Deschide încălzirea automată'] });
  }
  if (o.cool.min >= 30 && un(o.cool.save) >= 20) list.push({ i: 'moon', v: o.cool.save, t: 'Noaptea e mai cald decât trebuie', x: `Între 23 și 6 ai ținut ${app.fmt1(o.cool.set)}° în medie. Pentru somn ajung de obicei ${NIGHT}°.` });
  list.sort((a, b) => b.v - a.v); out.push(...list);
  const days = Math.max(1, (s.to - s.from) / 864e5);
  for (const z of o.zones) { const n = (z.now || {}).starts || 0; if (n / days >= 8 && z.min / n < 14) { out.push({ i: 'info', t: `${app.esc(z.label)} pornește des, pe termen scurt`, x: `${Math.round(n / days)} porniri pe zi, câte ${Math.max(5, Math.round(z.min / n))} minute. Vezi dacă termostatul stă în curent, lângă o ușă sau o fereastră.` }); break; } }
  const risen = o.zones.filter((z) => z.delta != null && z.delta > 0.25 && z.min > 120 && (o.delta == null || z.delta > o.delta + 0.15)).sort((a, b) => b.min * b.delta - a.min * a.delta)[0];
  if (risen) out.push({ i: 'up', t: `${app.esc(risen.label)} a crescut cel mai mult`, x: `${times(risen.delta).replace(/^./, (c) => c.toUpperCase())} mai mult ${versus(s)}${risen.now.avgSet - risen.was.avgSet > 0.4 ? `, iar termostatul a stat cu ${app.fmt1(risen.now.avgSet - risen.was.avgSet)}° mai sus` : ''}.` });
  const item = (x) => `<div class="etip ${x.v ? 't-save' : ''} t-${x.i}"><i>${IC[x.i]}</i><div><b>${x.t}</b><p>${x.x}</p>${x.v ? `<p class="ewin">Economie posibilă: cam ${est(un(x.v))}${money(x.v)}</p>` : ''}${x.b ? `<button class="w-btn" data-act="${x.b[0]}">${x.b[1]}</button>` : ''}</div></div>`;

  // "what if": heat needed is in proportion to the difference between inside and outside
  let less = '';
  if (o.wx && o.min >= 30) {
    const u = o.zones.reduce((a, z) => a + (z.min && z.now.avgTemp - o.wx.t > 4 ? z.units * Math.min(0.9, E.less / (z.now.avgTemp - o.wx.t)) : 0), 0), part = u / o.units;
    if (part > 0) less = `<div class="eif"><p><b>Dacă ții casa mai rece cu</b></p><div class="seg two">${[1, 2, 3].map((n) => `<button data-act="e:less" data-n="${n}" class="${n === E.less ? 'active' : ''}" aria-pressed="${n === E.less}">${n}°</button>`).join('')}</div><p class="eres"><b>−${pct(part)}</b><span>cam ${est(un(u))}${money(u)}<br>${s.p === 'day' ? 'în ziua asta' : `în perioada asta`}</span></p></div>`;
  }
  return `<div class="card soft"><h3 class="h">Cum consumi mai puțin</h3>${out.length ? out.map(item).join('') : `<div class="etip t-good"><i>${IC.ok}</i><div><b>Nu văd risipă</b><p>Nimic ieșit din comun în perioada asta.</p></div></div>`}${less}</div>`;
}
const I = (p) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${p}</svg>`;
const IC = {
  warn: I('<path d="M12 9v4M12 17h.01M10.3 3.9 2.5 17.5A2 2 0 0 0 4.2 20.5h15.6a2 2 0 0 0 1.700-3L13.7 3.9a2 2 0 0 0-3.4 0z"/>'), info: I('<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>'),
  home: I('<path d="M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z"/>'), moon: I('<path d="M20 14.500A8.500 8.500 0 1 1 9.500 4a7 7 0 0 0 10.500 10.500z"/>'), up: I('<path d="M4 17l6-6 4 4 6-8M15 7h5v5"/>'),
  ok: I('<path d="M5 12.500l4.500 4.500L19 7.500"/>'), left: I('<path d="M15 18l-6-6 6-6"/>'), right: I('<path d="M9 6l6 6-6 6"/>'),
  bolt: I('<path d="M13 2.500 5 13.500h6l-1 8 8-11h-6z"/>'), bill: I('<path d="M6 3h12v18l-3-2-3 2-3-2-3 2z"/><path d="M9 8h6M9 12h6"/>'),
};
export const icon = () => IC.bolt;

// ---------- pages ----------
const refill = (o) => (o.cover < 0.9 && o.cover > 0 ? `<p class="small muted center">Citirile acoperă ${Math.round(o.cover * 100)}% din perioadă, deci orele sunt mai puține decât în realitate.</p>` : '');
function zonesCard(d, o) {
  const k = perUnit(), sorted = [...o.zones].sort((a, b) => b.units - a.units), w = weights(), area = o.zones.some((z) => w(z.code) !== 1);
  return `<div class="card soft hrows"><h3 class="h">Unde se duce căldura</h3>
    <div class="esplit" role="img" aria-label="Partea fiecărei zone">${sorted.filter((z) => z.units).map((z) => `<i style="flex:${(z.units / o.units).toFixed(4)};background:${z.color}"></i>`).join('')}</div>
    ${sorted.map((z) => `<button class="hrow" data-act="e:zone" data-c="${app.esc(z.code)}"><span class="row between"><span class="row" style="gap:8px"><i class="swatch" style="background:${z.color}"></i><b>${app.esc(z.label)}</b></span><span class="zs-main"><b>${Math.round(z.units / o.units * 100)}%</b> · ${app.heatText(z.min)}${k ? ` · ${lei(z.units * k)}` : ''}</span></span>
      <em>${z.now ? `medie ${app.fmt1(z.now.avgTemp)}°, setat ${app.fmt1(z.now.avgSet)}°` : 'fără citiri'}${z.delta == null ? '' : ` ${change(z.delta)}`}</em></button>`).join('')}
    ${area ? '<p class="small muted">Procentele țin cont de suprafața fiecărei zone.</p>' : ''}</div>`;
}
function whenCard(d, o) {
  const sum = o.guests + o.empty;
  const who = o.house && sum ? `<div class="ewho"><div class="esplit"><i style="flex:${Math.max(0.0001, o.guests / sum).toFixed(4)};background:#7BC67E"></i><i style="flex:${Math.max(0.0001, o.empty / sum).toFixed(4)};background:#8A97AD"></i></div>
      <div class="row between"><span><i class="swatch" style="background:#7BC67E"></i> Cu oaspeți <b>${app.heatText(o.guests)}</b></span><span><i class="swatch" style="background:#8A97AD"></i> Casa goală <b>${app.heatText(o.empty)}</b></span></div><p class="small muted">După rezervările din aplicație. Încălzirea dinaintea sosirii e socotită la oaspeți.</p></div>`
    : `<p class="small muted">Când ai rezervările în aplicație, aici vezi cât s-a încălzit casa goală.</p>`;
  if (!o.hours) return `<div class="card soft"><h3 class="h">Cu oaspeți sau goală</h3>${who}</div>`;
  const max = Math.max(...o.hours, 1), tot = o.hours.reduce((a, b) => a + b, 0);
  return `<div class="card soft"><h3 class="h">La ce ore se încălzește</h3>
    <div class="ehours" role="img" aria-label="Încălzirea pe ore, într-o zi obișnuită">${o.hours.map((v, h) => `<span class="${h >= 23 || h < 6 ? 'n' : ''}"><i style="height:${(v / max * 100).toFixed(0)}%"></i></span>`).join('')}</div>
    <div class="ehl"><span>0</span><span>6</span><span>12</span><span>18</span><span>24</span></div>
    ${tot ? `<p class="small muted">Noaptea, între 23 și 6: <b class="ink">${Math.round(o.night / tot * 100)}%</b> din încălzire.</p>` : ''}
    <h3 class="h" style="margin-top:14px">Cu oaspeți sau goală</h3>${who}</div>`;
}
function keepsCard(o) {
  if (o.keeps.length < 2) return '';
  const max = o.keeps[0].k;
  return `<div class="card soft"><h3 class="h">Cât de repede se răcește</h3>${o.keeps.map((x) => `<div class="ekeep"><span class="row between"><b>${app.esc(x.z.label)}</b><span class="zs-main">un grad în <b>${est(60 / (x.k * 20))}</b></span></span><span class="bar"><i style="width:${(x.k / max * 100).toFixed(0)}%;background:#5AB0FF"></i></span></div>`).join('')}
    <p class="small muted">Noaptea, cu căldura oprită și cu 20° diferență față de afară. ${app.esc(o.keeps[0].z.label)} pierde cel mai repede: acolo ajută cel mai mult ferestrele și izolația.</p></div>`;
}
function billCard() {
  const b = bill(), k = perUnit();
  if (!b || !b.lei) return `<button class="nav1 soft autoc" data-act="e:bill"><i>${IC.bill}</i><span><b>Vezi și în lei</b><em>pune o factură și împart costul pe zone</em></span>${IC.right}</button>`;
  return `<button class="nav1 soft autoc" data-act="e:bill"><i>${IC.bill}</i><span><b>Factura: ${lei(b.lei)}</b><em class="${k ? '' : 'w'}">${dt(b.from, { day: 'numeric', month: 'short' })} – ${dt(b.to, { day: 'numeric', month: 'short', year: 'numeric' })}${k ? '' : ': prea puține citiri în perioada ei, nu pot calcula'}</em></span>${IC.right}</button>`;
}
export function view() {
  const s = now(), d = E.d[keyOf(s)], busy = E.busy.has(keyOf(s));
  const top = `<div class="seg two">${PS.map(([k, l]) => `<button data-act="e:p" data-p="${k}" class="${k === E.p ? 'active' : ''}" aria-pressed="${k === E.p}">${l}</button>`).join('')}</div>
    <div class="eper"><button class="mini-i" data-act="e:go" data-n="-1" aria-label="Perioada dinainte">${IC.left}</button><b>${name(s)}</b><button class="mini-i" data-act="e:go" data-n="1" ${s.off >= 0 ? 'disabled' : ''} aria-label="Perioada următoare">${IC.right}</button></div>`;
  const old = d && E.error && !busy && Date.now() - d.at > 10 * MIN ? `<p class="zlost">${app.esc(E.error)} Arăt ce știam ${new Date(d.at).toLocaleString('ro-RO', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}.</p>` : '';
  const page = (x) => `<section class="screen">${app.head('Energie')}${top}${old}${x}</section>`;
  if (!d) return page(`<div class="card soft"><p class="muted">${busy || !E.error ? 'Se citesc termostatele…' : app.esc(E.error)}</p>${busy || !E.error ? '' : '<button class="ghost wide" data-act="e:retry">Încearcă din nou</button>'}</div>`);
  const o = look(d), one = E.zone && o.zones.find((z) => z.code === E.zone), k = perUnit(), list = bins(d);
  if (!d.cur.length) return page(`<div class="card soft"><p class="muted">Nu am citiri din perioada asta. Înregistrarea a început mai târziu.</p></div>`);
  const min = one ? one.min : o.min, units = one ? one.units : o.units, frac = (s.to - s.from) / (s.end - s.from), delta = one ? one.delta : o.delta;
  const guess = s.live && (s.p === 'week' || s.p === 'month') && frac > 0.25 && frac < 0.95 && min > 60 ? `<p class="small muted">În ritmul ăsta ajungi la cam ${est(min / frac)}${k ? ` (${lei(units * k / frac)})` : ''} până la sfârșitul ${s.p === 'week' ? 'săptămânii' : 'lunii'}.</p>` : '';
  const pick = `<div class="hz"><button data-act="e:zone" data-c="" class="${one ? '' : 'active'}" aria-pressed="${!one}">Toate</button>${o.zones.map((z) => `<button data-act="e:zone" data-c="${app.esc(z.code)}" class="${one === z ? 'active' : ''}" aria-pressed="${one === z}"><i class="swatch" style="background:${z.color}"></i>${app.esc(z.label)}</button>`).join('')}</div>`;
  return page(`
    <div class="card soft ehero"><div class="row between"><p class="ebig"><b>${app.heatText(min)}</b>${k ? `<span>cam ${lei(units * k)}</span>` : ''}</p>${change(delta)}</div>
      <p class="small muted">de încălzire${one ? ` la ${app.esc(one.label)}` : ', toate zonele adunate'}${delta == null ? '' : `, ${versus(s)}`}</p>
      ${one || !weatherLine(o) ? '' : `<p class="ewx">${weatherLine(o)}</p>`}
      ${bars(d, o, list)}${barText(d, o, list)}${guess}</div>
    ${pick}
    ${tips(d, o)}${zonesCard(d, o)}${whenCard(d, o)}${keepsCard(o)}${billCard()}${refill(o)}
    <p class="small muted center">Orele sunt măsurate de termostate, din 5 în 5 minute. Economiile${k ? ' și leii' : ''} sunt estimări.</p>`);
}
// On Climate, above the history.
export function card() {
  const d = week(), o = d && look(d);
  return `<button class="nav1 soft autoc" data-act="energy"><i class="ebolt">${IC.bolt}</i><span><b>Energie și economii</b><em>${o ? `${name(d.s).toLowerCase()}: ${app.heatText(o.min)} de încălzire` : 'unde se duce căldura, pe zi, săptămână, lună'}</em></span>${o && o.delta != null ? change(o.delta, '', '') : ''}${IC.right}</button>`;
}
export function widget() {
  const d = week(); if (!d) return ['<p class="w-none">Cât încălzești și unde poți economisi.</p><div class="w-foot"><button class="w-btn" data-act="energy">Deschide</button></div>'];
  const o = look(d), z = E.zone; E.zone = ''; const l = bins(d); E.zone = z;
  const max = Math.max(...l.map((b) => b.min), 1), t = dayKey(Date.now());
  return [`<p class="w-big">${app.heatText(o.min)}</p><p class="w-sub">${name(d.s).toLowerCase()}</p><span class="w-bars seven" aria-hidden="true">${l.map((b) => `<i class="${dayKey(b.t) === t ? 'tnow' : ''}" style="height:${Math.max(6, b.min / max * 100).toFixed(0)}%"></i>`).join('')}</span><p class="w-sub">${o.delta == null ? 'încălzire, pe zile' : Math.abs(o.delta) < 0.03 ? 'la fel ca săptămâna dinainte' : `${times(o.delta)} ${o.delta < 0 ? 'mai puțin' : 'mai mult'}`}</p>`];
}

// ---------- the bill ----------
const iso = (t) => { const d = new Date(t); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
const day = (s) => { const [y, m, d] = String(s).split('-').map(Number); return +new Date(y, m - 1, d); };
const num = (s) => { const n = Number(String(s || '').replace(/\s/g, '').replace(',', '.')); return Number.isFinite(n) ? n : 0; };
function openBill() {
  const b = bill() || {}, n = new Date(), from = b.from || +new Date(n.getFullYear(), n.getMonth() - 1, 1), to = b.to || +new Date(n.getFullYear(), n.getMonth(), 0), a = b.area || {}, e = app.esc;
  $sheet.innerHTML = `<div class="shade" data-act="v:close"></div><form class="sheet" id="ebill" novalidate><div class="row between sh-head"><h2 class="title">Factura de încălzire</h2><button type="button" class="iconbtn soft" data-act="v:close" aria-label="Închide"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18"/></svg></button></div>
    <p class="muted">Împart suma după orele măsurate. Pune doar partea pentru încălzire, dacă o știi.</p>
    <label class="field"><span>Suma, în lei</span><input name="lei" inputmode="decimal" autocomplete="off" value="${b.lei ? e(String(b.lei).replace('.', ',')) : ''}"></label>
    <div class="two"><label class="field"><span>De la</span><input name="from" type="date" value="${iso(from)}"></label><label class="field"><span>Până la</span><input name="to" type="date" value="${iso(to)}"></label></div>
    <h3 class="h" style="margin-top:6px">Suprafața, în m²</h3><p class="small muted">Opțional. O zonă mare consumă mai mult într-o oră decât una mică, deci împărțirea iese mai corectă.</p>
    <div class="earea">${app.state.zones.map((z) => `<label class="field"><span>${e(z.label)}</span><input name="a:${e(z.code)}" inputmode="decimal" autocomplete="off" value="${a[z.code] ? e(String(a[z.code]).replace('.', ',')) : ''}"></label>`).join('')}</div>
    <div class="sh-foot">${b.lei ? '<button type="button" class="ghost" data-act="v:close" data-nobill="1">Șterge</button>' : ''}<button class="primary" type="submit">Salvează</button></div></form>`;
  $sheet.hidden = false; document.body.classList.add('locked');
}
$sheet.addEventListener('click', (ev) => { if (ev.target.closest('[data-nobill]')) { app.store.set('energyBill', null); app.render(); } }, true);
document.addEventListener('submit', async (ev) => {
  const f = ev.target; if (f.id !== 'ebill') return;
  ev.preventDefault();
  const v = Object.fromEntries([...f.querySelectorAll('[name]')].map((x) => [x.name, x.value])), L = num(v.lei), from = day(v.from), to = day(v.to), area = {};
  if (!(L > 0)) return app.toast('Pune suma din factură.');
  if (!(to >= from)) return app.toast('Verifică perioada facturii.');
  if (from > Date.now()) return app.toast('Perioada facturii e în viitor.');
  for (const z of app.state.zones) { const m = num(v[`a:${z.code}`]); if (m > 0) area[z.code] = m; }
  const btn = f.querySelector('.primary'); btn.disabled = true; btn.textContent = 'Calculez…';
  try {
    const e = new Date(to); e.setDate(e.getDate() + 1);
    const r = await salus.serviceStats(from, +e);
    app.store.set('energyBill', { lei: L, from, to, area, z: Object.fromEntries((r.stats || []).map((x) => [x.zone, { m: x.heatMin || 0, c: x.coverage || 0 }])) });
    app.closeSheet(); app.render(); app.toast(perUnit() ? 'Salvat. Vezi acum și costul.' : 'Salvat, dar am prea puține citiri din perioada facturii.');
  } catch (x) { btn.disabled = false; btn.textContent = 'Salvează'; app.toast(x.message === 'NOT_LOGGED_IN' ? 'Intră din nou în cont.' : 'Nu am putut citi orele. Încearcă din nou.'); }
});

// ---------- events ----------
export function click(act, el) {
  if (!act.startsWith('e:')) return false;
  if (act === 'e:bar') { const t = Number(el.dataset.t); E.sel = E.sel === t ? null : t; app.vibrate(6); app.render(); }
  else if (act === 'e:p') { E.p = el.dataset.p; E.off = null; E.sel = null; app.vibrate(6); load(); app.render(); }
  else if (act === 'e:go') { E.off = Math.min(0, now().off + Number(el.dataset.n)); E.sel = null; app.vibrate(6); load(); app.render(); }
  else if (act === 'e:zone') { E.zone = E.zone === el.dataset.c ? '' : el.dataset.c; app.vibrate(6); app.render(); if (el.classList.contains('hrow')) scrollTo({ top: 0, behavior: 'smooth' }); }
  else if (act === 'e:less') { E.less = Number(el.dataset.n); app.vibrate(6); app.render(); }
  else if (act === 'e:bill') openBill();
  else if (act === 'e:retry') { E.error = ''; app.render(); salus.registerService().catch(() => {}).then(() => load(true)); }
  return true;
}
