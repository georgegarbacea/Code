import * as salus from './salus.js';
import * as vila from './vila.js';
import * as energy from './energy.js';
import * as solar from './solar.js';
import { registerPlugin, Capacitor } from '@capacitor/core';
import { App as NativeApp } from '@capacitor/app';

// Native home-screen widget (Android); does nothing in a browser.
const GeovilaWidget = registerPlugin('GeovilaWidget');
const isNative = () => { try { return Capacitor.isNativePlatform(); } catch { return false; } };

const APP_VERSION = '2.17.0';
const $app = document.getElementById('app');
const $toast = document.getElementById('toast');

// Display names and order for the four zones (matched on the gateway name).
const ZONES = [
  { key: 'parter', match: /parter/i, label: 'Parter' },
  { key: 'etaj1', match: /etaj/i, label: 'Etaj 1' },
  { key: 'mansarda', match: /mansard/i, label: 'Mansardă' },
  { key: 'casamica', match: /casa\s*mica|casamica/i, label: 'Casa mică' },
];
const DEFAULT_SCENES = [
  { id: 'vin', label: 'Sosire', t: 21, color: '#F59A45' },
  { id: 'plec', label: 'Plecare', t: 12, color: '#F59A45' },
  { id: 'inghet', label: 'Antiîngheț', t: 7, color: '#F59A45' },
];
const PRESETS = [12, 18, 20, 21, 22];
const MIN = 60000, HOUR = 3600e3, DAY = 24 * HOUR;
const RANGES = [
  { h: 24, label: '24 h', name: 'ultimele 24 de ore', line: 5 * MIN, bar: HOUR, barName: 'pe oră' },
  { h: 168, label: '7 zile', name: 'ultimele 7 zile', line: 30 * MIN, bar: DAY, barName: 'pe zi' },
  { h: 720, label: '30 zile', name: 'ultimele 30 de zile', line: 2 * HOUR, bar: DAY, barName: 'pe zi' },
  { h: 2160, label: '3 luni', name: 'ultimele 3 luni', line: 6 * HOUR, bar: 7 * DAY, barName: 'pe săptămână' },
  { h: 4320, label: '6 luni', name: 'ultimele 6 luni', line: 12 * HOUR, bar: 7 * DAY, barName: 'pe săptămână' },
  { h: 8760, label: '1 an', name: 'ultimul an', line: DAY, bar: 30 * DAY, barName: 'pe lună' },
];
const ZONE_COLORS = ['#F59A45', '#6EE7B7', '#C4A5FF', '#FDE68A'];
const DIAL = { c: 125, r: 100, arc: 471.24, full: 628.32 };
// Moieciu de Sus (GeoNames), with the house's real altitude so the temperature is corrected for 1100 m.
const MOIECIU = { lat: 45.4433, lon: 25.3304, elev: 1100 };

function store0(k, d) { try { return JSON.parse(localStorage.getItem('gt.' + k)) || d; } catch { return d; } }   // `store` is not there yet
const state = {
  view: 'loading', // loading | login | home | zone | settings
  zones: [], // {key,label,name,code,gatewayName, ...live}
  live: {}, // code -> state from cloud
  pending: {}, // code -> {target, since}
  selected: null,
  loading: false,
  lastUpdate: null,
  outside: null,
  error: '',
  modal: null,
  confirmed: {}, // code -> time the thermostat confirmed a command
  dragging: false,
  range: 24, // history range in hours
  histZone: '', // the zone whose history is shown; empty: all
  outsideHist: [], // [[ms, temp]]
  hist: {}, // code -> [[minute, temp, setpoint, running]]
  service: null, // status of the recording service
  serviceError: '',
  remote: store0('remote', {}), // range hours -> { series, heat, stats, from, to, at }
  remoteLoading: false,
  outsideLong: [], // daily means for the past year
};

// ---------- helpers ----------
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmt = (n) => (n == null ? '–' : (Number.isInteger(n) ? String(n) : n.toFixed(1)).replace('.', ','));
const store = {
  get(k, d) { try { const v = localStorage.getItem('gt.' + k); return v == null ? d : JSON.parse(v); } catch { return d; } },
  set(k, v) { try { localStorage.setItem('gt.' + k, JSON.stringify(v)); } catch { /* ignore */ } },
};
function scenes() {
  const saved = store.get('scenes', []);
  return DEFAULT_SCENES.map((d) => { const s = saved.find((x) => x.id === d.id); return { ...d, t: s ? s.t : d.t }; });
}

function lerpHex(a, b, k) {
  const pa = [1, 3, 5].map((i) => parseInt(a.slice(i, i + 2), 16));
  const pb = [1, 3, 5].map((i) => parseInt(b.slice(i, i + 2), 16));
  return '#' + pa.map((v, i) => Math.round(v + (pb[i] - v) * k).toString(16).padStart(2, '0')).join('');
}
// Blue when cold, orange around 20°, red towards 30°.
function tempColor(t) {
  // light blue -> ice white -> gold -> orange -> red, without the grey a straight blue-orange mix gives
  const stops = [[5, '#6CC8FF'], [11, '#BFE6FF'], [14.5, '#FFE3A3'], [20, '#FF9F43'], [30, '#FF4D3D']];
  if (t <= stops[0][0]) return stops[0][1];
  for (let i = 1; i < stops.length; i++) {
    if (t <= stops[i][0]) return lerpHex(stops[i - 1][1], stops[i][1], (t - stops[i - 1][0]) / (stops[i][0] - stops[i - 1][0]));
  }
  return stops[stops.length - 1][1];
}
function dialGeom(t) {
  const k = Math.max(0, Math.min(1, (t - 5) / 25));
  const a = (135 + k * 270) * Math.PI / 180;
  return { len: k * DIAL.arc, x: DIAL.c + DIAL.r * Math.cos(a), y: DIAL.c + DIAL.r * Math.sin(a) };
}
// The dial ring painted from light blue (5°) through orange (20°) to red (30°);
// the set temperature reveals it up to the knob through a mask.
let dialGradCache = '';
function dialGradient() {
  if (dialGradCache) return dialGradCache;
  const N = 60, c = DIAL.c, r = DIAL.r, pt = (deg) => [c + r * Math.cos(deg * Math.PI / 180), c + r * Math.sin(deg * Math.PI / 180)];
  let out = '';
  for (let i = -2; i < N + 2; i++) {
    const a0 = 135 + i * 270 / N - 0.4, a1 = 135 + (i + 1) * 270 / N + 0.4;
    const k = Math.max(0, Math.min(1, (i + 0.5) / N));
    const [x0, y0] = pt(a0), [x1, y1] = pt(a1);
    out += `<path d="M${x0.toFixed(2)} ${y0.toFixed(2)}A${r} ${r} 0 0 1 ${x1.toFixed(2)} ${y1.toFixed(2)}" fill="none" stroke="${tempColor(5 + 25 * k)}" stroke-width="20"/>`;
  }
  return (dialGradCache = out);
}
function vibrate(ms) { try { if (navigator.vibrate) navigator.vibrate(ms); } catch { /* optional */ } }

// ---------- history (kept on the phone, recorded while the app is open) ----------
function record() {
  const now = Math.floor(Date.now() / 60000);
  for (const z of state.zones) {
    const live = state.live[z.code];
    if (!live || live.temp == null) continue;
    const arr = state.hist[z.code] || (state.hist[z.code] = []);
    const last = arr[arr.length - 1];
    const row = [now, live.temp, live.setpoint, live.running ? 1 : 0];
    if (!last || now - last[0] >= 5 || last[1] !== row[1] || last[2] !== row[2] || last[3] !== row[3]) arr.push(row);
    const cut = now - 14 * 24 * 60;
    while (arr.length && arr[0][0] < cut) arr.shift();
  }
  store.set('hist', state.hist);
}
// Minutes since this zone started heating, when the start was seen; otherwise null.
function heatingMinutes(code) {
  const arr = state.hist[code] || [];
  let i = arr.length - 1;
  if (i < 0 || arr[i][3] !== 1) return null;
  while (i > 0 && arr[i - 1][3] === 1 && arr[i][0] - arr[i - 1][0] <= 10) i--;
  if (i === 0 || arr[i][0] - arr[i - 1][0] > 10) return null;
  return Math.max(1, Math.floor(Date.now() / 60000) - arr[i][0]);
}
function durText(min) { return min < 60 ? `${min} min` : `${Math.floor(min / 60)} h ${min % 60} min`; }

let chartSeq = 0;
function chart(series, hours) {
  const cid = 'c' + (++chartSeq);
  const W = 340, H = 200, L = 30, R = 8, T = 10, B = 22;
  const now = Date.now(), t0 = now - hours * 3600e3;
  const ss = series.map((s) => ({ ...s, points: s.points.filter((p) => p[0] >= t0 && p[0] <= now && p[1] != null) })).filter((s) => s.points.length);
  if (!ss.some((s) => s.points.length > 1)) return '<p class="small muted" style="padding:18px 0;text-align:center">Încă nu sunt destule date pentru grafic.</p>';
  const vals = ss.flatMap((s) => s.points.map((p) => p[1]));
  const lo = Math.floor(Math.min(...vals) - 1), hi = Math.ceil(Math.max(...vals) + 1);
  const x = (t) => L + (t - t0) / (now - t0) * (W - L - R);
  const y = (v) => T + (hi - v) / (hi - lo) * (H - T - B);
  let g = '', defs = '';
  for (let i = 0; i <= 4; i++) {
    const v = lo + (hi - lo) * i / 4, yy = y(v).toFixed(1);
    g += `<line x1="${L}" x2="${W - R}" y1="${yy}" y2="${yy}" stroke="#1E2A40" stroke-width="1" stroke-dasharray="2 4"/><text x="${L - 5}" y="${(+yy + 4).toFixed(1)}" text-anchor="end" font-size="10" fill="#9AA8BF">${Math.round(v)}°</text>`;
  }
  for (let i = 0; i <= 4; i++) {
    const t = t0 + (now - t0) * i / 4, d = new Date(t);
    const lab = i === 4 ? 'acum' : hours <= 48 ? d.toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' }) : d.toLocaleDateString('ro-RO', { day: '2-digit', month: '2-digit' });
    g += `<text x="${x(t).toFixed(1)}" y="${H - 6}" text-anchor="${i === 0 ? 'start' : i === 4 ? 'end' : 'middle'}" font-size="10" fill="#9AA8BF">${lab}</text>`;
  }
  const ordered = [...ss.filter((s) => s.area), ...ss.filter((s) => !s.area)];
  ordered.forEach((s, si) => {
    let d = '', prev = null;
    for (const p of s.points) {
      const px = x(p[0]).toFixed(1), py = y(p[1]).toFixed(1);
      if (!prev || (s.gapMs && p[0] - prev[0] > s.gapMs)) d += `M${px} ${py}`;
      else d += s.step ? `H${px}V${py}` : `L${px} ${py}`;
      prev = p;
    }
    if (s.area) {
      const gid = `${cid}a${si}`, base = (H - B).toFixed(1);
      const pts = s.points, x0 = x(pts[0][0]).toFixed(1), x1 = x(pts[pts.length - 1][0]).toFixed(1);
      defs += `<linearGradient id="${gid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${s.color}" stop-opacity=".45"/><stop offset="1" stop-color="${s.color}" stop-opacity="0"/></linearGradient>`;
      g += `<path d="${d}L${x1} ${base}L${x0} ${base}Z" fill="url(#${gid})"/>`;
    }
    if (!s.dashed) g += `<path d="${d}" fill="none" stroke="${s.color}" stroke-width="6" stroke-linejoin="round" stroke-linecap="round" opacity=".18"/>`;
    g += `<path d="${d}" fill="none" stroke="${s.color}" stroke-width="${s.dashed ? 1.5 : s.area ? 2 : 2.4}" stroke-linejoin="round" stroke-linecap="round" ${s.dashed ? 'stroke-dasharray="4 4"' : ''}/>`;
  });
  // marker on the latest value of each line
  for (const s of ss) {
    if (s.dashed) continue;
    const last = s.points[s.points.length - 1];
    g += `<circle cx="${x(last[0]).toFixed(1)}" cy="${y(last[1]).toFixed(1)}" r="3.5" fill="${s.color}" stroke="#0A111D" stroke-width="2"/>`;
  }
  const legend = ss.map((s) => `<span class="row" style="gap:5px">${s.area ? `<i style="width:14px;height:10px;border-radius:3px;background:linear-gradient(${s.color}99,${s.color}11);border-top:2px solid ${s.color};display:inline-block"></i>` : `<i style="width:14px;height:0;border-top:${s.dashed ? '2px dashed' : '3px solid'} ${s.color};display:inline-block"></i>`}${esc(s.label)}${s.dashed ? '' : ` <b style="color:var(--ink)">${fmt(s.points[s.points.length - 1][1])}°</b>`}</span>`).join('');
  return `<svg viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Grafic de temperatură"><defs>${defs}</defs>${g}</svg><div class="legend small muted">${legend}</div>`;
}
const GAP = 45 * 60e3;
const zonePoints = (code, col) => (state.hist[code] || []).map((r) => [r[0] * 60000, r[col]]);
const outsideSeries = (hours = 24) => {
  let points = state.outsideHist;
  if (hours > 168 && state.outsideLong.length) {
    const firstRecent = points.length ? points[0][0] : Infinity;
    points = [...state.outsideLong.filter((p) => p[0] < firstRecent), ...points];
  }
  return { label: 'Afară', color: '#5AB0FF', area: true, points };
};
const mean = (a) => (a.length ? a.reduce((x, y) => x + y, 0) / a.length : null);
const fmt1 = (v) => (v == null ? '–' : v.toFixed(1).replace('.', ','));
function heatText(min) {
  if (!min) return '0 h';
  if (min < 60) return `${min} min`;
  if (min < 600) return `${Math.floor(min / 60)} h ${String(min % 60).padStart(2, '0')}`;
  return `${Math.round(min / 60)} h`;
}

// Stacked bars: heating hours per bucket, one colour per zone.
function barChart(rows, zones, from, to, bucket) {
  const W = 340, H = 150, L = 36, R = 8, T = 8, B = 20;
  const byT = new Map();
  for (const r of rows) { if (!byT.has(r.t)) byT.set(r.t, {}); byT.get(r.t)[r.zone] = (r.heatMin || 0) / 60; }
  const totals = [...byT.values()].map((o) => Object.values(o).reduce((a, b) => a + b, 0));
  const max = Math.max(...totals, 0);
  if (!max) return '<p class="small muted" style="padding:14px 0;text-align:center">Nicio zonă nu a încălzit în această perioadă.</p>';
  const top = max <= 1 ? 1 : max <= 4 ? Math.ceil(max) : Math.ceil(max / 4) * 4;
  const x = (t) => L + (t - from) / (to - from) * (W - L - R);
  const y = (v) => T + (top - v) / top * (H - T - B);
  const bw = Math.max(1.5, bucket / (to - from) * (W - L - R) * 0.72);
  let g = '';
  for (let i = 0; i <= 2; i++) {
    const v = top * i / 2, yy = y(v).toFixed(1);
    g += `<line x1="${L}" x2="${W - R}" y1="${yy}" y2="${yy}" stroke="#1E2A40" stroke-dasharray="2 4"/><text x="${L - 5}" y="${(+yy + 3.5).toFixed(1)}" text-anchor="end" font-size="10" fill="#9AA8BF">${Number.isInteger(v) ? v : v.toFixed(1)} h</text>`;
  }
  for (const [t, o] of byT) {
    let acc = 0;
    const cx = x(Math.max(from, t) + (Math.min(to, t + bucket) - Math.max(from, t)) / 2);
    zones.forEach((z, i) => {
      const v = o[z.code] || 0; if (!v) return;
      const y1 = y(acc + v), h = y(acc) - y1; acc += v;
      g += `<rect x="${(cx - bw / 2).toFixed(1)}" y="${y1.toFixed(1)}" width="${bw.toFixed(1)}" height="${Math.max(0.6, h).toFixed(1)}" rx="${Math.min(2, bw / 3).toFixed(1)}" fill="${ZONE_COLORS[i % 4]}"/>`;
    });
  }
  const hours = (to - from) / HOUR;
  for (let i = 0; i <= 4; i++) {
    const t = from + (to - from) * i / 4, d = new Date(t);
    const lab = i === 4 ? 'acum' : hours <= 48 ? d.toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' }) : d.toLocaleDateString('ro-RO', { day: '2-digit', month: '2-digit' });
    g += `<text x="${x(t).toFixed(1)}" y="${H - 5}" text-anchor="${i === 0 ? 'start' : i === 4 ? 'end' : 'middle'}" font-size="10" fill="#9AA8BF">${lab}</text>`;
  }
  return `<svg viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Ore de funcționare">${g}</svg>`;
}

let toastTimer;
function toast(msg) {
  $toast.textContent = msg;
  $toast.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { $toast.hidden = true; }, 4000);
}

function greeting() {
  const h = new Date().getHours();
  return h < 11 ? 'Bună dimineața' : h < 18 ? 'Bună ziua' : 'Bună seara';
}

const ICON = {
  flame: (c) => `<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="${c}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 22c4 0 7-2.7 7-6.8 0-3.6-2.4-6-4.2-8.2-.6 2-1.8 3.2-3.3 3.6C11.8 7 10.6 4.3 8.5 2 8.3 6 5 8.6 5 13.4 5 18.6 8.2 22 12 22Z"/></svg>`,
  fire: (size) => `<svg class="flame" width="${size}" height="${size}" viewBox="0 0 24 24" role="img" aria-label="Încălzește"><path fill="#FF7A1A" d="M12 22c4 0 7-2.7 7-6.8 0-3.6-2.4-6-4.2-8.2-.6 2-1.8 3.2-3.3 3.6C11.8 7 10.6 4.3 8.5 2 8.3 6 5 8.6 5 13.4 5 18.6 8.2 22 12 22Z"/><path class="flame-in" fill="#FFD166" d="M12 21c2.2 0 3.8-1.5 3.8-3.7 0-2-1.3-3.3-2.3-4.5-.3 1.1-1 1.8-1.8 2-.2-1.4-.8-2.6-1.9-3.6-.1 2.1-1.6 3.400-1.600 5.900 0 2.300 1.700 3.900 3.800 3.900Z"/></svg>`,
  chart: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 3v18h18"/><path d="M7 15l4-5 3 3 5-7"/></svg>',
  check: '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="#4ADE80" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12l5 5 9-10"/></svg>',
  scene: {
    vin: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 16l1.5-5a2 2 0 0 1 2-1.500h7a2 2 0 0 1 2 1.500L19 16M4 16h16v3H4zM7 19v1.500M17 19v1.500"/></svg>',
    plec: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 21V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v17M4 21h16M14 12h.01"/></svg>',
    inghet: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M12 2v20M4.900 6.900l14.200 10.200M19.100 6.900 4.900 17.100"/></svg>',
  },
  back: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F1F5FB" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M15 18l-6-6 6-6"/></svg>',
  refresh: (spin) => `<svg class="${spin ? 'spin' : ''}" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F1F5FB" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M21 12a9 9 0 1 1-2.6-6.4M21 4v5h-5"/></svg>`,
  minus: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#5AB0FF" stroke-width="2.5" stroke-linecap="round" aria-hidden="true"><path d="M5 12h14"/></svg>',
  plus: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#FF9F43" stroke-width="2.5" stroke-linecap="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>',
  home: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z"/></svg>',
  gear: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1"/></svg>',
  snow: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#7DD3FC" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M12 2v20M4.9 6.9l14.2 10.2M19.1 6.9 4.9 17.1"/></svg>',
};

const ZICON = {
  parter: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 11 12 4l9 7"/><path d="M5.5 9.5V20h13V9.5"/></svg>',
  etaj1: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3 2.5 8 12 13l9.5-5z"/><path d="M2.5 12 12 17l9.5-5"/><path d="M2.5 16 12 21l9.5-5"/></svg>',
  mansarda: '<svg width="28" height="26" viewBox="0 0 26 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 18 13 7l11 11"/><path d="M5 18h16"/><path d="M18.5 5.5l1-1.5M21 8l1.6-.6M16.5 4.5V3"/></svg>',
  casamica: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 11.5 12 4l9 7.5"/><path d="M5.5 10v10h13V10"/><path d="M10 20v-5h4v5"/></svg>',
};
const UI = {
  chevron: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 6l6 6-6 6"/></svg>',
  thermo: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true"><path d="M10 13.5V5a2 2 0 1 1 4 0v8.5a4 4 0 1 1-4 0z"/><path d="M12 15.5v-4"/></svg>',
  waves: '<svg class="waves" width="26" height="22" viewBox="0 0 26 22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M5 20c-2-3 2-5 0-8s2-5 0-8"/><path d="M13 20c-2-3 2-5 0-8s2-5 0-8"/><path d="M21 20c-2-3 2-5 0-8s2-5 0-8"/></svg>',
  okCircle: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="#7BC67E" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9.5"/><path d="M7.5 12.3l3 3 6-6.5"/></svg>',
  idleCircle: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="#8A97AD" stroke-width="2" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="12" r="9.5"/><path d="M9.5 9v6M14.5 9v6"/></svg>',
  flameOutline: '<svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="#4A5670" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 22c4 0 7-2.7 7-6.8 0-3.6-2.4-6-4.2-8.2-.6 2-1.8 3.2-3.3 3.6C11.8 7 10.6 4.3 8.5 2 8.3 6 5 8.6 5 13.4 5 18.6 8.2 22 12 22Z"/></svg>',
  snowflake: '<svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" aria-hidden="true"><path d="M12 2v20M3.3 7l17.4 10M20.7 7 3.3 17"/><path d="M9.5 3.5 12 6l2.5-2.5M9.5 20.5 12 18l2.5 2.5M3.6 10.4l3.4-.9-.9-3.4M20.4 13.6l-3.4.9.9 3.4M6.1 17.9l.9-3.4-3.4-.9M17.9 6.1l-.9 3.4 3.4.9"/></svg>',
};
ICON.scene = {
  vin: '<svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="7.5" width="18" height="12" rx="2.5"/><path d="M9 7.5V5.5a1.5 1.5 0 0 1 1.5-1.5h3A1.5 1.5 0 0 1 15 5.5v2M8 7.5v12M16 7.5v12"/></svg>',
  plec: '<svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M13 4H6a1.5 1.5 0 0 0-1.5 1.5v13A1.5 1.5 0 0 0 6 20h7"/><path d="M10 12h11M17.5 8.5 21 12l-3.5 3.5"/></svg>',
  inghet: UI.snowflake,
};

// Mountain night scene with the chalet (drawn, no images needed).
// ---------- live sky in the header: sun, moon, clouds, rain, snow ----------
const WX_SNOW = [71, 73, 75, 77, 85, 86];
const WX_RAIN = [51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99];
function wxLabel(code) {
  if (code === 0) return 'Senin';
  if (code === 1) return 'Mai mult senin';
  if (code === 2) return 'Parțial noros';
  if (code === 3) return 'Noros';
  if (code === 45 || code === 48) return 'Ceață';
  if (code >= 51 && code <= 57) return 'Burniță';
  if (code >= 61 && code <= 67) return 'Ploaie';
  if (code === 85 || code === 86) return 'Averse de ninsoare';
  if (WX_SNOW.includes(code)) return 'Ninsoare';
  if (code >= 80 && code <= 82) return 'Averse';
  if (code >= 95) return 'Furtună';
  return 'afară';
}
const ramp = (x, a, b) => Math.max(0, Math.min(1, (x - a) / (b - a)));
function sky() {
  const dbg = store.get('wxDebug', null); // only for trying out a look: { t: 'HH:MM', code, cloud }
  const at = (hm) => { const [h, m] = hm.split(':').map(Number); const d = new Date(); d.setHours(h, m, 0, 0); return d.getTime(); };
  const now = dbg && dbg.t ? at(dbg.t) : Date.now();
  // Sunrise and sunset: from the weather service (kept from the last run), else typical values.
  const wx = state.wx || store.get('wx', null);
  let sr = wx ? wx.sunrise : at('07:45'), ss = wx ? wx.sunset : at('16:40');
  const day0 = (t) => new Date(t).setHours(0, 0, 0, 0);
  const shift = Math.round((day0(now) - day0(sr)) / DAY) * DAY; sr += shift; ss += shift;
  const fresh = wx && Date.now() - (wx.at || 0) < 3 * HOUR;
  const code = dbg ? dbg.code : fresh ? wx.code : 0, cloud = (dbg ? dbg.cloud : fresh ? wx.cloud : 0) / 100;

  const day = now >= sr && now < ss;
  let p;
  if (day) p = (now - sr) / (ss - sr);
  else { const start = now < sr ? ss - DAY : ss, end = now < sr ? sr : sr + DAY; p = (now - start) / (end - start); }
  // Which picture shows: night underneath, then day, dawn and dusk fading over it.
  const dawn = Math.min(ramp(now, sr - 40 * MIN, sr + 10 * MIN), 1 - ramp(now, sr + 30 * MIN, sr + 150 * MIN));
  const dusk = Math.min(ramp(now, ss - 120 * MIN, ss - 15 * MIN), 1 - ramp(now, ss + 5 * MIN, ss + 50 * MIN));
  const dayPic = now >= sr + 10 * MIN && now < ss - 15 * MIN ? 1 : 0;
  const temp = dbg && typeof dbg.temp === 'number' ? dbg.temp : state.outside;
  let snow = WX_SNOW.includes(code), rain = WX_RAIN.includes(code);
  const fog = code === 45 || code === 48;
  let sleet = false;
  if (typeof temp === 'number' && (snow || rain)) {
    if (temp <= 0.5) { snow = true; rain = false; }
    else if (temp <= 2) { sleet = true; snow = true; rain = true; }
    else if (snow && temp >= 4) { snow = false; rain = true; }
  }
  // how hard it falls, 0..1, from the weather code
  const amount = [51, 56, 61, 66, 71, 77, 80, 85].includes(code) ? 0.4 : [53, 63, 73, 81].includes(code) ? 0.7 : [55, 57, 65, 67, 75, 82, 86].includes(code) || code >= 95 ? 1 : 0.6;
  const label = !(snow || rain) ? null : sleet ? 'Lapoviță' : snow ? (amount >= 1 ? 'Ninsoare puternică' : amount <= 0.4 ? 'Ninsoare slabă' : 'Ninsoare') : null;
  return { sr, ss, day, p, dawn, dusk, dayPic, code, cloud, snow, rain, sleet, fog, amount, label, storm: code >= 95, known: !!(dbg || fresh),
    x: 8 + p * 84, y: 58 - Math.sin(Math.PI * p) * 46,
    kind: snow ? 'snow' : rain ? 'rain' : fog ? 'fog' : cloud > 0.6 ? 'cloud' : day ? 'sun' : 'moon' };
}
// ---------- rain and snow: a particle canvas that survives re-renders ----------
const fx = { canvas: null, ctx: null, w: 0, h: 0, dpr: 1, parts: [], splashes: [], mode: '', amount: 0, storm: false, raf: 0, last: 0, t: 0, flake: null };
const rnd = (a, b) => a + Math.random() * (b - a);
function flakeSprite() {
  const c = document.createElement('canvas'); c.width = c.height = 32;
  const g = c.getContext('2d'), gr = g.createRadialGradient(16, 16, 0, 16, 16, 16);
  gr.addColorStop(0, 'rgba(255,255,255,1)'); gr.addColorStop(0.35, 'rgba(245,250,255,.85)'); gr.addColorStop(1, 'rgba(235,245,255,0)');
  g.fillStyle = gr; g.fillRect(0, 0, 32, 32); return c;
}
function newDrop(top) {
  const z = Math.pow(Math.random(), 1.6) * 0.75 + 0.25; // depth: few close, many far
  return { kind: 'rain', z, x: rnd(-0.1, 1.1) * fx.w, y: top ? rnd(-0.2, 1) * fx.h : rnd(-60, -10),
    len: rnd(9, 22) * z * (fx.storm ? 1.35 : 1), v: rnd(620, 980) * (0.55 + 0.45 * z) * (fx.storm ? 1.3 : 1), a: rnd(0.28, 0.62) * z + 0.08,
    ground: fx.h * rnd(0.72, 1.02) };
}
function newFlake(top) {
  const z = Math.pow(Math.random(), 1.4) * 0.8 + 0.2;
  return { kind: 'snow', z, x: rnd(-0.05, 1.05) * fx.w, y: top ? rnd(-0.1, 1) * fx.h : rnd(-30, -6),
    r: rnd(0.9, 2.1) * (0.5 + z * 1.4), v: rnd(22, 46) * (0.45 + 0.75 * z), sway: rnd(4, 18) * z, f: rnd(0.25, 0.9), ph: rnd(0, 6.28), a: rnd(0.55, 0.95) * (0.45 + 0.55 * z) };
}
function fxTarget() {
  const want = fx.mode === 'snow' ? 150 : fx.mode === 'rain' ? 240 : fx.mode === 'sleet' ? 150 : 0;
  return Math.round(want * (0.35 + 0.65 * fx.amount) * Math.min(1.4, fx.w * fx.h / (390 * 214)));
}
function fxSpawn(top) {
  if (fx.mode === 'sleet') return Math.random() < 0.55 ? newDrop(top) : newFlake(top);
  return fx.mode === 'snow' ? newFlake(top) : newDrop(top);
}
function fxStep(now) {
  fx.raf = 0;
  if (!fx.canvas || !fx.canvas.isConnected || !fx.mode || document.hidden) { fx.last = 0; return; }
  const dt = Math.min(0.05, fx.last ? (now - fx.last) / 1000 : 0.016); fx.last = now; fx.t += dt;
  const { ctx, w, h } = fx;
  // wind wanders slowly, gusts now and then
  const wind = Math.sin(fx.t * 0.23) * 0.6 + Math.sin(fx.t * 0.071 + 1.3) * 0.4 + (fx.storm ? 0.9 : 0.25);
  ctx.clearRect(0, 0, w, h);
  const target = fxTarget();
  while (fx.parts.length < target) fx.parts.push(fxSpawn(fx.parts.length < target * 0.6 && fx.t < 0.5));
  if (fx.parts.length > target) fx.parts.length = target;
  ctx.lineCap = 'round';
  for (let i = 0; i < fx.parts.length; i++) {
    const p = fx.parts[i];
    if (p.kind === 'rain') {
      const vx = wind * 95 * p.z;
      p.x += vx * dt; p.y += p.v * dt;
      const k = p.len / p.v;
      const gr = ctx.createLinearGradient(p.x - vx * k, p.y - p.len, p.x, p.y);
      gr.addColorStop(0, 'rgba(200,220,245,0)'); gr.addColorStop(1, `rgba(215,232,255,${p.a.toFixed(3)})`);
      ctx.strokeStyle = gr; ctx.lineWidth = 0.7 + p.z * 1.1;
      ctx.beginPath(); ctx.moveTo(p.x - vx * k, p.y - p.len); ctx.lineTo(p.x, p.y); ctx.stroke();
      if (p.y > p.ground) {
        if (p.z > 0.55 && fx.splashes.length < 40) fx.splashes.push({ x: p.x, y: p.y, t: 0, r: rnd(2, 4.5) * p.z, a: p.a });
        fx.parts[i] = newDrop(false);
      }
    } else {
      p.ph += p.f * dt * 6.28;
      p.x += (Math.sin(p.ph) * p.sway * p.f * 1.4 + wind * 22 * p.z) * dt;
      p.y += p.v * dt * (0.85 + 0.15 * Math.sin(p.ph * 0.5));
      const s = p.r * 4;
      ctx.globalAlpha = p.a; ctx.drawImage(fx.flake, p.x - s / 2, p.y - s / 2, s, s); ctx.globalAlpha = 1;
      if (p.y > h + 10 || p.x < -40 || p.x > w + 40) fx.parts[i] = newFlake(false);
    }
  }
  for (let i = fx.splashes.length - 1; i >= 0; i--) {
    const sp = fx.splashes[i]; sp.t += dt;
    const q = sp.t / 0.28;
    if (q >= 1) { fx.splashes.splice(i, 1); continue; }
    ctx.strokeStyle = `rgba(215,232,255,${(sp.a * (1 - q) * 0.9).toFixed(3)})`; ctx.lineWidth = 0.8;
    ctx.beginPath(); ctx.ellipse(sp.x, sp.y, sp.r * (0.4 + q), sp.r * 0.35 * (0.4 + q), 0, Math.PI, 2 * Math.PI); ctx.stroke();
  }
  fx.raf = requestAnimationFrame(fxStep);
}
function fxSize() {
  if (!fx.canvas) return;
  const r = fx.canvas.getBoundingClientRect();
  if (!r.width) return;
  fx.dpr = Math.min(2, window.devicePixelRatio || 1);
  if (Math.abs(r.width - fx.w) > 1 || Math.abs(r.height - fx.h) > 1 || fx.canvas.width !== Math.round(r.width * fx.dpr)) {
    const sx = fx.w ? r.width / fx.w : 1, sy = fx.h ? r.height / fx.h : 1;
    fx.w = r.width; fx.h = r.height;
    fx.canvas.width = Math.round(fx.w * fx.dpr); fx.canvas.height = Math.round(fx.h * fx.dpr);
    fx.ctx.setTransform(fx.dpr, 0, 0, fx.dpr, 0, 0);
    for (const p of fx.parts) { p.x *= sx; p.y *= sy; if (p.ground) p.ground *= sy; }
  }
}
// Called after every render: moves the one canvas into the new header, so the drops keep falling.
function attachFx() {
  const slot = document.querySelector('.wx-fx-slot');
  if (!slot) { if (fx.raf) cancelAnimationFrame(fx.raf); fx.raf = 0; fx.mode = ''; return; }
  if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) { slot.remove(); return; }
  const k = sky();
  const mode = k.sleet ? 'sleet' : k.snow ? 'snow' : 'rain';
  if (!fx.canvas) { fx.canvas = document.createElement('canvas'); fx.canvas.className = 'wx-fx'; fx.canvas.setAttribute('aria-hidden', 'true'); fx.ctx = fx.canvas.getContext('2d'); fx.flake = flakeSprite(); }
  if (mode !== fx.mode) { fx.parts = []; fx.splashes = []; fx.t = 0; }
  fx.mode = mode; fx.amount = k.amount; fx.storm = k.storm;
  slot.replaceWith(fx.canvas);
  fxSize();
  if (!fx.raf) { fx.last = 0; fx.raf = requestAnimationFrame(fxStep); }
}
window.addEventListener('resize', fxSize);
document.addEventListener('visibilitychange', () => { if (!document.hidden && fx.mode && !fx.raf) fx.raf = requestAnimationFrame(fxStep); });

function moonSvg() {
  let ph = (((Date.now() - 947182440000) / (29.530588853 * DAY)) % 1 + 1) % 1; // 0 new, .5 full
  const waning = ph > 0.5; if (waning) ph = 1 - ph;
  ph = Math.max(ph, 0.07); // near new moon still draw a thin crescent, so the moon can be seen
  const r = 11, rx = Math.abs(Math.cos(2 * Math.PI * ph)) * r;
  const lit = `M14 ${14 - r}A${r} ${r} 0 0 1 14 ${14 + r}A${rx.toFixed(2)} ${r} 0 0 ${ph < 0.25 ? 0 : 1} 14 ${14 - r}Z`;
  return `<svg width="36" height="36" viewBox="0 0 28 28"><circle cx="14" cy="14" r="${r}" fill="#4A5C88" opacity=".9"/><path d="${lit}" fill="#F4F1E4" ${waning ? 'transform="translate(28 0) scale(-1 1)"' : ''}/></svg>`;
}
const WXI = {
  sun: '<svg viewBox="0 0 24 24" fill="none" stroke="#FFD27A" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4" fill="#FFD27A"/><path d="M12 2.500v2.500M12 19v2.500M2.500 12H5M19 12h2.500M5.300 5.300l1.800 1.800M16.900 16.900l1.800 1.800M5.300 18.700l1.800-1.800M16.900 7.100l1.800-1.800"/></svg>',
  moon: '<svg viewBox="0 0 24 24" fill="#E9E6D6"><path d="M20 14.500A8.500 8.500 0 1 1 9.500 4a7 7 0 0 0 10.500 10.500z"/></svg>',
  cloud: '<svg viewBox="0 0 24 24" fill="#C9D6E8"><path d="M7 19a4.500 4.500 0 0 1-.600-8.960A6 6 0 0 1 18 10.500a4.250 4.250 0 0 1-.500 8.500z"/></svg>',
  fog: '<svg viewBox="0 0 24 24" fill="none" stroke="#C9D6E8" stroke-width="2" stroke-linecap="round"><path d="M4 9h16M6 13h14M4 17h12"/></svg>',
  rain: '<svg viewBox="0 0 24 24" fill="#C9D6E8"><path d="M7 15a4 4 0 0 1-.500-7.970A5.500 5.500 0 0 1 17 7.500 3.750 3.750 0 0 1 16.500 15z"/><path d="M8 18l-1 3M12 18l-1 3M16 18l-1 3" stroke="#7CC0FF" stroke-width="2" stroke-linecap="round"/></svg>',
};
WXI.snow = UI.snowflake;

// Header: four paintings of the chalet (night, dawn, day, dusk) cross-faded by the real time of day,
// with the sun and moon on their real paths and the current weather on top.
function heroArt() {
  const k = sky();
  const dim = k.snow || k.rain || k.fog ? 0.1 : 1 - k.cloud * 0.75;
  const sunOp = dim * (1 - k.dusk) * Math.min(1, k.p * 14);
  const moonOp = dim * (1 - Math.max(k.dawn, k.dusk));
  const light = Math.max(k.dayPic, k.dawn, k.dusk);
  const nClouds = k.cloud > 0.8 ? 4 : k.cloud > 0.5 ? 3 : k.cloud > 0.2 ? 2 : 0;
  const cloudCol = light < 0.5 ? 'rgba(70,86,120,.55)' : k.rain || k.snow || k.cloud > 0.85 ? 'rgba(170,178,192,.8)' : k.dusk > 0.5 ? 'rgba(255,190,150,.7)' : `rgba(255,255,255,${(0.6 + 0.3 * k.cloud).toFixed(2)})`;
  let clouds = '';
  for (let i = 0; i < nClouds; i++) clouds += `<i class="cloud" style="top:${[6, 22, 12, 30][i]}%;--s:${[1, 0.7, 1.25, 0.85][i]};animation-duration:${[70, 95, 120, 84][i]}s;animation-delay:-${[10, 52, 85, 30][i]}s"></i>`;
  const gray = (light > 0.5 ? 0.5 : 0.2) * Math.max(0, k.cloud - 0.3) / 0.7 + (k.fog ? 0.3 : 0) + (k.rain || k.snow ? 0.15 : 0);
  return `<div class="wx" style="--gray:${Math.min(0.75, gray).toFixed(3)};--cloud:${cloudCol}">
    <img class="hero-art" src="hero.jpg" alt="" aria-hidden="true">
    <img class="hero-art lay" src="hero-day.jpg" alt="" aria-hidden="true" style="opacity:${k.dayPic}">
    <img class="hero-art lay" src="hero-dawn.jpg" alt="" aria-hidden="true" style="opacity:${k.dawn.toFixed(3)}">
    <img class="hero-art lay" src="hero-dusk.jpg" alt="" aria-hidden="true" style="opacity:${k.dusk.toFixed(3)}">
    <div class="wx-sky"><i class="wx-gray"></i>
    ${k.day ? `<i class="sun" style="left:${k.x.toFixed(1)}%;top:${k.y.toFixed(1)}%;opacity:${sunOp.toFixed(2)}"></i>` : `<i class="moon" style="left:${(34 + k.p * 60).toFixed(1)}%;top:${(46 - Math.sin(Math.PI * k.p) * 36).toFixed(1)}%;opacity:${moonOp.toFixed(2)}">${moonSvg()}</i>`}
    ${clouds}</div>
    ${k.snow || k.rain ? '<i class="wx-fx-slot"></i>' : ''}
    <i class="wx-shade" style="opacity:${(0.25 + 0.75 * light).toFixed(2)}"></i>
  </div>`;
}
// Big outside temperature under the logo: icy with icicles when it freezes, orange aura when it is hot.
function outsideTemp() {
  const dbg = store.get('wxDebug', null);
  const t = dbg && typeof dbg.temp === 'number' ? dbg.temp : state.outside;
  if (t == null) return '';
  const r = Math.round(t);
  const cls = r <= 0 ? 'frost' : r < 10 ? 'cold' : r < 22 ? 'mild' : r < 28 ? 'warm' : 'hot';
  let ice = '';
  if (cls === 'frost') {
    const len = Math.min(1, 0.5 + Math.abs(r) / 14); // the colder, the longer the icicles
    // [x, half-width, length]: irregular, like real icicles
    const ic = [[5, 3.2, 12], [13, 2.2, 6], [21, 4.2, 30], [31, 2.6, 13], [40, 3.6, 22], [49, 2, 7], [57, 4.6, 36], [67, 2.8, 15], [76, 3.4, 25], [85, 2.2, 9], [94, 4, 28], [104, 2.6, 12], [113, 3, 18]];
    const rim = 'M0 3C8 6 14 2 22 5S38 7 46 4 62 7 72 4 88 7 98 4 112 6 120 3V0H0Z';
    ice = `<svg class="icicles" viewBox="0 0 120 44" preserveAspectRatio="none" aria-hidden="true">
      <defs>
        <linearGradient id="icg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"/><stop offset=".35" stop-color="#DDF1FF" stop-opacity=".95"/><stop offset="1" stop-color="#7FC0FF" stop-opacity=".15"/></linearGradient>
        <linearGradient id="ich" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".5" stop-color="#fff" stop-opacity=".85"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>
      </defs>
      ${ic.map(([x, w, h]) => { const L = (h * len + 2).toFixed(1); return `<path d="M${x - w} 3C${x - w * 0.6} ${(L * 0.35).toFixed(1)} ${x - 0.5} ${(L * 0.75).toFixed(1)} ${x} ${L}C${x + 0.5} ${(L * 0.75).toFixed(1)} ${x + w * 0.6} ${(L * 0.35).toFixed(1)} ${x + w} 3Z" fill="url(#icg)"/><path d="M${x - w * 0.35} 4L${x - 0.2} ${(L * 0.7).toFixed(1)}" stroke="url(#ich)" stroke-width=".7" fill="none"/>`; }).join('')}
      <path d="${rim}" fill="#F2FAFF"/>
    </svg><i class="drip d1"></i><i class="drip d2"></i>`;
  }
  return `<div class="otemp ${cls}" aria-label="Afară ${r} grade"><span class="ot-num">${r < 0 ? '−' : ''}${Math.abs(r)}<sup>°</sup>${ice}</span><span class="ot-lab">afară</span></div>`;
}

const clockText = () => new Date().toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' });
setInterval(() => { const el = document.getElementById('clock'); if (el) el.textContent = clockText(); }, 5000);

function logo() {
  return `<div class="logo">
    <svg class="logo-roof" width="104" height="30" viewBox="0 0 104 30" aria-hidden="true"><path d="M4 28 52 4l48 24" fill="none" stroke="#F59A45" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/><g fill="#F59A45"><rect x="47" y="15" width="4.5" height="4.5"/><rect x="52.5" y="15" width="4.5" height="4.5"/><rect x="47" y="20.5" width="4.5" height="4.5"/><rect x="52.5" y="20.5" width="4.5" height="4.5"/></g></svg>
    <span class="logo-word">GeoVila</span>
    <span class="logo-sub">Moieciu de Sus</span>
  </div>`;
}

function boilerArt(on) {
  return `<svg width="70" height="96" viewBox="0 0 70 96" aria-hidden="true">
    <defs>
      <linearGradient id="bBody" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#F3F5F8"/><stop offset=".55" stop-color="#C9CFD8"/><stop offset="1" stop-color="#9BA3AF"/></linearGradient>
      <linearGradient id="bShine" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#fff" stop-opacity=".7"/><stop offset=".35" stop-color="#fff" stop-opacity="0"/></linearGradient>
    </defs>
    <ellipse cx="35" cy="92" rx="28" ry="3.5" fill="#000" opacity=".45"/>
    <rect x="4" y="2" width="62" height="86" rx="9" fill="url(#bBody)"/>
    <rect x="4" y="2" width="62" height="86" rx="9" fill="url(#bShine)"/>
    <path d="M30 30l5-4.5 5 4.5v6h-10z" fill="none" stroke="#525B68" stroke-width="1.6" stroke-linejoin="round"/>
    <rect x="22" y="40" width="26" height="2.2" rx="1.1" fill="#7B8492"/>
    <path d="M4 70h62v9a9 9 0 0 1-9 9H13a9 9 0 0 1-9-9z" fill="#2A2F37"/>
    <rect x="28" y="77" width="14" height="3" rx="1.5" fill="${on ? '#F59A45' : '#5A6270'}" class="${on ? 'led' : ''}"/>
  </svg>`;
}

function zoneView(z) {
  const live = state.live[z.code] || {};
  const p = state.pending[z.code];
  const setpoint = p ? p.target : live.setpoint;
  return { ...z, ...live, setpoint, pending: !!p, confirmed: !p && Date.now() - (state.confirmed[z.code] || 0) < 4000, heatMin: live.running ? heatingMinutes(z.code) : null };
}

// ---------- data ----------
async function loadZones() {
  const list = await salus.listThermostats();
  const zones = list.map((t) => {
    const def = ZONES.find((d) => d.match.test(t.gatewayName) || d.match.test(t.name));
    return { key: def ? def.key : t.code, label: def ? def.label : t.gatewayName.replace(/_GT$/, ''), name: t.name, code: t.code, gatewayName: t.gatewayName };
  });
  zones.sort((a, b) => idx(a.key) - idx(b.key));
  state.zones = zones;
  store.set('zones', zones);
}
const idx = (k) => { const i = ZONES.findIndex((z) => z.key === k); return i < 0 ? 99 : i; };

async function refresh({ quiet = false } = {}) {
  if (state.loading) return;
  state.loading = true;
  if (!quiet) render();
  try {
    if (!state.zones.length) await loadZones();
    state.live = await salus.readStates(state.zones.map((z) => z.code));
    state.lastUpdate = new Date();
    record();
    syncWidget();
    // Clear pending commands the thermostat has confirmed (or that are too old).
    for (const [code, p] of Object.entries(state.pending)) {
      const live = state.live[code];
      if (p.local) continue;
      if (live && live.setpoint != null && Math.abs(live.setpoint - p.target) < 0.01) {
        delete state.pending[code];
        state.confirmed[code] = Date.now();
        vibrate(20);
        setTimeout(render, 4200);
      }
      else if (Date.now() - p.since > 120000) {
        delete state.pending[code];
        toast('Un termostat nu a confirmat comanda. Verifică dacă gateway-ul e online.');
      }
    }
    state.error = '';
  } catch (e) {
    handleError(e);
  } finally {
    state.loading = false;
    render();
    if (state.view === 'heat' && !state.serviceError) loadRemote();
  }
}

function handleError(e) {
  if (e instanceof salus.SalusError && e.message === 'NOT_LOGGED_IN') {
    state.view = 'login';
    state.error = 'Sesiunea a expirat. Intră din nou în cont.';
    return;
  }
  const msg = e && e.message ? e.message : String(e);
  state.error = /network|failed to fetch|timeout|unable to resolve/i.test(msg) ? 'Fără conexiune la internet sau la cloud-ul Salus.' : msg;
  toast(state.error);
}

async function loadWeather() {
  try {
    const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${MOIECIU.lat}&longitude=${MOIECIU.lon}&elevation=${MOIECIU.elev}&current=temperature_2m,weather_code,cloud_cover&hourly=temperature_2m&daily=sunrise,sunset&past_days=7&forecast_days=1&timeformat=unixtime`);
    const d = await r.json();
    if (typeof d?.current?.temperature_2m === 'number') state.outside = d.current.temperature_2m;
    const sr = d?.daily?.sunrise, ss = d?.daily?.sunset;
    if (sr?.length && ss?.length) {
      state.wx = { at: Date.now(), code: d.current.weather_code ?? 0, cloud: d.current.cloud_cover ?? 0, sunrise: sr[sr.length - 1] * 1000, sunset: ss[ss.length - 1] * 1000, prevSunset: (ss[ss.length - 2] || ss[ss.length - 1] - 86400) * 1000 };
      store.set('wx', state.wx);
    }
    const h = d?.hourly;
    if (h?.time) state.outsideHist = h.time.map((t, i) => [t * 1000, h.temperature_2m[i]]).filter((p) => p[0] <= Date.now() && p[1] != null);
    render();
  } catch { /* weather is optional */ }
}

async function connectService() {
  try {
    state.service = await salus.registerService();
    state.serviceError = '';
    vila.load(); energy.loadWeek(); solar.read();
  } catch (e) {
    state.serviceError = e && e.message === 'NOT_LOGGED_IN' ? '' : (e.message || String(e));
    vila.load();
  }
  render();
}

async function loadRemote(force) {
  const r = RANGES.find((x) => x.h === state.range) || RANGES[0];
  const have = state.remote[r.h];
  if (state.remoteLoading || (!force && have && Date.now() - have.at < 5 * MIN)) return;
  state.remoteLoading = true; render();
  try {
    const to = Date.now(), from = to - r.h * HOUR, tz = -new Date().getTimezoneOffset();
    const [series, heat, stats] = await Promise.all([salus.serviceSeries(from, to, r.line, tz), salus.serviceSeries(from, to, r.bar, tz), salus.serviceStats(from, to)]);
    state.remote[r.h] = { series: series.rows || [], heat: heat.rows || [], stats: stats.stats || [], from, to, at: Date.now() };
    store.set('remote', Object.fromEntries(Object.entries(state.remote).sort((a, b) => b[1].at - a[1].at).slice(0, 3)));   // shown at once next time, also when the server is silent
    state.serviceError = '';
  } catch (e) {
    if (e.message !== 'NOT_LOGGED_IN') state.serviceError = e.message || String(e);
  }
  state.remoteLoading = false; render(); $app.style.minHeight = '';
  if (state.range !== r.h) loadRemote();          // another period was chosen meanwhile
  if (r.h > 168 && !state.outsideLong.length) loadOutsideLong();
}

async function loadOutsideLong() {
  try {
    const d = (t) => new Date(t).toISOString().slice(0, 10);
    const r = await fetch(`https://archive-api.open-meteo.com/v1/archive?latitude=${MOIECIU.lat}&longitude=${MOIECIU.lon}&elevation=${MOIECIU.elev}&start_date=${d(Date.now() - 366 * DAY)}&end_date=${d(Date.now() - DAY)}&daily=temperature_2m_mean&timeformat=unixtime`);
    const j = await r.json();
    if (j?.daily?.time) { state.outsideLong = j.daily.time.map((t, i) => [t * 1000 + 12 * HOUR, j.daily.temperature_2m_mean[i]]).filter((p) => p[1] != null); render(); }
  } catch { /* optional */ }
}

// Hands the latest readings and the session to the widget, so it shows the same values and can refresh itself.
async function syncWidget() {
  if (!isNative() || !state.zones.length) return;
  try {
    const c = await salus.widgetCreds();
    const snapshot = { at: Date.now(), zones: state.zones.map((z) => {
      const l = state.live[z.code] || {}, o = { label: z.label, run: !!l.running, online: l.online !== false };
      if (l.temp != null) o.temp = l.temp;
      if (l.setpoint != null) o.setp = l.setpoint;
      return o;
    }) };
    if (state.outside != null) snapshot.outside = state.outside;
    await GeovilaWidget.save({ refreshToken: c.refreshToken, deviceKey: c.deviceKey, zones: state.zones.map((z) => ({ code: z.code, label: z.label })), snapshot });
  } catch { /* the widget keeps its last values */ }
}

let pollTimer;
function schedulePoll(ms) {
  clearTimeout(pollTimer);
  pollTimer = setTimeout(async () => {
    if (document.visibilityState === 'visible' && state.view !== 'login') { await refresh({ quiet: true }); vila.load(true); }
    schedulePoll(Object.keys(state.pending).length ? 5000 : 30000);
  }, ms);
}

async function setZone(z, target) {
  state.pending[z.code] = { target, since: Date.now() };
  render();
  try {
    const [r] = await salus.setTarget([z.code], target);
    if (r.status === 'rejected') throw r.reason;
    if (target > salus.LIMIT) toast(`${z.label}: ${fmt(target)}°, peste limita de ${fmt(salus.LIMIT)}°. Permis doar din aplicație.`);
    schedulePoll(5000);
  } catch (e) {
    delete state.pending[z.code];
    handleError(e);
    render();
  }
}

async function applyScene(s) {
  state.modal = null;
  const t = s.t;
  for (const z of state.zones) state.pending[z.code] = { target: t, since: Date.now() };
  render();
  let results;
  try { results = await salus.setTarget(state.zones.map((z) => z.code), t); }
  catch (e) { results = state.zones.map(() => ({ status: 'rejected', reason: e })); }
  results.forEach((r, i) => { if (r.status === 'rejected') delete state.pending[state.zones[i].code]; });
  const failed = results.filter((r) => r.status === 'rejected');
  if (failed.length) handleError(failed[0].reason);
  else toast(`${s.label}: toate zonele pe ${fmt(t)}°.`);
  render();
  schedulePoll(5000);
}

// ---------- views ----------
function viewLogin() {
  return `<section class="screen login-screen">
    <header class="hero">${heroArt()}<div class="hero-in">${logo()}</div></header>
    <div class="soft" style="padding:22px;display:flex;flex-direction:column;gap:14px;margin-top:-8px">
      <p class="muted">Intră cu același cont ca în aplicația Salus. Parola nu se salvează: telefonul păstrează doar sesiunea.</p>
      <form id="loginForm" style="display:flex;flex-direction:column;gap:14px">
        <label class="field"><span class="small muted">Email Salus</span><input id="email" type="email" autocomplete="username" required value="${esc(salus.currentEmail() || store.get('email', ''))}"></label>
        <label class="field"><span class="small muted">Parolă</span><input id="password" type="password" autocomplete="current-password" required></label>
        ${state.error ? `<p class="error">${esc(state.error)}</p>` : ''}
        <button class="primary" type="submit" ${state.loading ? 'disabled' : ''}>${state.loading ? 'Se conectează…' : 'Intră în cont'}</button>
      </form>
    </div>
  </section>`;
}

// The temperature digits of resting zones take the colour of the room temperature:
// blue when cold, light blue when cool, pale yellow in the comfort zone (19–22°), orange above it, then red.
const TINT = [
  [12, [64, 128, 255], 1], [16, [79, 195, 247], 1], [17.5, [79, 195, 247], 0],
  [17.5, [245, 200, 90], 0], [19, [245, 200, 90], 1], [22, [245, 200, 90], 1],
  [22.5, [255, 140, 60], 1], [24, [255, 110, 50], 1], [25.5, [235, 55, 50], 1], [27, [210, 25, 40], 1],
];
function tempTint(t) {
  if (typeof t !== 'number' || !isFinite(t)) return null;
  const n = TINT.length;
  if (t <= TINT[0][0]) return { rgb: TINT[0][1], a: TINT[0][2] };
  if (t >= TINT[n - 1][0]) return { rgb: TINT[n - 1][1], a: TINT[n - 1][2] };
  for (let i = 0; i < n - 1; i++) {
    const [t0, c0, a0] = TINT[i], [t1, c1, a1] = TINT[i + 1];
    if (t < t0 || t > t1 || t1 === t0) continue;
    const k = (t - t0) / (t1 - t0);
    return { rgb: c0.map((v, j) => Math.round(v + (c1[j] - v) * k)), a: a0 + (a1 - a0) * k };
  }
  return null;
}
function tintStyle(z) {
  if (z.running || z.online === false) return '';
  const c = tempTint(z.temp);
  if (!c || c.a <= 0.01) return '';
  const a = Math.min(1, c.a);
  const mix = (w) => c.rgb.map((v) => Math.round(v + (255 - v) * w)).join(',');
  return ` style="--zt:${c.rgb.join(',')};--z1:${mix(1 - 0.45 * a)};--z2:${mix(1 - 0.8 * a)};--za:${a.toFixed(2)}"`;
}

function viewHome() {
  const heating = state.zones.map(zoneView).filter((z) => z.running).length;
  return `<section class="screen home">
    <header class="hero ${heating ? 'warm' : ''}">${heroArt()}
      <div class="hero-in">
        ${logo()}
        ${outsideTemp()}
      </div>
    </header>
    <div class="now soft">
      <b id="clock" class="now-time">${clockText()}</b><i class="now-sep"></i>
      ${(() => { const k = sky(); const hm = (t) => new Date(t).toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' }); return `<span class="now-ic">${WXI[k.kind]}</span><span class="now-lab">${k.known ? (k.label || wxLabel(k.code)) : 'afară'}</span><span class="now-sun"><span>↑ ${hm(k.sr)}</span><span>↓ ${hm(k.ss)}</span></span>`; })()}
    </div>

    ${vila.today()}
  </section>`;
}

// One page: the boiler, the zones with − and + on them, the whole house at once, and under them the history.
function viewHeat() {
  const zs = state.zones.map(zoneView), hot = zs.filter((z) => z.running), lost = zs.filter((z) => z.online === false);
  const updated = state.lastUpdate ? state.lastUpdate.toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' }) : '–';
  const zoneCard = (z, i) => {
    const status = z.online === false ? '<span class="zstatus warn"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><path d="M12 9v4M12 17h.01M10.300 3.900 2.500 17.500A2 2 0 0 0 4.200 20.500h15.600a2 2 0 0 0 1.700-3L13.700 3.900a2 2 0 0 0-3.400 0z"/></svg>Fără semnal</span>'
      : z.pending ? '<span class="zstatus pending"><i class="dot"></i>Se trimite</span>'
      : z.confirmed ? `<span class="zstatus ok">${ICON.check}Confirmat</span>`
      : z.running ? `<span class="zstatus heat">${UI.waves}Încălzește${z.heatMin ? ' · ' + durText(z.heatMin) : ''}</span>`
      : '<span class="zstatus">În repaus</span>';
    const tint = tintStyle(z);
    return `<div class="zone soft ${z.running ? 'heating' : ''} ${z.online === false ? 'offline' : ''} ${tint ? 'tinted' : ''}"${tint} data-act="zone" data-i="${i}">
      <button class="zhead" data-act="zone" data-i="${i}" aria-label="${esc(z.label)}: deschide"><i class="zicon">${ZICON[z.key] || ZICON.parter}</i><b>${esc(z.label)}</b></button>
      <span class="ztemp">${fmt(z.temp)}°</span>
      ${status}
      <span class="zstep"><button data-act="step" data-i="${i}" data-d="-0.5" aria-label="${esc(z.label)}: mai rece">${ICON.minus}</button><span><em>setat</em><b>${fmt(z.setpoint)}°</b></span><button data-act="step" data-i="${i}" data-d="0.5" aria-label="${esc(z.label)}: mai cald">${ICON.plus}</button></span>
    </div>`;
  };
  return `<section class="screen">
    <div class="row between"><h1 class="title">Climate</h1><button class="chipbtn soft" data-act="refresh" aria-label="Actualizează. Ultima dată la ${updated}">${ICON.refresh(state.loading)}<span>${updated}</span></button></div>
    <div class="soft boiler ${hot.length ? 'on' : ''}">
      <div class="boiler-art">${boilerArt(hot.length > 0)}</div>
      <div class="boiler-txt">
        <b>Ariston 65 kW</b>
        <span class="bstate">${hot.length ? UI.okCircle : UI.idleCircle}${hot.length ? 'Pornită' : 'În repaus'}<i class="sep"></i><em>${hot.length === 1 ? `pentru ${esc(hot[0].label)}` : `${hot.length} din ${zs.length || 4} zone`}</em></span>
      </div>
      <div class="boiler-flame">${hot.length ? '<i class="aura"></i><i class="aura a2"></i>' + ICON.fire(34) : UI.flameOutline}</div>
    </div>
    ${lost.length ? `<p class="zlost">${esc(lost.map((z) => z.label).join(', '))}: fără semnal. Arăt ultima valoare știută. Verifică bateriile termostatului și gateway-ul.</p>` : ''}

    <div class="zones">${zs.length ? zs.map(zoneCard).join('') : `<p class="muted">${state.loading ? 'Se încarcă zonele…' : 'Nu am găsit termostate.'}</p>`}</div>

    <h2 class="h mon">Toată casa</h2>
    <div class="scenes">${scenes().map((s, i) => `<button class="scene soft" data-act="scene" data-i="${i}"><i>${ICON.scene[s.id]}</i><span class="slabel">${esc(s.label)}</span><b>${fmt(s.t)}°</b></button>`).join('')}</div>
    ${vila.autoCard()}

    ${zs.length ? energy.card() + historyPart() + netPart() : ''}
  </section>`;
}

// Reads what Salus knows about the gateways and the devices behind them, and lets the owner send it on.  Nothing is changed.
function netPart() {
  const n = state.net, ago = (s) => { const m = Math.max(0, Math.round((Date.now() / 1000 - s) / 60)); return m < 60 ? `acum ${m} min` : m < 2880 ? `acum ${Math.round(m / 60)} h` : `acum ${Math.round(m / 1440)} zile`; };
  const row = (x, sub) => `<div class="nrow${sub ? ' sub' : ''}"><b>${esc(x.name || 'fără nume')}</b><span>${[x.model && esc(x.model), !x.found ? 'fără date' : x.online === false || x.connected === false ? 'deconectat' : x.online || x.connected ? 'conectat' : '', x.rssi ? `semnal ${x.rssi[1]} dBm${x.rssi[2] && Date.now() / 1000 - x.rssi[2] > 86400 ? ` (măsurat pe ${new Date(x.rssi[2] * 1000).toLocaleDateString('ro-RO', { day: 'numeric', month: 'short', year: 'numeric' })})` : ''}` : '', x.lqi ? `calitate ${x.lqi[1]}` : '', x.heard ? ago(x.heard) : ''].filter(Boolean).join(' · ')}</span></div>`;
  return `<div class="card soft net"><h3 class="h">Raport rețea Salus</h3><p class="small muted">Citește ce știe Salus despre gateway-uri și aparatele lor. Nu schimbă nimic.</p>
    ${n && n.rows ? n.rows.map((g) => row(g) + g.items.map((i) => row(i, true)).join('')).join('') : ''}${n && n.error ? `<p class="zlost">${esc(n.error)}</p>` : ''}
    <div class="row" style="gap:10px"><button class="ghost wide" data-act="netRead" ${n && n.busy ? 'disabled' : ''}>${n && n.busy ? 'Citesc…' : n && n.rows ? 'Citește din nou' : 'Fă raportul'}</button>${n && n.text ? '<button class="ghost wide" data-act="netShare">Trimite raportul</button>' : ''}</div></div>`;
}
async function netRead() {
  state.net = { ...state.net, busy: true, error: '' }; render();
  try { state.net = await salus.networkReport(); } catch (e) { state.net = { error: e.message === 'NOT_LOGGED_IN' ? 'Conectează-te din nou la Salus.' : `Nu am putut citi: ${e.message || e}` }; }
  render();
}

function viewZone() {
  const z = zoneView(state.zones[state.selected]);
  const t = z.setpoint ?? 12;
  const g = dialGeom(t);
  const color = tempColor(t);
  const holdLabel = z.hold === 2 ? 'Manual' : z.hold === 0 ? 'Program' : '–';
  const status = z.pending ? 'Se trimite…' : z.confirmed ? 'Confirmat' : z.running ? (z.heatMin ? 'Încălzește de ' + durText(z.heatMin) : 'Încălzește') : 'În repaus';
  return `<section class="screen">
    <div class="row">
      <button class="iconbtn soft" data-act="back" aria-label="Înapoi">${ICON.back}</button>
      <div style="flex:1;min-width:0"><h1 class="title">${esc(z.label)}</h1><p class="small muted">${esc(z.name)}</p></div>
      <span class="pill ${z.running ? 'on' : ''}">${status}</span>
    </div>
    <div class="dial ${z.running ? 'heating' : ''}" id="dial" role="slider" aria-label="Temperatura setată" aria-valuemin="5" aria-valuemax="30" aria-valuenow="${t}">
      <svg width="250" height="250" viewBox="0 0 250 250" aria-hidden="true">
        <circle cx="125" cy="125" r="100" fill="none" stroke="#1F2D47" stroke-width="18" stroke-linecap="round" stroke-dasharray="${DIAL.arc} ${DIAL.full}" transform="rotate(135 125 125)"/>
        <defs><mask id="arcMask" maskUnits="userSpaceOnUse" x="0" y="0" width="250" height="250"><circle id="dialArc" cx="125" cy="125" r="100" fill="none" stroke="#fff" stroke-width="18" stroke-linecap="round" stroke-dasharray="${g.len.toFixed(2)} ${DIAL.full}" transform="rotate(135 125 125)"/></mask></defs>
        <g mask="url(#arcMask)">${dialGradient()}</g>
        <circle id="dialKnob" cx="${g.x.toFixed(1)}" cy="${g.y.toFixed(1)}" r="15" fill="#fff" stroke="${color}" stroke-width="4"/>
      </svg>
      <div class="center">${z.running ? '<span class="dflame"><i class="aura"></i>' + ICON.fire(26) + '</span>' : ''}<span class="small muted">acum</span><span class="big">${fmt(z.temp)}°</span></div>
    </div>
    <div class="stepper">
      <button data-act="step" data-d="-0.5" aria-label="Scade temperatura">${ICON.minus}</button>
      <div class="val"><span class="small muted">setat</span><b id="setVal" style="color:${color}">${fmt(t)}°</b>${z.pending ? '<span class="pending"><i class="dot"></i>aștept confirmarea</span>' : z.confirmed ? `<span class="ok">${ICON.check}confirmat</span>` : ''}</div>
      <button data-act="step" data-d="0.5" aria-label="Crește temperatura">${ICON.plus}</button>
    </div>
    <div class="presets">${PRESETS.map((p) => `<button data-act="preset" data-t="${p}" class="${t === p ? 'active' : ''}" style="--c:${tempColor(p)}">${p}°</button>`).join('')}</div>
    <div class="facts">
      <div class="card soft"><span class="small muted">Mod</span><b>${holdLabel}</b></div>
      <div class="card soft"><span class="small muted">Baterie</span><b>${z.battery == null ? '–' : z.battery >= 2 ? 'OK' : 'Slabă'}</b></div>
      <div class="card soft"><span class="small muted">Legătură</span><b>${z.online === false ? 'Offline' : 'Online'}</b></div>
    </div>
    <div class="card soft"><h2 class="label" style="margin-bottom:8px">Ultimele 24 de ore</h2>
      ${chart(zoneSeries(z), 24)}
      <button class="ghost wide" data-act="zoneHist" data-c="${esc(z.code)}">Tot istoricul zonei</button>
    </div>
    <p class="small muted" style="text-align:center">Trage de bulina albă sau apasă − și +. Comanda pleacă atunci când te oprești.</p>
  </section>`;
}

function zoneSeries(z) {
  const d = state.remote[24];
  if (d && d.series.some((x) => x.zone === z.code)) {
    const rows = d.series.filter((x) => x.zone === z.code);
    return [{ label: z.label, color: '#F59A45', gapMs: 13 * MIN, points: rows.filter((x) => x.temp != null).map((x) => [x.t, x.temp]) },
      { label: 'Setat', color: '#9AA8BF', dashed: true, step: true, gapMs: 13 * MIN, points: rows.filter((x) => x.setp != null).map((x) => [x.t, x.setp]) }];
  }
  return [{ label: z.label, color: '#F59A45', points: zonePoints(z.code, 1), gapMs: GAP }, { label: 'Setat', color: '#9AA8BF', dashed: true, step: true, points: zonePoints(z.code, 2), gapMs: GAP }];
}

// The history, under the zones: one period, and the whole house or a single zone.
function historyPart() {
  const r = RANGES.find((x) => x.h === state.range) || RANGES[0];
  const data = state.remote[r.h], zi = state.zones.findIndex((z) => z.code === state.histZone), one = zi >= 0;
  const shown = one ? [state.zones[zi]] : state.zones, col = (z) => ZONE_COLORS[state.zones.indexOf(z) % 4];
  const out = outsideSeries(r.h), from = Date.now() - r.h * HOUR, outMean = mean(out.points.filter((p) => p[0] >= from).map((p) => p[1]));
  const seg = `<div class="seg wide">${RANGES.map((x) => `<button data-act="range" data-h="${x.h}" class="${x.h === r.h ? 'active' : ''}">${x.label}</button>`).join('')}</div>`;
  const pick = `<div class="hz"><button data-act="histZone" data-c="" class="${one ? '' : 'active'}" aria-pressed="${!one}">Toate</button>${state.zones.map((z) => `<button data-act="histZone" data-c="${esc(z.code)}" class="${one && z.code === state.histZone ? 'active' : ''}" aria-pressed="${one && z.code === state.histZone}"><i class="swatch" style="background:${col(z)}"></i>${esc(z.label)}</button>`).join('')}</div>`;
  const k = (v, l) => `<div><b>${v}</b><span>${l}</span></div>`, line = (z) => ({ label: z.label, color: col(z) });
  let lines, top = '', rest;
  if (data) {
    const rows = (z, f) => data.series.filter((x) => x.zone === z.code && x[f] != null).map((x) => [Math.min(x.t + r.line / 2, Date.now()), x[f]]);
    lines = shown.map((z) => ({ ...line(z), gapMs: r.line * 2.5, points: rows(z, 'temp') }));
    if (one) lines.push({ label: 'Setat', color: '#9AA8BF', dashed: true, step: true, gapMs: r.line * 2.5, points: rows(shown[0], 'setp') });
    const st = (z) => data.stats.find((x) => x.zone === z.code) || {}, share = (x) => { const p = x.n ? (x.heatMin || 0) / (x.n * 5) * 100 : 0; return `${p < 10 ? fmt1(p) : Math.round(p)}%`; };
    const maxHeat = Math.max(1, ...state.zones.map((z) => st(z).heatMin || 0)), cover = Math.min(...shown.map((z) => st(z).coverage ?? 0)), first = Math.min(...data.stats.map((x) => x.first).filter(Boolean));
    if (one) { const x = st(shown[0]); top = `<div class="kpis">${k(heatText(x.heatMin || 0), 'a încălzit')}${k(share(x), 'din timp')}${k(x.starts ?? '–', 'porniri')}${k(`${fmt1(x.avgTemp)}°`, 'medie în cameră')}${k(`${fmt(x.minTemp)}–${fmt(x.maxTemp)}°`, 'minim și maxim')}${k(`${fmt1(x.avgSet)}°`, 'setat, în medie')}</div>`; }
    else top = `<div class="kpis">${k(heatText(state.zones.reduce((a, z) => a + (st(z).heatMin || 0), 0)), 'încălzire, toate zonele')}${k(`${fmt1(mean(state.zones.map((z) => st(z).avgTemp).filter((v) => v != null)))}°`, 'medie în casă')}${k(`${fmt1(outMean)}°`, 'medie afară')}</div>`;
    rest = `${one ? '' : `<div class="card soft hrows"><h3 class="h">Cât a încălzit fiecare zonă</h3>${state.zones.map((z) => { const x = st(z); return `
      <button class="hrow" data-act="histZone" data-c="${esc(z.code)}"><span class="row between"><span class="row" style="gap:8px"><i class="swatch" style="background:${col(z)}"></i><b>${esc(z.label)}</b></span><span class="zs-main"><b>${heatText(x.heatMin || 0)}</b> · ${share(x)} din timp</span></span>
        <span class="bar"><i style="width:${((x.heatMin || 0) / maxHeat * 100).toFixed(1)}%;background:${col(z)}"></i></span><em>medie ${fmt1(x.avgTemp)}°, setat ${fmt1(x.avgSet)}°</em></button>`; }).join('')}</div>`}
    <div class="card soft"><h3 class="h">Ore de încălzire ${r.barName}</h3>${barChart(one ? data.heat.filter((x) => x.zone === shown[0].code) : data.heat, state.zones, data.from, data.to, r.bar)}</div>
    <p class="small muted center">${cover < 0.9 && Number.isFinite(first) ? `Înregistrarea a început pe ${new Date(first).toLocaleDateString('ro-RO', { day: 'numeric', month: 'long', year: 'numeric' })} și acoperă ${Math.round(cover * 100)}% din perioadă.` : 'Orele sunt măsurate din 5 în 5 minute.'}</p>`;
  } else {
    lines = r.h <= 168 ? shown.map((z) => ({ ...line(z), points: zonePoints(z.code, 1), gapMs: GAP })) : [];
    const wait = state.remoteLoading || !state.serviceError;
    rest = `<div class="card soft"><p class="muted">${wait ? 'Se încarcă istoricul…' : esc(state.serviceError)}</p>${wait ? '' : '<button class="ghost wide" data-act="reloadStats">Încearcă din nou</button>'}</div>`;
  }
  const old = data && state.serviceError && !state.remoteLoading && Date.now() - data.at > 10 * MIN ? `<p class="zlost">${esc(state.serviceError)} Arăt ce știam ${new Date(data.at).toLocaleString('ro-RO', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}.</p>` : '';
  return `<div class="row between hist-h" id="istoric"><h2 class="title">Istoric</h2>${state.remoteLoading ? `<span class="small muted row" style="gap:6px">${ICON.refresh(true)}se încarcă</span>` : ''}</div>
    ${seg}${old}${pick}${top}
    <div class="card soft"><h3 class="h">${one ? `${esc(shown[0].label)}, ${r.name}` : `Temperatura, ${r.name}`}</h3>${chart([...lines, out], r.h)}</div>
    ${rest}`;
}
// Shows the part of the page with the history (from the page of a zone).
function goHistory(code) { state.histZone = code; goTab('heat'); requestAnimationFrame(() => { const el = document.getElementById('istoric'); if (el) el.scrollIntoView({ block: 'start' }); }); }

function limitCard() {
  const s = state.service, on = s && s.limit != null;
  const name = (code) => (state.zones.find((z) => z.code === code) || {}).label || 'Zonă';
  const when = (t) => new Date(t).toLocaleString('ro-RO', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' });
  return `<div class="card soft" style="display:flex;flex-direction:column;gap:6px">
    <h2 class="label">Limită la termostate</h2>
    <p><b>Maxim ${fmt(on ? s.limit : salus.LIMIT)}°</b>${on ? '' : ` · <span class="muted">${state.serviceError ? 'serviciul nu răspunde' : 'se verifică…'}</span>`}</p>
    <p class="small muted">Ce se pune mai sus de la termostat coboară singur în circa 5 minute. Din aplicație poți trece peste limită.</p>
    ${on && s.allowed.length ? `<p class="small">Permis de tine: ${s.allowed.map((a) => `${esc(name(a.zone))} ${fmt(a.target)}°`).join(', ')}</p>` : ''}
    ${on ? s.limitEvents.map((e) => `<p class="small muted">${when(e.ts)} · ${esc(name(e.zone))}: ${fmt(e.from_t)}° → ${fmt(e.to_t)}°${e.ok ? '' : ' (se așteaptă confirmarea)'}</p>`).join('') : ''}
    ${on && s.limitError ? `<p class="small error">${esc(s.limitError)}</p>` : ''}
  </div>`;
}

function viewSettings() {
  return `<section class="screen">
    ${vila.head('Setări și cont')}
    ${vila.alertsCard()}
    <div class="card soft">
      <h2 class="label" style="margin-bottom:6px">Scenarii rapide</h2>
      ${scenes().map((s, i) => `<div class="setrow"><span style="font-weight:600">${esc(s.label)}</span>
        <div class="mini"><button data-act="sc" data-i="${i}" data-d="-0.5" aria-label="Scade">−</button><b>${fmt(s.t)}°</b><button data-act="sc" data-i="${i}" data-d="0.5" aria-label="Crește">+</button></div></div>`).join('')}
      <button class="ghost" data-act="scReset" style="width:100%;margin-top:10px">Valorile inițiale</button>
    </div>
    <div class="card soft" style="display:flex;flex-direction:column;gap:6px">
      <h2 class="label">Înregistrare continuă</h2>
      ${state.service ? `<p><b style="color:${state.service.lastError ? 'var(--bad)' : 'var(--ok)'}">${state.service.lastError ? 'Cu probleme' : 'Activă'}</b> · ${state.service.samples || 0} citiri${state.service.first ? ' din ' + new Date(state.service.first).toLocaleDateString('ro-RO') : ''}</p>
      <p class="small muted">${state.service.last ? 'Ultima citire la ' + new Date(state.service.last).toLocaleString('ro-RO', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' }) + '. ' : ''}Termostatele sunt citite la 5 minute, și cu aplicația închisă.</p>
      ${state.service.lastError ? `<p class="small error">${esc(state.service.lastError)}</p>` : ''}` : `<p class="muted">${state.serviceError ? esc(state.serviceError) : 'Se conectează…'}</p>`}
    </div>
    ${limitCard()}
    <div class="card soft" style="display:flex;flex-direction:column;gap:10px">
      <h2 class="label">Cont Salus</h2>
      <p>${esc(salus.currentEmail() || '')}</p>
      <button class="ghost" data-act="logout">Ieși din cont</button>
    </div>
    <p class="small muted" style="text-align:center">GeoVila ${APP_VERSION} · conexiune neoficială la cloud-ul Salus</p>
  </section>`;
}

const TABS = ['home', 'bookings', 'heat', 'lights', 'villa'];
const PARENT = { zone: 'heat', energy: 'heat', solar: 'home', settings: 'villa', ...vila.PARENT };
const tabOf = (v) => PARENT[v] || v;
function viewNav() {
  if (!TABS.includes(tabOf(state.view))) return '';
  const on = tabOf(state.view), n = vila.badges();
  const b = (act, icon, label) => `<button class="${on === act ? 'active' : ''}" ${on === act ? 'aria-current="page"' : ''} data-act="${act}">${icon}${n[act] ? `<i class="badge">${n[act]}</i>` : ''}<span>${label}</span></button>`;
  return `<i class="navfade" aria-hidden="true"></i><nav><i class="navbg" aria-hidden="true"></i>${b('home', ICON.home, 'Azi')}${b('bookings', vila.ICO.calendar, 'Rezervări')}${b('heat', vila.ICO.flame, 'Climate')}${b('lights', vila.ICO.bulb, 'Light Studio')}${b('villa', vila.ICO.house, 'Vila')}</nav>`;
}

function viewModal() {
  if (!state.modal) return '';
  const s = scenes()[state.modal.i];
  return `<div class="modal" data-act="closeModal"><div class="card soft" data-stop>
    <h2 class="title" style="font-size:20px">${esc(s.label)}?</h2>
    <p class="muted">Toate cele ${state.zones.length} zone vor fi setate la <b style="color:${tempColor(s.t)}">${fmt(s.t)}°</b>.</p>
    <button class="primary" data-act="sceneGo" data-i="${state.modal.i}">Da, aplică</button>
    <button class="ghost" data-act="closeModal">Renunță</button>
  </div></div>`;
}

function render(force) {
  if (state.dragging) return;
  // Pages with text fields are not redrawn by the timer, so nothing typed is lost.
  if (!force && vila.FORMS.includes(state.view) && $app.dataset.view === state.view) return;
  const keep = vila.keepScroll();
  let html = '';
  if (state.view === 'loading') html = '<section class="screen login"><p class="muted">Se pornește…</p></section>';
  else if (state.view === 'login') html = viewLogin();
  else if (state.view === 'zone' && state.zones[state.selected]) html = viewZone();
  else if (state.view === 'settings') html = viewSettings();
  else if (state.view === 'energy') html = energy.view();
  else if (state.view === 'solar') html = solar.view();
  else if (state.view === 'heat' || state.view === 'zone') html = viewHeat();
  else html = vila.view(state.view) ?? viewHome();
  $app.innerHTML = html + viewNav() + viewModal();
  if (state.slide && $app.firstElementChild) $app.firstElementChild.classList.add(state.slide);
  state.slide = null;
  $app.dataset.view = state.view;
  keep();
  attachFx();
  vila.paint();
}

// ---------- events ----------
const stepTimers = {}; // one for each zone: changing another one does not stop the first
const stopStep = () => { const z = state.zones[state.selected]; if (z) clearTimeout(stepTimers[z.code]); };
$app.addEventListener('click', (ev) => {
  if (ev.target.closest('[data-stop]') && !ev.target.closest('[data-act]:not(.modal)')) return;
  const el = ev.target.closest('[data-act]');
  if (!el) return;
  const act = el.dataset.act;
  if (vila.click(act, el) || energy.click(act, el) || solar.click(act, el)) return;
  if (act === 'back') goBack();
  else if (act === 'refresh') refresh();
  else if (TABS.includes(act) || PARENT[act] && act !== 'zone') goTab(act);
  else if (act === 'range' || act === 'histZone') {          // the page keeps its height while the new numbers come, so it does not jump
    $app.style.minHeight = `${$app.offsetHeight}px`; vibrate(6);
    if (act === 'range') state.range = Number(el.dataset.h); else state.histZone = el.dataset.c;
    render(); loadRemote(); if (!state.remoteLoading) $app.style.minHeight = '';
  } else if (act === 'zoneHist') goHistory(el.dataset.c);
  else if (act === 'netRead') netRead();
  else if (act === 'netShare') GeovilaWidget.share({ name: 'GeoVila-raport-retea.json', text: state.net.text }).catch((e) => toast(`Nu am putut trimite: ${e.message || e}`));
  else if (act === 'reloadStats') { connectService().then(() => loadRemote(true)); }
  else if (act === 'preset') { stopStep(); vibrate(10); setZone(state.zones[state.selected], Number(el.dataset.t)); }
  else if (act === 'zone') { state.backTo = state.view; state.selected = Number(el.dataset.i); state.view = 'zone'; state.slide = 'from-right'; render(); window.scrollTo(0, 0); if (!state.remote[24]) { const keep = state.range; state.range = 24; loadRemote().then(() => { state.range = keep; render(); }); } }
  else if (act === 'scene') { state.modal = { i: Number(el.dataset.i) }; render(); }
  else if (act === 'sceneGo') applyScene(scenes()[Number(el.dataset.i)]);
  else if (act === 'closeModal') { state.modal = null; render(); }
  else if (act === 'step') {
    const z = state.zones[el.dataset.i == null ? state.selected : Number(el.dataset.i)];
    if (!z) return;
    const cur = zoneView(z).setpoint ?? 12;
    const next = Math.min(30, Math.max(5, cur + Number(el.dataset.d)));
    state.pending[z.code] = { target: next, since: Date.now(), local: true };
    vibrate(8);
    render();
    clearTimeout(stepTimers[z.code]);
    stepTimers[z.code] = setTimeout(() => setZone(z, next), 1200);
  } else if (act === 'sc') {
    const list = scenes().map((s) => ({ id: s.id, t: s.t }));
    const s = list[Number(el.dataset.i)];
    s.t = Math.min(30, Math.max(5, s.t + Number(el.dataset.d)));
    store.set('scenes', list); render();
  } else if (act === 'scReset') { store.set('scenes', DEFAULT_SCENES); render(); }
  else if (act === 'logout') {
    if (isNative()) GeovilaWidget.clear().catch(() => {});
    vila.reset(); energy.reset(); state.remote = {}; store.set('remote', {}); salus.logout(); state.zones = []; state.live = {}; state.view = 'login'; state.error = ''; render();
  }
});

// Tabs: tap or swipe left/right; pages inside a tab slide in from the right and back out to the left.
function goTab(tab) {
  if (PARENT[tab] && TABS.includes(state.view)) state.backTo = state.view;
  if (state.view === tab) { window.scrollTo({ top: 0, behavior: 'smooth' }); return; }
  const from = TABS.indexOf(tabOf(state.view)), to = TABS.indexOf(tabOf(tab));
  state.slide = to !== from ? (to > from ? 'from-right' : 'from-left') : PARENT[tab] ? 'from-right' : 'from-left';
  state.view = tab;
  render(true);
  window.scrollTo(0, 0);
  if (tab === 'heat') { loadRemote(); energy.loadWeek(); } else if (tab === 'energy') energy.opened(); else if (tab === 'solar') solar.opened(); else if (tab === 'home') { energy.loadWeek(); solar.read(); }
  vila.opened(tab);
}
function goBack() {
  if (vila.closeSheet()) return true;
  if (state.modal) { state.modal = null; render(); return true; }
  if (PARENT[state.view]) { goTab(state.backTo || PARENT[state.view]); return true; }
  if (TABS.includes(state.view) && state.view !== 'home') { goTab('home'); return true; }
  return false;
}
NativeApp.addListener('backButton', () => { if (!goBack()) NativeApp.minimizeApp(); });
let swipe = null;
addEventListener('scroll', () => document.body.classList.toggle('scrolled', scrollY > 6), { passive: true });
$app.addEventListener('touchstart', (ev) => {
  swipe = null;
  if (ev.touches.length !== 1 || state.modal || !TABS.includes(tabOf(state.view))) return;
  if (ev.target.closest('#dial, input, textarea, select, .seg, .tl, .hz, .zstep')) return;
  swipe = { x: ev.touches[0].clientX, y: ev.touches[0].clientY };
}, { passive: true });
$app.addEventListener('touchend', (ev) => {
  if (!swipe || state.dragging) return;
  const t = ev.changedTouches[0], dx = t.clientX - swipe.x, dy = t.clientY - swipe.y;
  swipe = null;
  if (Math.abs(dx) < 64 || Math.abs(dx) < 2 * Math.abs(dy)) return;
  if (PARENT[state.view]) { if (dx > 0) goBack(); return; }
  const i = TABS.indexOf(state.view) + (dx < 0 ? 1 : -1);
  if (i >= 0 && i < TABS.length) { vibrate(6); goTab(TABS[i]); }
}, { passive: true });

// Dragging the dial knob.
let dragTarget = null;
function dragMove(ev, dial) {
  const r = dial.getBoundingClientRect();
  const dx = ev.clientX - (r.left + r.width / 2), dy = ev.clientY - (r.top + r.height / 2);
  let rel = (Math.atan2(dy, dx) * 180 / Math.PI - 135 + 720) % 360;
  if (rel > 270) rel = rel > 315 ? 0 : 270;
  const t = Math.round((5 + rel / 270 * 25) * 2) / 2;
  if (t === dragTarget) return;
  dragTarget = t;
  vibrate(6);
  const g = dialGeom(t), c = tempColor(t);
  const arc = document.getElementById('dialArc'), knob = document.getElementById('dialKnob'), val = document.getElementById('setVal');
  arc.setAttribute('stroke-dasharray', `${g.len.toFixed(2)} ${DIAL.full}`);
  knob.setAttribute('cx', g.x.toFixed(1)); knob.setAttribute('cy', g.y.toFixed(1)); knob.setAttribute('stroke', c);
  val.textContent = fmt(t) + '°'; val.style.color = c;
}
$app.addEventListener('pointerdown', (ev) => {
  const dial = ev.target.closest('#dial');
  if (!dial || state.view !== 'zone') return;
  const r = dial.getBoundingClientRect();
  const d = Math.hypot(ev.clientX - (r.left + r.width / 2), ev.clientY - (r.top + r.height / 2)) * 250 / r.width;
  if (d < 62 || d > 140) return; // only the ring, not the centre
  stopStep();
  state.dragging = true; dragTarget = null;
  try { dial.setPointerCapture(ev.pointerId); } catch { /* ignore */ }
  dragMove(ev, dial);
});
$app.addEventListener('pointermove', (ev) => {
  if (!state.dragging) return;
  const dial = document.getElementById('dial');
  if (dial) dragMove(ev, dial);
});
const endDrag = () => {
  if (!state.dragging) return;
  state.dragging = false;
  const z = state.zones[state.selected];
  if (dragTarget != null && z) setZone(z, dragTarget); else render();
  dragTarget = null;
};
$app.addEventListener('pointerup', endDrag);
$app.addEventListener('pointercancel', endDrag);

$app.addEventListener('submit', async (ev) => {
  if (ev.target.id !== 'loginForm') return;
  ev.preventDefault();
  const email = document.getElementById('email').value.trim();
  const password = document.getElementById('password').value;
  state.loading = true; state.error = ''; render();
  try {
    await salus.login(email, password);
    store.set('email', email);
    state.loading = false;
    state.view = 'home';
    await refresh();
    schedulePoll(30000);
    connectService();
  } catch (e) {
    state.loading = false;
    state.error = e.message || 'Logarea a eșuat.';
    render();
  }
});

document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible' && state.view !== 'login' && state.view !== 'loading') { refresh({ quiet: true }); loadWeather(); vila.load(true); }
});

vila.init({ state, scenes, esc, fmt, fmt1, store, toast, vibrate, render, goTab, tempColor, zoneView, heatText, refresh, isNative, widget: GeovilaWidget, back: ICON.back, zoneLabel: (c) => (state.zones.find((z) => z.code === c) || {}).label || 'Zonă' });
energy.init({ state, esc, fmt, fmt1, store, toast, vibrate, render, heatText, head: vila.head, closeSheet: vila.closeSheet, stays: vila.stays, housed: vila.housed, colors: ZONE_COLORS, outsideLong: loadOutsideLong });
solar.init({ state, esc, fmt, fmt1, store, toast, vibrate, render, isNative, head: vila.head, closeSheet: vila.closeSheet, place: MOIECIU });

// ---------- start ----------
(async function start() {
  render();
  state.zones = store.get('zones', []);
  state.hist = store.get('hist', {});
  try {
    await salus.idToken();
    state.view = 'home';
    await refresh();
    schedulePoll(30000);
    connectService();
  } catch {
    state.view = 'login';
    render();
  }
  loadWeather();
})();
