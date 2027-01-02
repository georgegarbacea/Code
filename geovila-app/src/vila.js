// The guesthouse part of the app: today, bookings, rooms, calendars, guests' page, automatic heating, money, lights.
import { registerPlugin } from '@capacitor/core';
import { Share } from '@capacitor/share';
import { Clipboard } from '@capacitor/clipboard';
import qrcode from 'qrcode-generator';
import * as salus from './salus.js';
import * as Energy from './energy.js';
import * as Solar from './solar.js';
import { addDays, nights, localDate, arriveAt, leaveAt, overlaps, active, zonesOf } from '../../geovila-service/src/house.js';

const Lights = registerPlugin('GeovilaLights'); // Light Studio, inside the same app
let app; // helpers handed over by app.js
const H = { d: null, at: 0, error: '', loading: false, month: null, past: false, year: null, lights: null, sliding: 0, alertsOn: null };
import * as Wall from './wall.js';
const $sheet = document.getElementById('sheet');

export const PARENT = { rooms: 'villa', guests: 'villa', calendars: 'villa', auto: 'villa', tasks: 'villa', money: 'villa' };
export const FORMS = ['guests', 'calendars'];

const I = (d, w = 22) => `<svg width="${w}" height="${w}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${d}</svg>`;
export const ICO = {
  calendar: I('<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M3 10h18M8 2.500v4M16 2.500v4"/>'),
  flame: I('<path d="M12 22c4 0 7-2.700 7-6.800 0-3.600-2.400-6-4.200-8.200-.600 2-1.800 3.200-3.300 3.600C11.800 7 10.600 4.300 8.500 2 8.300 6 5 8.600 5 13.400 5 18.600 8.200 22 12 22Z"/>'),
  bulb: I('<path d="M9 18h6M10 21.500h4"/><path d="M12 2.500a6.500 6.500 0 0 0-4 11.600c.700.600 1 1.300 1 2V16h6v.100c0-.700.300-1.400 1-2a6.500 6.500 0 0 0-4-11.600z"/>'),
  house: I('<path d="M3 11 12 4l9 7"/><path d="M5.500 9.500V20h13V9.500M10 20v-5h4v5"/>'),
  plus: I('<path d="M12 5v14M5 12h14"/>'), left: I('<path d="M15 18l-6-6 6-6"/>'), right: I('<path d="M9 6l6 6-6 6"/>'), x: I('<path d="M6 6l12 12M18 6 6 18"/>'),
  bed: I('<path d="M3 19v-7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v7M3 16h18M6 10V7a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v3"/>'),
  link: I('<path d="M10 14a4.500 4.500 0 0 0 6.400 0l3-3A4.500 4.500 0 0 0 13 4.600l-1 1M14 10a4.500 4.500 0 0 0-6.400 0l-3 3A4.500 4.500 0 0 0 11 19.400l1-1"/>'),
  people: I('<circle cx="9" cy="8" r="3.500"/><path d="M2.500 20a6.500 6.500 0 0 1 13 0M16 4.800a3.500 3.500 0 0 1 0 6.400M18 14.500a6.500 6.500 0 0 1 3.500 5.500"/>'),
  broom: I('<path d="M19 4 12.500 10.500M9 9l6 6M9.500 8.500 4 14l1 6 6 0 4.500-5.500z"/>'),
  money: I('<path d="M4 20V10M10 20V4M16 20v-7M21 20H3"/>'), clock: I('<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.500 2"/>'),
  gear: I('<circle cx="12" cy="12" r="3"/><path d="M12 2.500v3M12 18.500v3M5.300 5.300l2.100 2.100M16.600 16.600l2.100 2.100M2.500 12h3M18.500 12h3M5.300 18.700l2.100-2.100M16.600 7.400l2.100-2.100"/>'),
  phone: I('<path d="M5 3.500h3.500l1.500 4.500-2 1.500a12 12 0 0 0 6.500 6.500l1.500-2 4.500 1.500V19a2 2 0 0 1-2 2A16 16 0 0 1 3 5.500a2 2 0 0 1 2-2z"/>'),
  warn: I('<path d="M12 9v4M12 17h.010M10.300 3.900 2.500 17.500A2 2 0 0 0 4.200 20.500h15.600a2 2 0 0 0 1.700-3L13.700 3.900a2 2 0 0 0-3.400 0z"/>'),
  info: I('<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.010"/>'), inn: I('<path d="M14 4h5a1.500 1.500 0 0 1 1.500 1.500v13A1.500 1.500 0 0 1 19 20h-5M3 12h11M10.500 8.500 14 12l-3.500 3.500"/>'), out: I('<path d="M10 4H5a1.500 1.500 0 0 0-1.500 1.500v13A1.500 1.500 0 0 0 5 20h5M10 12h11M17.500 8.500 21 12l-3.500 3.500"/>'),
  ok: I('<path d="M5 12.500l4.500 4.500L19 7"/>'),
  power: I('<path d="M12 3.500v8M7 6.500a8 8 0 1 0 10 0"/>'), sliders: I('<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/>'),
  sound: I('<path d="M4 9.500v5h3.500L12 18.500v-13L7.500 9.500z"/><path d="M15.500 9a4.200 4.200 0 0 1 0 6M18 6.500a8 8 0 0 1 0 11"/>'),
  beam: I('<path d="M9.500 8 6 2.500M14.500 8 18 2.500"/><circle cx="12" cy="12" r="3.800"/><path d="M6 10.500V18h12v-7.500M8.500 21.500h7M12 18v3.500"/>'),
  fire: I('<path d="M12 3c3 3.500 5.500 6 5.500 10a5.500 5.500 0 0 1-11 0c0-2 .8-3.500 2-4.800.3 1.300 1 2 1.900 2.300C10.200 8 10.700 5.300 12 3z"/><path d="M4 21h16"/>'), play: I('<path d="M5 6v12l7-6zM15.500 6v12M19.500 6v12"/>'),
  dice: I('<rect x="3.500" y="3.500" width="17" height="17" rx="4"/><path d="M8.500 8.500h.010M15.500 8.500h.010M12 12h.010M8.500 15.500h.010M15.500 15.500h.010" stroke-width="3"/>'),
};
const SRC = { direct: ['Direct', '#F59A45'], booking: ['Booking', '#5AA2FF'], airbnb: ['Airbnb', '#FF7A90'], site: ['Site', '#57C98A'], altul: ['Alt site', '#B9A2F5'] };
const color = (b) => (b.type === 'block' ? '#6B7890' : b.type === 'personal' ? '#B9A2F5' : (SRC[b.source] || SRC.altul)[1]);

// ---------- helpers ----------
const esc = (s) => app.esc(s);
const D = (s) => new Date(s + 'T12:00:00Z');
const dm = (s, o = { day: 'numeric', month: 'short' }) => D(s).toLocaleDateString('ro-RO', { timeZone: 'UTC', ...o }).replace(/\.$/, '');
const wd = (s) => dm(s, { weekday: 'short' });
const many = (n, one, more) => `${n} ${n === 1 ? one : n % 100 > 19 || n % 100 === 0 && n > 0 ? 'de ' + more : more}`;
const nn = (n) => many(n, 'noapte', 'nopți');
const lei = (n) => `${Math.round(n).toLocaleString('ro-RO')} lei`;
const set = () => H.d.settings;
const unit = (id) => H.d.units.find((u) => u.id === id);
const uname = (id) => (unit(id) || { name: 'Cameră ștearsă' }).name;
const live = () => H.d.bookings.filter((b) => active(b) && !b.hidden);
const who = (b) => b.name || (b.type === 'block' ? 'Blocat' : b.type === 'personal' ? 'Noi' : `Rezervare ${(SRC[b.source] || SRC.altul)[0]}`);
const today = () => localDate(Date.now());
export const head = (title, extra = '') => `<div class="row between"><div class="row"><button class="iconbtn soft" data-act="back" aria-label="Înapoi">${app.back}</button><h1 class="title">${title}</h1></div>${extra}</div>`;
const sw = (on, act, label) => `<button class="switch ${on ? 'on' : ''}" role="switch" aria-checked="${!!on}" aria-label="${label}" data-act="${act}"><i></i></button>`;

export function init(a) {
  app = a;
  H.d = app.store.get('house', null);
  lightState();
  Wall.init(() => Lights.frame(), () => { const L = H.lights, f = L && L.fire; return { live: !!(L && L.live), dark: !!(L && L.dark), mood: L && L.mood && L.mood !== 'other' ? L.mood : 'sync', fire: !f || f.on == null ? 1 : f.on ? .5 + .1 * (f.level || 4) : 0 }; });
  document.addEventListener('visibilitychange', () => { if (!document.hidden && ['home', 'lights'].includes(app.state.view)) lightState(); });
}
export const paint = () => Wall.paint();
export function reset() { H.d = null; app.store.set('house', null); }

export async function load(quiet) {
  if (H.loading || quiet && Date.now() - Math.max(H.at || 0, H.tried || 0) < 290000) return;   // the server reads the house every 5 minutes
  H.tried = Date.now();
  H.loading = true;
  try { take(await salus.house('')); H.error = ''; } catch (e) { if (e.message !== 'NOT_LOGGED_IN') H.error = /network|failed to fetch|timeout|unable to resolve/i.test(e.message || '') ? 'Fără internet. Arăt ce știam ultima dată.' : e.message || String(e); }
  H.loading = false;
  app.render();
}
function take(d) { H.d = d; H.at = Date.now(); app.store.set('house', d); }
// Saves something and shows the new state; returns false (and says why) when it did not work.
async function post(path, body, ok) {
  try { const r = await salus.house(path, body || {}); take(r.house); if (ok) app.toast(ok); app.render(true); return r; }
  catch (e) { if (e.status === 409 && e.data && e.data.conflicts) throw e; app.toast(e.message || 'Nu s-a salvat. Verifică internetul.'); return false; }
}
const wait = () => `<div class="card soft"><p class="muted">${H.error ? esc(H.error) : 'Se încarcă…'}</p>${H.error ? '<button class="ghost wide" data-act="v:reload">Încearcă din nou</button>' : ''}</div>`;

export function badges() {
  if (!H.d) return {};
  return { bookings: H.d.bookings.filter((b) => b.status === 'request').length, villa: toClean().length };
}
function toClean() {
  const now = Date.now(), from = addDays(today(), -14), out = new Map();
  for (const b of live()) if (b.type !== 'block' && !b.cleaned && b.end >= from && leaveAt(b, set()) <= now) out.set(b.unit, b);
  return [...out.values()];
}
// For the energy page: when each zone had guests (with the warming up before them), and since when there are bookings at all.
export function stays(from, to) {
  if (!H.d) return null;
  const s = set(), all = live().filter((b) => b.type !== 'block').map((b) => ({ from: arriveAt(b, s) - s.preheatH * 3600e3, to: leaveAt(b, s), zones: zonesOf(b, H.d.units, s) }));
  return all.length ? { list: all.filter((x) => x.to > from && x.from < to), since: Math.min(...all.map((x) => x.from)), eco: s.eco, auto: s.auto } : null;
}
export const housed = () => (H.d ? [H.at, H.d.bookings.length, H.d.settings.eco, H.d.settings.auto] : 0);
const inside = () => { const now = Date.now(); return live().filter((b) => b.type !== 'block' && arriveAt(b, set()) <= now && now < leaveAt(b, set())); };

// ---------- Azi: one widget for each category ----------
const WIDGETS = [['climate', 'Climate'], ['energy', 'Energie'], ['solar', 'Solar'], ['lights', 'Light Studio'], ['fire', 'Șemineu'], ['sound', 'Boxă'], ['bookings', 'Rezervări'], ['guest', 'Turiști'], ['todo', 'De făcut'], ['money', 'Bani']];
// The order and the hidden ones are kept on the phone: [['bookings', 1], ['money', 0], ...]
function layout() {
  const saved = (app.store.get('widgets', []) || []).filter((x) => WIDGETS.some((w) => w[0] === x[0]));
  // a new widget takes its place after the one it follows in the list above
  WIDGETS.forEach((w, i) => { if (!saved.some((x) => x[0] === w[0])) saved.splice(i ? saved.findIndex((x) => x[0] === WIDGETS[i - 1][0]) + 1 : 0, 0, [w[0], 1]); });
  return saved;
}
const W = {
  bookings: ['w-book wide2', 'bookings', () => ICO.calendar], climate: ['w-clim wide2', 'heat', () => ICO.flame], energy: ['w-energy', 'energy', Energy.icon], solar: ['w-solar', 'solar', Solar.icon], lights: ['w-light wide2', 'lights', () => ICO.bulb],
  fire: ['w-fire', 'v:fire', () => ICO.fire], sound: ['w-sound', 'v:sound', () => ICO.sound],
  guest: ['w-guest', 'v:guestw', () => ICO.people], todo: ['w-todo', 'tasks', () => ICO.broom], money: ['w-money', 'money', () => ICO.money],
};
// Is the thing of this widget running now? Then the widget is drawn brighter.
const RUNS = { solar: Solar.makes, climate: () => app.state.zones.some((z) => app.zoneView(z).running), lights: () => !!(H.lights && H.lights.live && !H.lights.dark), fire: () => !!(H.lights && H.lights.fire && H.lights.fire.on) };
const dayName = (d) => (d === today() ? 'azi' : d === addDays(today(), 1) ? 'mâine' : `${wd(d)}, ${dm(d)}`);
function widget(k, solo) {
  const [cls, act, ico] = W[k], name = WIDGETS.find((w) => w[0] === k)[1], [body, side = ''] = WB[k](), on = RUNS[k] && RUNS[k]();
  return `<section class="w ${cls}${solo ? ' wide2' : ''}${on ? ` live ${typeof on === 'string' ? on : ''}` : ''}" data-act="${act}"><header><button class="w-t" data-act="${act}"><i>${ico()}</i><b>${name}</b></button>${side}</header>${body}</section>`;
}
// A small widget left without a pair takes the whole row.
function widgets() {
  const L = H.lights, here = (k) => (k === 'fire' ? app.isNative() && (!L || L.fire) : k === 'sound' ? app.isNative() : true); // these two need the phone
  const ks = layout().filter((x) => x[1] && here(x[0])).map((x) => x[0]), wide = (k) => !k || / wide2/.test(W[k][0]);
  let col = 0;
  return ks.map((k, i) => { if (wide(k)) { col = 0; return widget(k); } const solo = col === 0 && wide(ks[i + 1]); col = solo ? 0 : 1 - col; return widget(k, solo); }).join('');
}
const nextStay = () => { const now = Date.now(); return live().filter((b) => b.type !== 'block' && arriveAt(b, set()) > now).sort((a, b) => arriveAt(a, set()) - arriveAt(b, set()))[0]; };

const WB = {
  bookings() {
    const t = today(), here = inside(), next = nextStay(), all = live(), rooms = H.d.units.filter((u) => u.id !== 'villa'), list = rooms.length ? rooms : H.d.units;
    const days = Array.from({ length: 7 }, (_, i) => addDays(t, i)).map((d) => {
      const n = list.filter((u) => all.some((b) => b.start <= d && d < b.end && overlaps({ unit: u.id, start: d, end: addDays(d, 1) }, b, H.d.units))).length;
      return `<span class="${d === t ? 'tnow' : ''}"><u><i style="height:${Math.round(n / list.length * 100)}%"></i></u><em>${D(d).toLocaleDateString('ro-RO', { weekday: 'narrow', timeZone: 'UTC' })}</em><b>${Number(d.slice(8))}</b></span>`;
    }).join('');
    const line = (b, lab, txt) => `<button class="w-line" data-act="v:book" data-id="${b.id}"><i class="stripe" style="background:${color(b)}"></i><span><em>${lab}</em><b>${esc(who(b))}</b><small>${esc(uname(b.unit))}${txt}</small></span></button>`;
    const out = (b) => `Pleacă ${b.end === t ? 'azi' : b.end === addDays(t, 1) ? 'mâine' : dm(b.end)}, ${b.checkout || set().checkout}`;
    return [`<div class="w-two"><div class="w-lines">${here.length ? line(here[0], out(here[0]), here.length > 1 ? ` și încă ${here.length - 1}` : '') : '<p class="w-none"><em>Acum</em>Nu e nimeni cazat</p>'}${next ? line(next, `Sosește ${dayName(next.start)}, ${next.checkin || set().checkin}`, '') : '<p class="w-none"><em>Urmează</em>Nicio rezervare</p>'}</div>
      <div class="w-week" role="img" aria-label="Cât e ocupat în următoarele 7 zile">${days}</div></div>`,
      `<button class="w-add" data-act="v:new" aria-label="Rezervare nouă">${ICO.plus}</button>`];
  },
  climate() {
    const zs = app.state.zones.map(app.zoneView), on = zs.filter((z) => z.running).length, sc = app.scenes();
    if (!zs.length) return ['<p class="w-none">Se încarcă termostatele…</p>'];
    return [`<div class="w-zones">${zs.map((z, i) => `<button class="${z.running ? 'on' : ''}" data-act="zone" data-i="${i}"><em>${esc(z.label)}</em><b>${z.online === false ? '–' : app.fmt(z.temp) + '°'}</b><small>${z.online === false ? 'fără semnal' : `setat ${app.fmt(z.setpoint)}°`}</small></button>`).join('')}</div>
      <div class="w-acts">${sc.slice(0, 2).map((s, i) => `<button data-act="scene" data-i="${i}">${esc(s.label)} <b>${app.fmt(s.t)}°</b></button>`).join('')}<button data-act="auto">Automat <b>${set().auto ? 'pornit' : 'oprit'}</b></button></div>`,
      `<span class="w-state ${on ? 'on' : ''}">${on ? `încălzește ${on} din ${zs.length}` : 'centrala în repaus'}</span>`];
  },
  energy: Energy.widget,
  solar: Solar.widget,
  lights() {
    const L = H.lights, on = !!(L && L.live && !L.dark), q = (id, name) => `<button class="${on && L.mood === id ? 'on' : ''}" data-act="v:mood" data-id="${id}">${name}</button>`;
    return [`<canvas class="w-live" data-wall="home" role="img" aria-label="Peretele din living, ${on ? 'cum luminează acum' : 'stins'}"></canvas>
      <div class="w-acts"><button class="go" data-act="${on ? 'v:lightsoff' : 'v:lightson'}">${on ? 'Stinge' : 'Pornește'}</button>${q('sync', 'Super Sync')}${q('warm', 'Lumină caldă')}</div>`,
      `<span class="w-state ${on ? 'on' : ''}">${on ? esc(L.title) : L && L.other ? 'pe alt telefon' : 'oprite'}</span>`];
  },
  fire() {
    const f = (H.lights || {}).fire, on = f && f.on;
    return [`<span class="w-fl ${on ? 'on' : ''}" aria-hidden="true">${ICO.fire}</span><p class="w-sub">${!f || f.on == null ? 'încă neconectat' : on ? `aprins${f.level ? `, flacără ${f.level}` : ''}` : 'stins'}</p>
      <div class="w-foot">${!f || f.on == null ? '<button class="w-btn" data-act="v:fire">Deschide</button>' : `<button class="w-btn" data-act="v:fireon" data-v="${on ? 0 : 1}">${on ? 'Stinge' : 'Aprinde'}</button>`}</div>`];
  },
  sound() {
    const b = (H.lights || {}).sound;
    return [`<p class="w-sub">${b ? esc(b.bluetooth ? b.name : 'Difuzorul telefonului') : '…'}</p><span class="w-vol" role="img" aria-label="Volum ${b ? b.volume : 0}%"><i style="width:${b ? b.volume : 0}%"></i></span>
      <div class="w-foot w-keys"><button class="w-btn" data-act="v:vol" data-v="-1" aria-label="Mai încet">−</button><button class="w-btn" data-act="v:key" data-v="play" aria-label="Pornește sau oprește muzica">${ICO.play}</button><button class="w-btn" data-act="v:vol" data-v="1" aria-label="Mai tare">+</button></div>`,
      `<span class="w-state">${b ? `${b.volume}%` : ''}</span>`];
  },
  guest() {
    const b = inside()[0] || nextStay();
    if (!b) return ['<p class="w-none">Fiecare rezervare primește o pagină cu Wi-Fi, reguli și căldură.</p><div class="w-foot"><button class="w-btn" data-act="guests">Completează</button></div>'];
    return [`<p class="w-big">${esc(who(b))}</p><p class="w-sub">${esc(uname(b.unit))}${inside().includes(b) ? '' : `, ${dayName(b.start)}`}</p><div class="w-foot"><button class="w-btn" data-act="v:guestqr" data-id="${b.id}">Cod QR</button></div>`];
  },
  todo() {
    const c = toClean(), x = H.d.tasks.filter((y) => !y.done), n = c.length + x.length;
    if (!n) return [`<p class="w-num ok">${ICO.ok}</p><p class="w-sub">Totul e gata</p>`];
    const items = [...c.map((b) => `Curățenie ${uname(b.unit)}`), ...x.map((y) => y.text)];
    return [`<p class="w-num">${n}</p><ul class="w-list">${items.slice(0, 2).map((i) => `<li>${esc(i)}</li>`).join('')}</ul>${n > 2 ? `<p class="w-sub">încă ${n - 2}</p>` : ''}`];
  },
  money() {
    const t = today(), st = live().filter((b) => b.type === 'stay'), sum = (m) => st.filter((b) => b.start.startsWith(m)).reduce((a, b) => a + (b.price || 0), 0);
    const ms = Array.from({ length: 6 }, (_, i) => { const d = new Date(Date.UTC(Number(t.slice(0, 4)), Number(t.slice(5, 7)) - 1 - 5 + i, 1)); return d.toISOString().slice(0, 7); }), v = ms.map(sum), max = Math.max(...v, 1);
    const due = st.filter((b) => b.start >= addDays(t, -60) && (b.price || 0) > (b.paid || 0)).reduce((a, b) => a + b.price - (b.paid || 0), 0);
    return [`<p class="w-big">${lei(v[5])}</p><p class="w-sub">sosiri în ${dm(t, { month: 'long' })}</p><span class="w-bars" aria-hidden="true">${v.map((x, i) => `<i class="${i === 5 ? 'tnow' : ''}" style="height:${Math.max(6, x / max * 100).toFixed(0)}%"></i>`).join('')}</span><p class="w-sub">${due ? `de încasat ${lei(due)}` : 'nimic de încasat'}</p>`];
  },
};

export function today_() {
  if (!H.d) return wait();
  const al = H.d.alerts.filter((a) => !/^arrive:/.test(a.id)), fresh = H.d.units.length === 1 && !H.d.bookings.length;
  return `
    ${H.error ? `<p class="small muted center">${esc(H.error)}</p>` : ''}
    ${al.length ? `<div class="alerts">${al.slice(0, 3).map((a) => `<button class="alert ${a.level}" data-act="${a.booking ? 'v:book' : /^feed/.test(a.id) ? 'calendars' : 'heat'}" data-id="${a.booking || ''}">${a.level === 'info' ? ICO.info : ICO.warn}<span><b>${esc(a.title)}</b>${esc(datesIn(a.text))}</span></button>`).join('')}${al.length > 3 ? `<p class="small muted center">încă ${al.length - 3}</p>` : ''}</div>` : ''}
    ${fresh ? start() : ''}
    <div class="widgets">${widgets()}</div>
    <button class="arrange" data-act="v:arrange">Aranjează widgeturile</button>`;
}
export { today_ as today };
function drawArrange() {
  const l = layout();
  $sheet.innerHTML = `<div class="shade" data-act="v:close"></div><div class="sheet"><div class="row between sh-head"><h2 class="title">Widgeturile tale</h2><button type="button" class="iconbtn soft" data-act="v:close" aria-label="Închide">${ICO.x}</button></div>
    <div>${l.map(([k, on], i) => { const n = WIDGETS.find((w) => w[0] === k)[1]; return `<div class="setrow arr"><i class="arr-i ${W[k][0].split(' ')[0]}">${W[k][2]()}</i><span><b>${n}</b></span><button class="mini-i" data-act="v:move" data-k="${k}" data-d="-1" ${i ? '' : 'disabled'} aria-label="${n}: mai sus">${ICO.left}</button><button class="mini-i" data-act="v:move" data-k="${k}" data-d="1" ${i < l.length - 1 ? '' : 'disabled'} aria-label="${n}: mai jos">${ICO.left}</button>${sw(on, 'v:showw', `Arată ${n}`).replace('<button ', `<button data-k="${k}" `)}</div>`; }).join('')}</div></div>`;
  $sheet.hidden = false; document.body.classList.add('locked');
}
const datesIn = (s) => String(s || '').replace(/\d{4}-\d{2}-\d{2}/g, (x) => dm(x));
const todo = (x) => `<div class="todo ${x.done ? 'done' : ''}"><button class="tick" data-act="v:taskdone" data-id="${x.id}" data-on="${x.done ? '' : 1}" aria-label="${x.done ? 'Nefăcut' : 'Gata'}: ${esc(x.text)}">${x.done ? ICO.ok : ''}</button><span><b>${esc(x.text)}</b>${x.due || x.unit ? `<em>${[x.unit && uname(x.unit), x.due && `până ${dm(x.due)}`].filter(Boolean).map(esc).join(' · ')}</em>` : ''}</span></div>`;
const start = () => `<div class="card soft"><h2 class="h">Primii pași</h2>
  <button class="nav1" data-act="rooms"><i>1</i><span><b>Adaugă camerele</b><em>și leagă fiecare cameră de termostatul ei</em></span>${ICO.right}</button>
  <button class="nav1" data-act="calendars"><i>2</i><span><b>Leagă Booking și Airbnb</b><em>rezervările vin singure aici</em></span>${ICO.right}</button>
  <button class="nav1" data-act="guests"><i>3</i><span><b>Completează pagina turiștilor</b><em>Wi-Fi, reguli, cum se ajunge</em></span>${ICO.right}</button></div>`;

// ---------- Rezervări ----------
function agendaCard() {
  const t = today();
  let agenda = '';
  for (let i = 0; i < 8; i++) {
    const d = addDays(t, i);
    const ins = live().filter((b) => b.start === d && b.type !== 'block'), outs = live().filter((b) => b.end === d && b.type !== 'block');
    if (!ins.length && !outs.length) continue;
    const line = (b, kind) => `<button class="ag ${kind}" data-act="v:book" data-id="${b.id}">${kind === 'in' ? ICO.inn : ICO.out}<span><b>${esc(who(b))}</b> ${kind === 'in' ? 'sosește' : 'pleacă'}<em>${esc(uname(b.unit))} · ${kind === 'in' ? (b.checkin || set().checkin) : (b.checkout || set().checkout)}${kind === 'in' ? ` · ${nn(nights(b.start, b.end))}` : ''}</em></span></button>`;
    agenda += `<div class="agday"><span class="agd"><b>${i === 0 ? 'Azi' : i === 1 ? 'Mâine' : wd(d)}</b>${dm(d)}</span><div>${outs.map((b) => line(b, 'out')).join('')}${ins.map((b) => line(b, 'in')).join('')}</div></div>`;
  }
  return agenda ? `<div class="card soft"><h2 class="h">Următoarele 7 zile</h2>${agenda}</div>` : '';
}

const CW = 38, DAYS = 42;
function bookings() {
  if (!H.d) return `<section class="screen"><h1 class="title">Rezervări</h1>${wait()}</section>`;
  const t = today(), first = H.month || addDays(t, -3), days = Array.from({ length: DAYS }, (_, i) => addDays(first, i)), end = addDays(first, DAYS);
  const us = H.d.units, all = live();
  const bar = (b, ghost) => {
    const s = b.start < first ? -0.5 : nights(first, b.start), e = b.end > end ? DAYS : nights(first, b.end);
    const x = (s + 0.5) * CW + 1, w = (e - s) * CW - 3;
    return ghost ? `<i class="tl-ghost" style="left:${x}px;width:${w}px"></i>` : `<button class="tl-bar ${b.type}" style="left:${x}px;width:${w}px;--c:${color(b)}" data-act="v:book" data-id="${b.id}">${esc(who(b))}</button>`;
  };
  const rows = us.map((u) => {
    const mine = all.filter((b) => b.unit === u.id && b.end > first && b.start < end);
    const other = [];
    for (const b of all.filter((b) => b.unit !== u.id && b.end > first && b.start < end && overlaps({ unit: u.id, start: b.start, end: b.end }, b, us)).sort((x, y) => (x.start < y.start ? -1 : 1))) {
      const o = other[other.length - 1];
      if (o && b.start < o.end) { if (b.end > o.end) o.end = b.end; } else other.push({ start: b.start, end: b.end });
    }
    return `<div class="tl-row"><button class="tl-name" data-act="v:unit" data-id="${u.id}">${esc(u.name)}</button><div class="tl-days" style="width:${DAYS * CW}px">${days.map((d) => `<button class="tl-cell ${d === t ? 'tnow' : ''} ${[0, 6].includes(D(d).getUTCDay()) ? 'we' : ''}" data-act="v:new" data-unit="${u.id}" data-start="${d}" aria-label="Rezervare nouă: ${esc(u.name)}, ${dm(d)}"></button>`).join('')}${other.map((b) => bar(b, true)).join('')}${mine.map((b) => bar(b)).join('')}</div></div>`;
  }).join('');
  const req = H.d.bookings.filter((b) => b.status === 'request');
  const list = H.past ? all.filter((b) => b.end <= t).sort((a, b) => (a.start < b.start ? 1 : -1)).slice(0, 60) : all.filter((b) => b.end > t && b.type !== 'block' || b.type === 'block' && b.end > t && !b.uid);
  let mon = '';
  const cards = list.map((b) => {
    const m = dm(b.start, { month: 'long', year: 'numeric' }), h = m !== mon ? `<h2 class="h mon">${m}</h2>` : ''; mon = m;
    const left = (b.price || 0) - (b.paid || 0);
    return `${h}<button class="bk soft" data-act="v:book" data-id="${b.id}"><i class="stripe" style="background:${color(b)}"></i><span class="g-main"><b>${esc(who(b))}</b><span>${esc(uname(b.unit))} · ${b.type === 'stay' ? (SRC[b.source] || SRC.altul)[0] : b.type === 'personal' ? 'noi' : 'blocat'}</span></span><span class="g-when"><b>${dm(b.start)} – ${dm(b.end)}</b>${nn(nights(b.start, b.end))}${b.type === 'stay' && b.price ? ` · ${left > 0 ? `<u>rest ${lei(left)}</u>` : 'achitat'}` : ''}</span></button>`;
  }).join('');
  return `<section class="screen">
    <div class="row between"><h1 class="title">Rezervări</h1><button class="addbtn" data-act="v:new">${ICO.plus}<span>Adaugă</span></button></div>
    ${req.length ? `<div class="card soft req"><h2 class="h">Cereri de pe site</h2>${req.map((b) => `<div class="rq"><button class="rq-t" data-act="v:book" data-id="${b.id}"><b>${esc(b.name)}</b><em>${esc(uname(b.unit))} · ${dm(b.start)} – ${dm(b.end)} · ${nn(nights(b.start, b.end))}${b.guests ? ` · ${b.guests} pers.` : ''}</em></button><div class="row"><button class="ghost" data-act="v:refuse" data-id="${b.id}">Refuză</button><button class="primary" data-act="v:accept" data-id="${b.id}">Acceptă</button></div></div>`).join('')}</div>` : ''}
    <div class="card soft tlcard">
      <div class="row between tl-head"><button class="mini-i" data-act="v:month" data-n="-28" aria-label="Înapoi 4 săptămâni">${ICO.left}</button><b>${dm(first, { month: 'long' })}${dm(first, { month: 'long' }) !== dm(addDays(end, -1), { month: 'long' }) ? ` – ${dm(addDays(end, -1), { month: 'long' })}` : ''} ${dm(addDays(end, -1), { year: 'numeric' })}</b><div class="row" style="gap:6px">${H.month ? '<button class="mini-t" data-act="v:month" data-n="0">Azi</button>' : ''}<button class="mini-i" data-act="v:month" data-n="28" aria-label="Înainte 4 săptămâni">${ICO.right}</button></div></div>
      <div class="tl" data-keep="tl"><div class="tl-row tl-top"><span class="tl-name"></span><div class="tl-days" style="width:${DAYS * CW}px">${days.map((d) => `<span class="tl-d ${d === t ? 'tnow' : ''}"><em>${D(d).toLocaleDateString('ro-RO', { weekday: 'narrow', timeZone: 'UTC' })}</em>${Number(d.slice(8))}</span>`).join('')}</div></div>${rows}</div>
      <div class="legend small muted">${Object.entries(SRC).filter(([k]) => k !== 'altul' || all.some((b) => b.source === k)).map(([, [n, c]]) => `<span class="row" style="gap:5px"><i class="swatch" style="background:${c}"></i>${n}</span>`).join('')}<span class="row" style="gap:5px"><i class="swatch" style="background:#B9A2F5"></i>Noi</span></div>
      ${us.length === 1 ? '<button class="ghost wide" data-act="rooms">Adaugă camerele</button>' : ''}
    </div>
    ${agendaCard()}
    <div class="seg two"><button data-act="v:past" data-v="" class="${H.past ? '' : 'active'}">Urmează</button><button data-act="v:past" data-v="1" class="${H.past ? 'active' : ''}">Trecute</button></div>
    ${cards || `<p class="muted center">${H.past ? 'Nicio rezervare trecută.' : 'Nicio rezervare. Apasă „Adaugă” sau o zi din calendar.'}</p>`}
  </section>`;
}

// ---------- the booking sheet ----------
const F = { b: null, qr: false, force: false, busy: false, heat: null };
function openBooking(id, pre = {}) {
  const t = today();
  F.b = id ? { ...H.d.bookings.find((b) => b.id === id) } : { type: 'stay', source: 'direct', status: 'confirmed', unit: H.d.units[0].id, start: t, end: addDays(pre.start || t, 1), name: '', phone: '', notes: '', ...pre };
  if (!F.b.unit) return;
  F.qr = false; F.force = false; F.heat = null; F.clash = null;
  drawBooking(); $sheet.hidden = false; document.body.classList.add('locked');
  if (id && F.b.start <= t && F.b.type !== 'block') salus.house(`/stay?id=${encodeURIComponent(id)}`).then((r) => { if (F.b && F.b.id === id) { F.heat = r.zones; const el = document.getElementById('bheat'); if (el) el.innerHTML = heatLine(); } }).catch(() => {});
}
const heatLine = () => (!F.heat || !F.heat.length ? '' : `Căldura a mers ${app.heatText(F.heat.reduce((a, z) => a + (z.heatMin || 0), 0))} în zona lor, cu media ${app.fmt1(F.heat.reduce((a, z) => a + z.avgTemp, 0) / F.heat.length)}° în cameră.`);
export function closeSheet() { if ($sheet.hidden) return false; $sheet.hidden = true; $sheet.innerHTML = ''; F.b = null; F.u = null; document.body.classList.remove('locked'); return true; }
const inp = (k, label, v, a = '') => `<label class="field"><span>${label}</span><input name="${k}" value="${esc(v ?? '')}" ${a}></label>`;
function readForm() { for (const el of $sheet.querySelectorAll('[name]')) F.b[el.name] = el.value; }
const wa = (b, en) => {
  const first = (b.name || '').split(' ')[0], url = guestUrl(b);
  const text = en ? `Hello${first ? ' ' + first : ''}! We look forward to welcoming you at GeoVila, Moieciu de Sus, from ${D(b.start).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', timeZone: 'UTC' })}. Directions, Wi-Fi and everything about the house: ${url}`
    : `Bună${first ? ', ' + first : ''}! Vă așteptăm la GeoVila, în Moieciu de Sus, din ${dm(b.start, { day: 'numeric', month: 'long' })}. Aici găsiți cum se ajunge, Wi-Fi-ul și tot ce ține de casă: ${url}`;
  let p = (b.phone || '').replace(/[^\d+]/g, ''); p = p.startsWith('+') ? p.slice(1) : p.startsWith('00') ? p.slice(2) : p.startsWith('0') ? '4' + p : p;
  return `https://wa.me/${p}?text=${encodeURIComponent(text)}`;
};
const guestUrl = (b) => `${salus.SERVICE}/g/${b.token}`;
function qrSvg(text) { const q = qrcode(0, 'M'); q.addData(text); q.make(); return q.createSvgTag({ cellSize: 4, margin: 8, scalable: true }); }

function drawBooking() {
  const b = F.b, ext = !!b.uid, top = $sheet.querySelector('.sheet') ? $sheet.querySelector('.sheet').scrollTop : 0;
  const seg = (k, opts) => `<div class="seg grow">${opts.map(([v, l]) => `<button type="button" data-set="${k}" data-v="${v}" class="${b[k] === v ? 'active' : ''}">${l}</button>`).join('')}</div>`;
  const n = b.start && b.end ? nights(b.start, b.end) : 0, u = unit(b.unit), sum = u && u.price && n > 0 ? u.price * n : null;
  const link = b.id && b.status === 'confirmed' && b.type !== 'block';
  $sheet.innerHTML = `<div class="shade" data-act="v:close"></div><form class="sheet" id="bform" novalidate>
    <div class="row between sh-head"><h2 class="title">${b.id ? esc(who(b)) : 'Rezervare nouă'}</h2><button type="button" class="iconbtn soft" data-act="v:close" aria-label="Închide">${ICO.x}</button></div>
    ${b.status === 'request' ? '<p class="note">Cerere de pe site. Zilele rămân libere până o accepți.</p>' : b.status === 'cancelled' ? '<p class="note">Rezervare anulată.</p>' : ''}
    ${seg('type', [['stay', 'Turiști'], ['personal', 'Noi'], ['block', 'Blochează']])}
    <label class="field"><span>Ce se ocupă</span><select name="unit" ${ext ? 'disabled' : ''}>${H.d.units.map((x) => `<option value="${x.id}" ${x.id === b.unit ? 'selected' : ''}>${esc(x.name)}</option>`).join('')}</select></label>
    <div class="two">${inp('start', 'Sosire', b.start, `type="date" required ${ext ? 'disabled' : ''}`)}${inp('end', 'Plecare', b.end, `type="date" required min="${b.start ? addDays(b.start, 1) : ''}" ${ext ? 'disabled' : ''}`)}</div>
    <p class="small muted" id="bn">${n > 0 ? nn(n) : ''}${ext ? ` · datele vin din ${esc((SRC[b.source] || SRC.altul)[0])}` : ''}</p>
    ${b.type === 'block' ? '' : `
    ${inp('name', 'Nume', b.name, 'autocomplete="off" maxlength="80"')}
    <div class="two">${inp('phone', 'Telefon', b.phone, 'type="tel" maxlength="30"')}${inp('guests', 'Persoane', b.guests, 'type="number" inputmode="numeric" min="1"')}</div>
    ${b.phone || b.email ? `<div class="row wrap">${b.phone ? `<a class="chipbtn soft" href="tel:${esc(b.phone.replace(/[^\d+]/g, ''))}">${ICO.phone}<span>Sună</span></a>` : ''}${b.email ? `<a class="chipbtn soft" href="mailto:${esc(b.email)}"><span>${esc(b.email)}</span></a>` : ''}</div>` : ''}`}
    ${b.type === 'stay' ? `<div class="two">${inp('price', 'Preț total (lei)', b.price ?? (b.id ? '' : sum ?? ''), 'type="number" inputmode="decimal" min="0"')}${inp('paid', 'Încasat (lei)', b.paid, 'type="number" inputmode="decimal" min="0"')}</div>
    ${ext ? '' : `<label class="field"><span>De unde vine</span><select name="source">${Object.entries(SRC).map(([k, [l]]) => `<option value="${k}" ${b.source === k ? 'selected' : ''}>${l}</option>`).join('')}</select></label>`}` : ''}
    ${b.type === 'block' ? '' : `<div class="two">${inp('checkin', `Ora sosirii (${set().checkin})`, b.checkin, 'type="time"')}${inp('checkout', `Ora plecării (${set().checkout})`, b.checkout, 'type="time"')}</div>`}
    <label class="field"><span>Note</span><textarea name="notes" rows="2" maxlength="2000">${esc(b.notes || '')}</textarea></label>
    ${link ? `<div class="gl"><h3 class="h">Pagina turistului</h3>${F.qr ? `<div class="qr">${qrSvg(guestUrl(b))}</div><p class="small muted center">Turistul scanează codul cu camera telefonului.</p>` : ''}
      <div class="row wrap"><button type="button" class="chipbtn soft" data-act="v:qr">${F.qr ? 'Ascunde codul' : 'Arată codul QR'}</button><a class="chipbtn soft" href="${esc(wa(b))}" target="_blank">WhatsApp</a><a class="chipbtn soft" href="${esc(wa(b, true))}" target="_blank">WhatsApp, engleză</a><button type="button" class="chipbtn soft" data-act="v:copy" data-t="${esc(guestUrl(b))}">Copiază linkul</button><button type="button" class="chipbtn soft" data-act="v:share">Trimite</button></div>
      <button type="button" class="linkbtn" data-act="v:newlink">Schimbă linkul (cel vechi nu va mai merge)</button></div>` : ''}
    <p class="small muted" id="bheat">${heatLine()}</p>
    ${F.clash ? `<div class="note bad"><b>Se suprapune cu:</b>${F.clash.map((c) => `<span>${esc(c.name || 'rezervare')}, ${esc(uname(c.unit))}, ${dm(c.start)} – ${dm(c.end)}</span>`).join('')}</div>` : ''}
    <div class="sh-foot">${b.id && !ext ? `<button type="button" class="ghost danger" data-act="v:del">Șterge</button>` : ''}<button class="primary" type="submit">${F.clash ? 'Salvează oricum' : b.status === 'request' ? 'Acceptă' : b.status === 'cancelled' ? 'Salvează' : b.id ? 'Salvează' : 'Adaugă'}</button></div>
  </form>`;
  $sheet.querySelector('.sheet').scrollTop = top;
}
async function saveBooking(extra = {}) {
  if (F.busy) return; F.busy = true;
  const b = { ...F.b, ...extra };
  if (b.status === 'request' && !extra.status) b.status = 'confirmed';
  if (F.clash) b.force = true;
  for (const k of ['token', 'uid', 'hidden', 'created', 'cleaned']) delete b[k];
  try {
    const r = await post('/booking', b, F.b.id ? 'Salvat.' : 'Rezervare adăugată.');
    if (r) { if (!F.b.id && b.type !== 'block') { const id = r.id; closeSheet(); openBooking(id); } else closeSheet(); }
  } catch (e) { F.clash = e.data.conflicts; document.getElementById('toast').hidden = true; drawBooking(); const s = $sheet.querySelector('.sheet'); s.scrollTop = s.scrollHeight; }
  F.busy = false;
}

// ---------- Vila ----------
function villa() {
  if (!H.d) return `<section class="screen"><h1 class="title">Vila</h1>${wait()}</section>`;
  const s = set(), feeds = H.d.feeds, bad = feeds.filter((f) => !f.ok).length, n = H.d.units.filter((u) => u.id !== 'villa').length;
  const filled = [s.wifiName, s.phone, s.map, s.arrivalRo, s.rulesRo, s.tipsRo].filter(Boolean).length, clean = toClean().length, open = H.d.tasks.filter((x) => !x.done).length;
  const it = (act, ico, t, sub, warn) => `<button class="nav1" data-act="${act}"><i>${ico}</i><span><b>${t}</b><em class="${warn ? 'w' : ''}">${sub}</em></span>${ICO.right}</button>`;
  return `<section class="screen"><h1 class="title">Vila</h1>
    <div class="card soft navs">
      ${it('tasks', ICO.broom, 'Curățenie și treburi', [clean ? many(clean, 'cameră de curățat', 'camere de curățat') : '', open ? many(open, 'treabă', 'treburi') : ''].filter(Boolean).join(', ') || 'totul e gata', clean)}
      ${it('guests', ICO.people, 'Pagina turiștilor', filled === 6 ? 'completă' : `completată ${filled} din 6`, !filled)}
      ${it('auto', ICO.clock, 'Încălzire automată', s.auto ? `pornită: ${app.fmt(s.comfort)}° cu oaspeți, ${app.fmt(s.eco)}° gol` : 'oprită')}
    </div>
    <div class="card soft navs">
      ${it('rooms', ICO.bed, 'Camere', n ? many(n, 'cameră', 'camere') + ' și toată vila' : 'doar toată vila')}
      ${it('calendars', ICO.link, 'Booking și Airbnb', bad ? 'un calendar nu se citește' : feeds.length ? many(feeds.length, 'calendar legat', 'calendare legate') : 'nelegate', bad)}
      ${it('money', ICO.money, 'Bani și ocupare', 'încasări, nopți, resturi de plată')}
      ${it('settings', ICO.gear, 'Setări și cont', 'alerte, scenarii, limita de 23,5°')}
    </div></section>`;
}

function rooms() {
  return `<section class="screen">${head('Camere', `<button class="addbtn" data-act="v:unit">${ICO.plus}<span>Adaugă</span></button>`)}
    <p class="muted small">O rezervare pe toată vila ocupă și camerele ei.</p>
    ${H.d.units.map((u) => `<button class="bk soft" data-act="v:unit" data-id="${u.id}"><span class="g-main"><b>${esc(u.name)}</b><span>${u.zones.length ? u.zones.map(app.zoneLabel).map(esc).join(', ') : 'fără termostat'}${u.id !== 'villa' && !u.inVilla ? ' · separat de vilă' : ''}</span></span><span class="g-when">${u.price ? `<b>${lei(u.price)}</b>pe noapte` : ''}${u.cap ? `${u.price ? ' · ' : ''}${u.cap} pers.` : ''}</span></button>`).join('')}</section>`;
}
function openUnit(id) {
  F.u = id ? JSON.parse(JSON.stringify(unit(id))) : { name: '', zones: [], inVilla: true, feeds: [] };
  drawUnit(); $sheet.hidden = false; document.body.classList.add('locked');
}
function drawUnit() {
  const u = F.u, villa_ = u.id === 'villa';
  $sheet.innerHTML = `<div class="shade" data-act="v:close"></div><form class="sheet" id="uform" novalidate>
    <div class="row between sh-head"><h2 class="title">${u.id ? esc(u.name) : 'Cameră nouă'}</h2><button type="button" class="iconbtn soft" data-act="v:close" aria-label="Închide">${ICO.x}</button></div>
    ${inp('name', 'Nume', u.name, 'maxlength="40" placeholder="de exemplu Camera 1"')}
    <div class="field"><span>Termostatul care o încălzește</span><div class="row wrap">${app.state.zones.map((z) => `<button type="button" class="pick ${u.zones.includes(z.code) ? 'on' : ''}" aria-pressed="${u.zones.includes(z.code)}" data-zone="${esc(z.code)}">${esc(z.label)}</button>`).join('')}</div></div>
    <div class="two">${inp('price', 'Preț pe noapte (lei)', u.price, 'type="number" inputmode="decimal" min="0"')}${inp('cap', 'Locuri', u.cap, 'type="number" inputmode="numeric" min="1"')}</div>
    ${villa_ ? '' : `<div class="setrow"><span>Intră în „Toată vila”<em class="small muted">Oprește pentru o clădire închiriată separat.</em></span>${sw(u.inVilla, 'v:uin', 'Intră în toată vila')}</div>`}
    <div class="sh-foot">${u.id && !villa_ ? '<button type="button" class="ghost danger" data-act="v:udel">Șterge</button>' : ''}<button class="primary" type="submit">Salvează</button></div></form>`;
}

function calendars() {
  const st = (u, s) => H.d.feeds.find((f) => f.unit === u.id && f.source === s);
  const one = (u) => `<details class="card soft calbox" ${u.feeds.length || H.d.units.length === 1 ? 'open' : ''}><summary><b>${esc(u.name)}</b><em>${u.feeds.length ? u.feeds.map((f) => (SRC[f.source] || SRC.altul)[0]).join(', ') : 'nelegată'}</em></summary><form class="cal" data-unit="${u.id}">
    ${['booking', 'airbnb'].map((s) => { const f = u.feeds.find((x) => x.source === s), k = st(u, s); return `<div class="calsrc"><b style="color:${SRC[s][1]}">${SRC[s][0]}</b>
      <label class="field"><span>Linkul lor, pus aici</span><input name="${s}" type="url" inputmode="url" autocomplete="off" placeholder="https://…" value="${esc(f ? f.url : '')}"></label>
      ${k ? `<p class="small ${k.ok ? 'muted' : 'error'}">${k.ok ? `Citit la ${new Date(k.at).toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' })}, ${many(k.n, 'rezervare', 'rezervări')}` : `Nu se citește: ${esc(k.error)}`}</p>` : ''}
      <button type="button" class="chipbtn soft" data-act="v:copy" data-t="${esc(`${salus.SERVICE}/ical/${u.ical}.ics?fara=${s}`)}">Copiază linkul nostru pentru ${SRC[s][0]}</button></div>`; }).join('')}
    <button class="ghost wide" type="submit">Salvează</button></form></details>`;
  return `<section class="screen">${head('Booking și Airbnb', `<button class="chipbtn soft" data-act="v:sync">Citește acum</button>`)}
    <div class="card soft"><p>Pentru fiecare cameră faci schimb de linkuri, o singură dată:</p><ol><li>În Booking sau Airbnb, la calendarul camerei, caută „Sincronizează calendarele” și exportă. Linkul primit îl pui aici.</li><li>Copiezi linkul nostru și îl imporți acolo.</li></ol><p class="small muted">Noi citim calendarele la 30 de minute. Booking și Airbnb le citesc pe ale noastre mai rar, uneori după câteva ore.</p></div>
    ${H.d.units.map(one).join('')}</section>`;
}

function guests() {
  const s = set(), ta = (k, l, ph) => `<label class="field"><span>${l}</span><textarea name="${k}" rows="3" placeholder="${esc(ph || '')}">${esc(s[k])}</textarea></label>`;
  return `<section class="screen">${head('Pagina turiștilor')}
    <p class="muted">Fiecare rezervare are linkul ei. Parola Wi-Fi și căldura apar doar în timpul sejurului.</p>
    <form id="gform" class="stack">
      <div class="card soft stack"><h2 class="h">Wi-Fi și contact</h2><div class="two">${inp('wifiName', 'Rețeaua Wi-Fi', s.wifiName, 'autocomplete="off"')}${inp('wifiPass', 'Parola Wi-Fi', s.wifiPass, 'autocomplete="off"')}</div>${inp('phone', 'Telefonul gazdei', s.phone, 'type="tel"')}${inp('map', 'Link Google Maps', s.map, 'type="url" placeholder="https://maps.app.goo.gl/…"')}</div>
      <div class="card soft stack"><h2 class="h">În română</h2>${ta('arrivalRo', 'Cum se ajunge', 'Drumul, parcarea, unde e cheia')}${ta('rulesRo', 'Regulile casei', 'Liniște după 22, fumatul doar afară')}${ta('tipsRo', 'Recomandări în zonă', 'Restaurante, trasee, pârtii')}</div>
      <div class="card soft stack"><h2 class="h">În engleză</h2><p class="small muted">Dacă lași gol, apare textul în română.</p>${ta('arrivalEn', 'Cum se ajunge')}${ta('rulesEn', 'Regulile casei')}${ta('tipsEn', 'Recomandări în zonă')}</div>
      <button class="primary" type="submit">Salvează</button>
    </form>
    <div class="card soft"><div class="setrow"><span>Turiștii pot regla căldura<em class="small muted">Între ${app.fmt(s.guestMin)}° și 23,5°, doar în zona lor.</em></span>${sw(s.guestHeat, 'v:gheat', 'Turiștii pot regla căldura')}</div></div>
  </section>`;
}

const stepper = (k, label, v, d, sub = '') => `<div class="setrow"><span>${label}${sub ? `<em class="small muted">${sub}</em>` : ''}</span><div class="mini"><button data-act="v:step" data-k="${k}" data-d="-${d}" aria-label="Scade">−</button><b>${v}</b><button data-act="v:step" data-k="${k}" data-d="${d}" aria-label="Crește">+</button></div></div>`;
function auto() {
  const s = set();
  return `<section class="screen">${head('Încălzire automată')}
    <div class="card soft"><div class="setrow"><span><b>${s.auto ? 'Pornită' : 'Oprită'}</b><em class="small muted">Urmează rezervările. Ce schimbi de mână rămâne până la următoarea sosire sau plecare.</em></span>${sw(s.auto, 'v:auto', 'Încălzire automată')}</div></div>
    <div class="card soft">${stepper('comfort', 'Cu oaspeți', app.fmt(s.comfort) + '°', 0.5)}${stepper('eco', 'Casa goală', app.fmt(s.eco) + '°', 0.5)}${stepper('preheatH', 'Pornește înainte de sosire', s.preheatH + ' h', 1, `La o sosire la ${s.checkin}, de la ${hm(s.checkin, -s.preheatH)}.`)}</div>
    <div class="card soft"><div class="setrow"><span>Sosirea, de la</span><input class="time" type="time" value="${s.checkin}" data-time="checkin" aria-label="Ora sosirii"></div><div class="setrow"><span>Plecarea, până la</span><input class="time" type="time" value="${s.checkout}" data-time="checkout" aria-label="Ora plecării"></div></div>
    <div class="card soft"><h2 class="h">Zone comune</h2><p class="small muted">Se încălzesc la orice rezervare de cameră, de exemplu sufrageria.</p><div class="row wrap" style="margin-top:10px">${app.state.zones.map((z) => `<button class="pick ${s.common.includes(z.code) ? 'on' : ''}" aria-pressed="${s.common.includes(z.code)}" data-act="v:common" data-z="${esc(z.code)}">${esc(z.label)}</button>`).join('')}</div></div>
    ${H.d.autoError ? `<p class="error">${esc(H.d.autoError)}</p>` : ''}
    ${H.d.autoEvents.length ? `<div class="card soft"><h2 class="h">Ce a făcut</h2>${H.d.autoEvents.map((e) => `<div class="ev"><span><b>${esc(app.zoneLabel(e.zone))}</b> ${app.fmt(e.from_t)}° → ${app.fmt(e.to_t)}°<em>${e.state === 'on' ? `pentru ${esc(e.who || 'sosire')}` : 'după plecare'}</em></span><span class="small muted">${new Date(e.ts).toLocaleString('ro-RO', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}</span></div>`).join('')}</div>` : ''}</section>`;
}
const hm = (t, h) => { const [a, b] = t.split(':').map(Number), m = (((a * 60 + b + h * 60) % 1440) + 1440) % 1440; return `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}${a * 60 + b + h * 60 < 0 ? ' din ajun' : ''}`; };
export function autoCard() {
  if (!H.d) return '';
  return `<button class="nav1 soft autoc" data-act="auto"><i>${ICO.clock}</i><span><b>Încălzire automată</b><em>${set().auto ? `pornită, după rezervări` : 'oprită'}</em></span>${ICO.right}</button>`;
}

function tasks() {
  const clean = toClean(), open = H.d.tasks.filter((x) => !x.done), done = H.d.tasks.filter((x) => x.done).slice(-10).reverse();
  return `<section class="screen">${head('Curățenie și treburi', `<button class="addbtn" data-act="v:task">${ICO.plus}<span>Adaugă</span></button>`)}
    <div class="card soft"><h2 class="h">Camere de curățat</h2>${clean.length ? clean.map((b) => `<div class="todo"><button class="tick" data-act="v:cleaned" data-id="${b.id}" aria-label="Gata: ${esc(uname(b.unit))}"></button><span><b>${esc(uname(b.unit))}</b><em>a plecat ${esc(who(b))}, ${dm(b.end)}${nextIn(b.unit)}</em></span></div>`).join('') : '<p class="muted">Toate sunt curate.</p>'}</div>
    <div class="card soft"><h2 class="h">Treburi</h2>${open.length ? open.map(todo).join('') : '<p class="muted">Nimic de făcut.</p>'}</div>
    ${done.length ? `<div class="card soft"><h2 class="h">Făcute</h2>${done.map(todo).join('')}</div>` : ''}</section>`;
}
function nextIn(u) { const n = live().filter((b) => b.type !== 'block' && b.end > today() && overlaps({ unit: u, start: today(), end: addDays(today(), 60) }, b, H.d.units) && b.start >= today())[0]; return n ? ` · următorii vin ${n.start === today() ? 'azi' : n.start === addDays(today(), 1) ? 'mâine' : dm(n.start)}` : ''; }
function openTask() {
  $sheet.innerHTML = `<div class="shade" data-act="v:close"></div><form class="sheet" id="tform" novalidate><div class="row between sh-head"><h2 class="title">Treabă nouă</h2><button type="button" class="iconbtn soft" data-act="v:close" aria-label="Închide">${ICO.x}</button></div>
    ${inp('text', 'Ce e de făcut', '', 'maxlength="300" autocomplete="off"')}
    <div class="two"><label class="field"><span>Unde</span><select name="unit"><option value="">Oriunde</option>${H.d.units.map((u) => `<option value="${u.id}">${esc(u.name)}</option>`).join('')}</select></label>${inp('due', 'Până când', '', 'type="date"')}</div>
    <div class="sh-foot"><button class="primary" type="submit">Adaugă</button></div></form>`;
  $sheet.hidden = false; document.body.classList.add('locked'); $sheet.querySelector('input').focus();
}

function money() {
  const years = [...new Set([today().slice(0, 4), ...live().map((b) => b.start.slice(0, 4))])].sort(), y = H.year && years.includes(H.year) ? H.year : today().slice(0, 4);
  const stays = live().filter((b) => b.type === 'stay'), of = stays.filter((b) => b.start.startsWith(y)), months = Array(12).fill(0), by = {};
  for (const b of of) { months[Number(b.start.slice(5, 7)) - 1] += b.price || 0; const k = by[b.source] || (by[b.source] = { n: 0, s: 0 }); k.n++; k.s += b.price || 0; }
  const taken = new Set(); for (const b of stays) for (let d = b.start; d < b.end; d = addDays(d, 1)) if (d.startsWith(y)) taken.add(d);
  const total = months.reduce((a, b) => a + b, 0), max = Math.max(...months, 1), len = nights(`${y}-01-01`, `${Number(y) + 1}-01-01`);
  const due = stays.filter((b) => (b.price || 0) > (b.paid || 0) && b.start >= addDays(today(), -60));
  return `<section class="screen">${head('Bani și ocupare')}
    ${years.length > 1 ? `<div class="seg grow">${years.map((x) => `<button data-act="v:year" data-y="${x}" class="${x === y ? 'active' : ''}">${x}</button>`).join('')}</div>` : ''}
    <div class="card soft"><div class="kpis"><div><b>${Math.round(total).toLocaleString('ro-RO')}</b><span>lei din rezervări</span></div><div><b>${taken.size}</b><span>nopți cu turiști</span></div><div><b>${Math.round(taken.size / len * 100)}%</b><span>din nopțile anului</span></div></div>
      ${total ? `<div class="mbars" role="img" aria-label="Lei pe lună">${months.map((v, i) => `<span><i style="height:${(v / max * 100).toFixed(1)}%"></i><em>${'IFMAMIIASOND'[i]}</em></span>`).join('')}</div><p class="small muted center">Luna sosirii. Cea mai bună: ${lei(max)}.</p>` : '<p class="muted center" style="margin-top:12px">Pune prețul la rezervări și apar încasările pe luni.</p>'}</div>
    ${of.length ? `<div class="card soft"><h2 class="h">De unde vin</h2>${Object.entries(by).sort((a, b) => b[1].s - a[1].s || b[1].n - a[1].n).map(([k, v]) => `<div class="ev"><span class="row" style="gap:8px"><i class="swatch" style="background:${SRC[k][1]}"></i><b>${SRC[k][0]}</b></span><span>${many(v.n, 'rezervare', 'rezervări')}${v.s ? ` · ${lei(v.s)}` : ''}</span></div>`).join('')}</div>` : ''}
    ${due.length ? `<div class="card soft"><h2 class="h">De încasat</h2>${due.map((b) => `<button class="ev" data-act="v:book" data-id="${b.id}"><span><b>${esc(who(b))}</b><em>${dm(b.start)} – ${dm(b.end)}</em></span><b>${lei((b.price || 0) - (b.paid || 0))}</b></button>`).join('')}</div>` : ''}</section>`;
}

// ---------- Lumini: the state and the commands here; each page of Light Studio opens by itself ----------
// Six moments for right now, under the thumb while the lights are on.
const QUICK = [['DROP', 'Drop', 'M5 5l7 6 7-6M5 13l7 6 7-6'], ['EXPLOSION', 'Explozie', 'M12 2v5M12 17v5M2 12h5M17 12h5M5 5l3.5 3.5M15.5 15.5 19 19M19 5l-3.5 3.5M8.5 15.5 5 19'], ['FIREWORKS', 'Artificii', 'M12 22v-6M12 3v3M12 10v2M7.500 7.500H5M19 7.500h-2.500M8.800 4.300 7 2.500M15.200 4.300 17 2.500M8.800 10.700 7 12.500M15.200 10.700 17 12.500'],
  ['WAVE', 'Val', 'M2 9c3-4 6-4 10 0s7 4 10 0M2 16c3-4 6-4 10 0s7 4 10 0'], ['CONFETTI', 'Confetti', 'M5 6l2 3M13 3l-1 4M20 8l-3 2M9 13l-3 1M17 15l2 3M5 19l1 2M12 20l2-2'], ['FREEZE', 'Îngheață', 'M12 2v20M3.300 7l17.400 10M20.700 7 3.300 17']];
const P = (d, w) => I(`<path d="${d}"/>`, w), NOTE = 'M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z', MOON = 'M20 14.500A8.500 8.500 0 1 1 9.500 4a7 7 0 0 0 10.500 10.500z', SUN = 'M12 2v2M12 20v2M4.900 4.900l1.400 1.400M17.700 17.700l1.400 1.400M2 12h2M20 12h2M4.900 19.100l1.400-1.400M17.700 6.300l1.400-1.400M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0z';
// Like a remote control: the wall with what it does now, on and off and how bright; under it what one wants: a party, a quiet evening, the rest.
function lights() {
  const L = H.lights, on = !!(L && L.live && !L.dark), is = (id) => on && L.mood === id;
  const top = () => `<div class="row between"><h1 class="title">Light Studio</h1></div><div class="lwall ${on ? 'on' : ''}"><canvas data-wall="page" role="img" aria-label="Peretele din living, ${on ? 'cum luminează acum' : 'stins'}"></canvas>${on && L.heads ? '<span class="lw-h">Heads<i class="hd"></i><i class="hd"></i></span>' : ''}</div>`;
  if (!L) return `<section class="screen lights">${top()}<div class="lctl"><p class="muted">${app.isNative() ? 'Se încarcă luminile…' : 'Luminile se pot porni doar din aplicația de pe telefon.'}</p></div></section>`;
  const pct = Math.round(L.bright * 100), S = L.set || {}, lost = on && S.led === 'none' && S.since > 9;
  let tab = H.ltab || (on ? (L.mood === 'sync' || L.mood === 'other' ? 'party' : 'relax') : app.store.get('ltab', 'party')); if (!['party', 'relax', 'set'].includes(tab)) tab = 'party';
  const range = (k, v, min, label, a, b) => `<label class="lrange">${a}<input type="range" min="${min}" max="100" value="${v}" data-light="${k}" style="--v:${v}%" aria-label="${label}"><b>${v}%</b></label>${b || ''}`;
  const sub = on ? beat(L) : L.other ? `Le comandă ${esc(L.other)}` : L.wifi ? 'Pornește-le sau alege mai jos' : 'Conectează telefonul la Wi-Fi-ul vilei';
  const ok = `<i class="okb">${ICO.ok}</i>`;
  const row = (p, ico, c, t, s) => `<button class="lrow" style="--t:${c}" data-act="v:lights" data-p="${p}"><i>${ico}</i><span><b>${t}</b><em>${esc(s)}</em></span>${ICO.right}</button>`, f = L.fire;
  const TAB = {
    party() {
      const s = is('sync');
      return `<button class="bigm ${s ? 'on' : ''}" data-act="v:mood" data-id="sync" aria-pressed="${s}"><canvas data-fx="sync"></canvas>${s ? ok : ''}<span><b>Super Sync</b><em>${s ? 'Merge acum: luminile urmează piesa' : 'Atinge: luminile urmează singure piesa'}</em></span></button>
      <h2 class="h mon">Efect pe loc${on ? '' : '<small>merg după ce pornești luminile</small>'}</h2>
      <div class="quick ${on ? '' : 'dim'}">${QUICK.map(([id, name, d]) => `<button data-act="v:quick" data-id="${id}" data-quick="${id}">${P(d, 24)}<span>${name}</span></button>`).join('')}</div>
      <h2 class="h mon">Muzica<small>${esc(L.sound.bluetooth ? L.sound.name : 'din telefon')}</small></h2>
      <div class="lbox"><div class="keys"><button data-act="v:key" data-v="previous" aria-label="Piesa dinainte">${P('M18 6l-8 6 8 6zM6 6v12')}</button><button class="mid" data-act="v:key" data-v="play" aria-label="Pornește sau oprește muzica">${ICO.play}</button><button data-act="v:key" data-v="next" aria-label="Piesa următoare">${P('M6 6l8 6-8 6zM18 6v12')}</button></div>${range('volume', L.sound.volume, 0, 'Volumul muzicii', ICO.sound)}</div>
      <div class="lrows">${row('fun', ICO.dice, '72, 200, 140', 'Jocuri și mesaje', 'Ruleta, statuile, un nume scris pe perete')}${row('speaker', ICO.sound, '90, 162, 255', 'Boxa', 'Alege boxa Bluetooth')}</div>`;
    },
    relax() {
      const names = { LISTENER: 'ascultă piesa' }, ms = L.moods.filter((m) => m.id !== 'sync'), list = [...ms.filter((m) => m.id === 'LISTENER'), ...ms.filter((m) => m.id !== 'LISTENER')];
      return `<p class="lhint">Atinge o atmosferă și luminile pornesc.</p><div class="moods">${list.map((m) => `<button class="mood ${is(m.id) ? 'on' : ''}" data-act="v:mood" data-id="${esc(m.id)}" aria-pressed="${is(m.id)}"><canvas data-fx="${esc(m.id)}"></canvas>${is(m.id) ? ok : ''}<b>${esc(m.name)}${names[m.id] ? `<small>${names[m.id]}</small>` : ''}</b></button>`).join('')}</div>${f ? `<div class="lrows">${row('fire', ICO.fire, '245, 140, 60', 'Șemineu', f.on == null ? 'Aprinde, flacără, sunet' : f.on ? `Aprins${f.level ? `, flacără ${f.level}` : ''}` : 'Stins')}</div>` : ''}`;
    },
    // What stands behind the lights, in plain words: who answers, where the heads shine, what they listen to.
    set() {
      const c = S.check || {}, st = (v) => v === 'ok' ? ['ok', 'Răspund'] : v === 'none' ? (S.since > 9 ? ['bad', 'Nu răspund, le caut'] : ['', 'Le caut…']) : v === 'off' ? ['bad', 'Oprite din instalație'] : ['', 'Se vede după ce pornești luminile'];
      const line = (name, [k, text]) => `<div class="lk"><i class="${k}"></i><b>${name}</b><em>${text}</em></div>`;
      const seg = (act, now, list) => `<div class="lseg">${list.map(([v, n]) => `<button data-act="${act}" data-v="${v}" class="${String(now) === String(v) ? 'active' : ''}" aria-pressed="${String(now) === String(v)}">${n}</button>`).join('')}</div>`;
      const mark = { '✓': 'ok', '✕': 'bad', '🔧': 'fix' }, found = String(c.text || '').split('\n').filter(Boolean).map((x) => { const m = Object.keys(mark).find((k) => x.startsWith(k)); return [m ? mark[m] : '', x.replace(/^(✓|✕|🔧|ℹ)\s*/u, '')]; });
      const bad = found.filter((x) => x[0] !== 'ok'), good = found.length - bad.length;
      const place = S.toPlace ? (S.placed >= S.toPlace ? 'Stânga și dreapta sunt setate' : `${S.toPlace - S.placed} de setat`) : '';
      return `<h2 class="h mon">Legătura cu luminile</h2><div class="lbox lks">${line('Wi-Fi', L.wifi ? ['ok', 'Conectat'] : ['bad', 'Telefonul nu e pe Wi-Fi-ul vilei'])}${line('Panouri', st(S.led))}${L.heads ? line('Heads', st(S.dmx)) : ''}
        <button class="lchk" data-act="v:lcheck" ${c.running ? 'disabled' : ''}>${c.running ? 'Verific, câteva secunde…' : 'Verifică și repară'}</button>
        ${!c.running && found.length ? `<div class="lfound">${bad.map(([k, x]) => `<p class="${k}">${esc(x)}</p>`).join('')}${good > 0 ? `<p class="ok">${good === 1 ? 'Un lucru verificat e în regulă' : `${good} lucruri verificate sunt în regulă`}.</p>` : ''}</div>` : ''}</div>
      ${L.heads ? `<h2 class="h mon">Heads</h2><div class="lrows"><div class="lrow still" style="--t:184, 104, 255"><i>${ICO.beam}</i><span><b>Heads pornite</b><em>Merg împreună cu panourile</em></span>${sw(S.headsOn, 'v:lheads', 'Heads pornite')}</div>${row('where', P('M12 21s-6.500-5.700-6.500-11a6.500 6.500 0 0 1 13 0c0 5.300-6.500 11-6.500 11zM14.500 10a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z'), '184, 104, 255', 'Unde bat', place)}${row('heads', ICO.sliders, '184, 104, 255', 'Mișcare, lumină, culoare', 'Câte trei butoane pentru fiecare')}</div>` : ''}
      <h2 class="h mon">Muzica pe care o urmează</h2><div class="lrows">${S.phone ? `<div class="lopt"><b>De unde o aud</b>${seg('v:lsource', S.source, [['phone', 'Din telefon'], ['mic', 'Din cameră']])}</div>` : ''}
        <div class="lrow still" style="--t:255, 200, 90"><i>${P('M13 2 4 14h7l-1 8 9-12h-7z')}</i><span><b>Clipiri rapide la drop</b><em>${S.owner ? 'Anunță invitații; nu la epilepsie' : 'Cere întâi PIN-ul proprietarului'}</em></span>${sw(S.max && S.owner, 'v:lmax', 'Clipiri rapide la drop')}</div>
        ${row('sync', P(NOTE), '255, 200, 90', 'Piese învățate', 'Lista de petrecere, puterea dropului')}</div>
      <h2 class="h mon">Se sting singure<small>${S.sleep > 0 ? `peste ${S.sleep} min` : ''}</small></h2><div class="lrows"><div class="lopt">${seg('v:lsleep', S.sleep > 0 ? '' : 0, [[0, 'Nu'], [30, '30 min'], [60, '1 oră'], [120, '2 ore']])}</div></div>
      <h2 class="h mon">Rar, la instalare</h2><div class="lrows">${row('setup', ICO.gear, '150, 165, 190', 'Instalația', 'Adrese, benzi LED, limite; cu PIN')}${row('studio', ICO.sliders, '150, 165, 190', 'Party Studio', 'Efecte alese de mână, spectacole')}
        <button class="lrow" style="--t:150, 165, 190" data-act="v:lfile"><i>${P('M12 3v12M7 10l5 5 5-5M4 20h16')}</i><span><b>Ia setările din fișier</b><em>Doar dacă ai schimbat ceva în aplicația veche</em></span>${ICO.right}</button></div>`;
    },
  };
  const t = (id, ico, name) => `<button role="tab" aria-selected="${tab === id}" class="${tab === id ? 'active' : ''}" data-act="v:ltab" data-id="${id}">${ico}<span>${name}</span></button>`;
  return `<section class="screen lights">${top()}
    <div class="lctl ${on ? 'on' : ''}">
      <div class="lnow"><span><b>${on ? esc(L.title) : 'Luminile sunt oprite'}</b><em id="lbpm">${sub}</em></span><button class="lpow ${on ? 'off' : ''}" data-act="${on ? 'v:lightsoff' : 'v:lightson'}">${ICO.power}${on ? 'Stinge' : L.other ? 'Preia' : 'Pornește'}</button></div>
      <div class="lbright">${range('bright', pct, 5, 'Cât de tare luminează', ICO.bulb, `<div class="dn" role="group" aria-label="Zi sau noapte"><button data-act="v:lday" data-v="0" class="${L.day ? '' : 'active'}" aria-pressed="${!L.day}" aria-label="Noapte">${P(MOON, 19)}</button><button data-act="v:lday" data-v="1" class="${L.day ? 'active' : ''}" aria-pressed="${!!L.day}" aria-label="Zi, mai tare">${P(SUN, 19)}</button></div>`)}</div>
    </div>
    ${lost && tab !== 'set' ? `<button class="lwarn" data-act="v:lcheck"><span>Panourile nu răspund încă</span><b>Verifică</b></button>` : ''}
    <div class="ltabs" role="tablist">${t('party', P(NOTE, 20), 'Petrecere')}${t('relax', P(MOON, 20), 'Relaxare')}${t('set', ICO.gear, 'Setări')}</div>
    ${TAB[tab]()}
  </section>`;
}
const sliding = () => Date.now() - H.sliding < 1500;
const beat = (L) => (L.mood !== 'sync' ? 'Aprinse' : L.bpm ? [L.part, `${L.bpm} BPM`].filter(Boolean).map(esc).join(', ') : 'Aștept muzica');
// The page is drawn again only when something other than the beat has changed, and never under a finger on the slider.
async function lightState() {
  if (!app.isNative() || sliding()) return;
  let n = null;
  try { n = await Lights.status(); } catch { /* not ready yet */ }
  if (sliding()) return;
  const k = (x) => x && JSON.stringify({ ...x, bpm: 0, part: 0, set: { ...x.set, since: !!x.set && x.set.since > 9 } }), same = k(n) === k(H.lights);
  H.lights = n;
  const el = document.getElementById('lbpm');
  if (!same) app.render(); else if (el && n && n.live && !n.dark) el.innerHTML = beat(n);
}
// When Android has to ask something first, its questions are shown over this page, and then the lights start.
async function light(what, value = '', page = { page: 'lights', start: true }) {
  try { const r = await Lights.run({ what, value: String(value) }); if (!r.ok) await Lights.open(page); } catch (e) { app.toast(e.message || 'Luminile nu au răspuns.'); }
  setTimeout(lightState, 500);
}
// Shows right away what was asked for; what the phone says afterwards has the last word.
async function lightNow(what, value, now) {
  const was = H.lights; H.sliding = Date.now(); if (was) { H.lights = { ...was, ...now, bpm: 0 }; app.render(); }
  let ok = false; try { ok = (await Lights.run({ what, value: String(value || '') })).ok; if (!ok) await Lights.open({ page: 'lights', start: true }); } catch (e) { app.toast(e.message || 'Luminile nu au răspuns.'); }
  if (!ok) { H.sliding = 0; H.lights = was; app.render(); } setTimeout(lightState, ok ? 1600 : 600); if (!ok) setTimeout(lightState, 1800);
}
// One of the settings: seen at once, then as the phone has it.
function lightSet(what, value, now) { H.sliding = Date.now(); H.lights = { ...H.lights, set: { ...H.lights.set, ...now } }; app.render(); light(what, value); }
// The check takes a few seconds: what it finds is shown as soon as it is there.
function watchCheck(n = 0) { setTimeout(async () => { await lightState(); const c = ((H.lights || {}).set || {}).check; if (c && c.running && n < 25) watchCheck(n + 1); }, 900); }
// The file exported by the app there was before.  The picker lives outside the page, which is drawn again meanwhile.
function pickSettings() {
  const f = H.pick = document.createElement('input'); f.type = 'file';
  f.onchange = async () => { const x = f.files && f.files[0]; if (!x) return; try { if (x.size > 2e6) throw new Error('Acesta nu e fișierul cu setările luminilor.'); await Lights.run({ what: 'import', value: await x.text() }); app.toast('Gata, setările luminilor sunt aici.'); } catch (e) { app.toast(e.message || 'Nu am putut citi fișierul.'); } lightState(); };
  f.click();
}
setInterval(() => { if (app && !document.hidden && ['home', 'lights'].includes(app.state.view)) lightState(); }, 3000);
let lastLight = 0;
document.addEventListener('input', (ev) => {
  const k = ev.target.dataset && ev.target.dataset.light; if (!k) return;
  const v = Number(ev.target.value); H.sliding = Date.now();
  ev.target.style.setProperty('--v', `${v}%`); ev.target.nextElementSibling.textContent = `${v}%`;
  if (Date.now() - lastLight > 120) { lastLight = Date.now(); Lights.run({ what: k, value: String(v / 100) }).catch(() => {}); }
});

export function alertsCard() {
  if (!app.isNative()) return '';
  return `<div class="card soft"><div class="setrow"><span>Alerte pe telefon<em class="small muted">Îngheț, termostat fără semnal, cereri, sosiri. Verific cam la 15–30 de minute.</em></span>${sw(H.alertsOn, 'v:alerts', 'Alerte pe telefon')}</div></div>`;
}
export function opened(tab) { if (tab === 'lights' || tab === 'home') lightState(); if (tab === 'settings' && app.isNative()) app.widget.alertsState().then((r) => { H.alertsOn = r.on; app.render(); }).catch(() => {}); if (['home', 'bookings', 'villa'].includes(tab)) load(true); }
export function view(v) {
  if (v === 'lights') return lights();
  const f = { bookings, villa, rooms, calendars, guests, auto, tasks, money }[v];
  if (!f) return null;
  return H.d || v === 'bookings' || v === 'villa' ? f() : `<section class="screen">${head('Vila')}${wait()}</section>`;
}
// Keeps the calendar where it was scrolled when the page is drawn again.
export function keepScroll() { const el = document.querySelector('[data-keep]'), x = el ? el.scrollLeft : null; return () => { const n = document.querySelector('[data-keep]'); if (n && x != null) n.scrollLeft = x; }; }

// ---------- events ----------
const sure = (() => { let last = ''; let t = 0; return (key, msg) => { if (last === key && Date.now() - t < 5000) { last = ''; return true; } last = key; t = Date.now(); app.toast(msg); return false; }; })();
let stepT, stepV = {};
export function click(act, el) {
  if (act === 'lights' && !app.isNative()) return false;
  if (!act.startsWith('v:')) return false;
  const id = el.dataset.id;
  if (act === 'v:reload') { H.at = 0; load(); }
  else if (!H.d && !/^v:(lights|lightsoff|lightson|lday|ltab|lcheck|lheads|lsource|lsleep|lmax|lfile|mood|quick|fire|fireon|sound|vol|key|alerts|close)$/.test(act)) { /* still loading */ }
  else if (act === 'v:book') { if (H.d.bookings.some((b) => b.id === id)) openBooking(id); }
  else if (act === 'v:new') openBooking(null, el.dataset.start ? { unit: el.dataset.unit, start: el.dataset.start, end: addDays(el.dataset.start, 1) } : {});
  else if (act === 'v:guestqr') { openBooking(id, {}); F.qr = true; drawBooking(); const q = $sheet.querySelector('.gl'); if (q) q.scrollIntoView({ block: 'center' }); }
  else if (act === 'v:guestw') { const b = inside()[0] || nextStay(); if (b) openBooking(b.id); else app.goTab('guests'); }
  else if (act === 'v:arrange') drawArrange();
  else if (act === 'v:move' || act === 'v:showw') {
    const l = layout(), i = l.findIndex((x) => x[0] === el.dataset.k);
    if (act === 'v:showw') l[i][1] = l[i][1] ? 0 : 1; else { const [x] = l.splice(i, 1); l.splice(i + Number(el.dataset.d), 0, x); }
    app.store.set('widgets', l); app.vibrate(8); drawArrange(); app.render();
  }
  else if (act === 'v:close') closeSheet();
  else if (act === 'v:month') { const n = Number(el.dataset.n); H.month = n ? addDays(H.month || addDays(today(), -3), n) : null; const s = document.querySelector('.tl'); if (s) s.scrollLeft = 0; app.render(); }
  else if (act === 'v:past') { H.past = !!el.dataset.v; app.render(); }
  else if (act === 'v:year') { H.year = el.dataset.y; app.render(); }
  else if (act === 'v:accept') { openBooking(id); saveBooking(); }
  else if (act === 'v:refuse') { if (sure('r' + id, 'Apasă încă o dată ca să refuzi cererea.')) post('/booking/delete', { id }, 'Cerere refuzată. Nu i-am trimis niciun mesaj.'); }
  else if (act === 'v:cleaned') { const b = H.d.bookings.find((x) => x.id === id); app.vibrate(15); Promise.all(live().filter((x) => x.unit === b.unit && !x.cleaned && x.type !== 'block' && leaveAt(x, set()) <= Date.now() && x.end >= addDays(today(), -14)).map((x) => post('/booking', { id: x.id, cleaned: true }))).then(() => app.toast(`${uname(b.unit)}: curată.`)); }
  else if (act === 'v:taskdone') { app.vibrate(15); post('/task', { id, done: !!el.dataset.on }); }
  else if (act === 'v:task') openTask();
  else if (act === 'v:unit') openUnit(id);
  else if (act === 'v:uin') { keepUnit(); F.u.inVilla = !F.u.inVilla; drawUnit(); }
  else if (act === 'v:udel') { if (sure('u' + F.u.id, 'Apasă încă o dată ca să ștergi camera.')) post('/unit/delete', { id: F.u.id }, 'Camera a fost ștearsă.').then((r) => r && closeSheet()); }
  else if (act === 'v:del') { if (sure('b' + F.b.id, 'Apasă încă o dată ca să ștergi rezervarea.')) post('/booking/delete', { id: F.b.id }, 'Rezervare ștearsă.').then((r) => r && closeSheet()); }
  else if (act === 'v:qr') { readForm(); F.qr = !F.qr; drawBooking(); }
  else if (act === 'v:newlink') { if (sure('l' + F.b.id, 'Apasă încă o dată: linkul trimis nu va mai merge.')) { readForm(); post('/booking/link', { id: F.b.id }, 'Link nou.').then((r) => { if (r && F.b) { F.b.token = H.d.bookings.find((b) => b.id === F.b.id).token; drawBooking(); } }); } }
  else if (act === 'v:copy') Clipboard.write({ string: el.dataset.t }).then(() => app.toast('Link copiat.'), () => app.toast('Nu s-a putut copia.'));
  else if (act === 'v:share') Share.share({ title: 'GeoVila', url: guestUrl(F.b) }).catch(() => {});
  else if (act === 'v:sync') { app.toast('Citesc calendarele…'); post('/sync', {}, 'Calendarele sunt la zi.'); }
  else if (act === 'v:auto') post('/settings', { auto: !set().auto }, set().auto ? 'Încălzirea automată e oprită.' : 'Încălzirea automată e pornită.');
  else if (act === 'v:gheat') { const on = !set().guestHeat; el.classList.toggle('on', on); el.setAttribute('aria-checked', on); salus.house('/settings', { guestHeat: on }).then((r) => take(r.house), () => { el.classList.toggle('on', !on); app.toast('Nu s-a salvat.'); }); }
  else if (act === 'v:common') { const z = el.dataset.z, c = set().common; post('/settings', { common: c.includes(z) ? c.filter((x) => x !== z) : [...c, z] }); }
  else if (act === 'v:step') {
    const k = el.dataset.k, lim = { comfort: [15, 23.5], eco: [5, 18], preheatH: [0, 48] }[k];
    set()[k] = stepV[k] = Math.min(lim[1], Math.max(lim[0], set()[k] + Number(el.dataset.d))); app.vibrate(8); app.render(true);
    clearTimeout(stepT); stepT = setTimeout(() => { const v = stepV; stepV = {}; post('/settings', v); }, 900);
  } else if (/^v:(lights|lightson|lightsoff|lday|mood|quick|fire|fireon|sound|vol|key)$/.test(act) && !app.isNative()) app.toast('Luminile merg doar din aplicația de pe telefon.');
  else if (act === 'v:lights') Lights.open({ page: el.dataset.p || 'lights' }).catch((e) => app.toast(e.message || 'Light Studio nu s-a deschis.'));
  else if (act === 'v:lightson') { app.vibrate(15); lightNow('start', '', { live: true, dark: false }); }
  else if (act === 'v:lightsoff') { app.vibrate(15); lightNow('stop', '', { live: false }); }
  else if (act === 'v:lday') { app.vibrate(8); lightNow('day', el.dataset.v, { day: el.dataset.v === '1' }); }
  else if (act === 'v:lcheck') { app.vibrate(8); H.ltab = 'set'; H.lights = { ...H.lights, set: { ...(H.lights || {}).set, check: { running: true } } }; app.render(); scrollTo(0, 0); light('check').then(watchCheck); }
  else if (act === 'v:lheads') { app.vibrate(8); const on = !H.lights.set.headsOn; lightSet('headson', on ? 1 : 0, { headsOn: on }); }
  else if (act === 'v:lsource') { app.vibrate(8); lightSet('source', el.dataset.v, { source: el.dataset.v }); }
  else if (act === 'v:lsleep') { app.vibrate(8); const m = Number(el.dataset.v); lightSet('sleep', m, { sleep: m }); app.toast(m ? `Luminile se sting singure peste ${m} de minute.` : 'Nu se mai sting singure.'); }
  else if (act === 'v:lmax') { app.vibrate(8); const on = !(H.lights.set.max && H.lights.set.owner); if (H.lights.set.owner) lightSet('max', on ? 1 : 0, { max: on }); else { app.toast('Scrie întâi PIN-ul, apoi pornește-le de aici.'); Lights.open({ page: 'setup' }).catch(() => {}); } }
  else if (act === 'v:lfile') pickSettings();
  else if (act === 'v:ltab') { H.ltab = id; app.store.set('ltab', id); app.vibrate(6); app.render(); }
  else if (act === 'v:fire') Lights.open({ page: 'fire' }).catch(() => {});
  else if (act === 'v:sound') Lights.open({ page: 'speaker' }).catch(() => {});
  else if (act === 'v:fireon') { app.vibrate(15); light('fire', el.dataset.v, { page: 'fire' }); }
  else if (act === 'v:vol') { app.vibrate(6); light('louder', el.dataset.v); }
  else if (act === 'v:key') { app.vibrate(6); light('key', el.dataset.v); }
  else if (act === 'v:quick') { if (!(H.lights && H.lights.live && !H.lights.dark)) return app.toast('Pornește întâi luminile.'), true; app.vibrate(20); light('quick', id); }
  else if (act === 'v:mood') { app.vibrate(10); const m = ((H.lights || {}).moods || []).find((x) => x.id === id); lightNow('mood', id, { live: true, dark: false, mood: id, title: m ? m.name : '' }); }
  else if (act === 'v:alerts') app.widget.alerts({ on: !H.alertsOn }).then((r) => { H.alertsOn = r.on; if (!r.on && r.denied) app.toast('Android nu a dat voie. Pornește notificările pentru GeoVila din setările telefonului.'); app.render(); }).catch((e) => app.toast(e.message));
  return true;
}
function keepUnit() { for (const el of $sheet.querySelectorAll('[name]')) F.u[el.name] = el.value; }

$sheet.addEventListener('click', (ev) => {
  const s = ev.target.closest('[data-set]'), z = ev.target.closest('[data-zone]'), a = ev.target.closest('[data-act]');
  if (s) { readForm(); F.b[s.dataset.set] = s.dataset.v; F.clash = null; drawBooking(); }
  else if (z) { const c = z.dataset.zone; F.u.zones = F.u.zones.includes(c) ? F.u.zones.filter((x) => x !== c) : [...F.u.zones, c]; z.classList.toggle('on'); z.setAttribute('aria-pressed', F.u.zones.includes(c)); }
  else if (a) click(a.dataset.act, a);
});
$sheet.addEventListener('change', (ev) => {
  const el = ev.target; if (!F.b || !['start', 'end', 'unit'].includes(el.name)) return;
  const was = F.b.start && F.b.end ? nights(F.b.start, F.b.end) : 1, oldSum = autoPrice(F.b), priced = $sheet.querySelector('[name=price]');
  readForm(); F.clash = null;
  if (el.name === 'start' && F.b.start && (!F.b.end || F.b.end <= F.b.start)) F.b.end = addDays(F.b.start, Math.max(1, was));
  // The suggested price follows the dates until another one is typed.
  if (!F.b.id && priced && (priced.value === '' || Number(priced.value) === oldSum)) F.b.price = autoPrice(F.b) ?? '';
  drawBooking();
});
const autoPrice = (b) => { const u = unit(b.unit), n = b.start && b.end ? nights(b.start, b.end) : 0; return u && u.price && n > 0 ? u.price * n : null; };
document.addEventListener('submit', async (ev) => {
  const f = ev.target, v = () => Object.fromEntries([...f.querySelectorAll('[name]')].map((x) => [x.name, x.value]));
  if (f.id === 'bform') { ev.preventDefault(); readForm(); saveBooking(F.b.status === 'cancelled' ? { status: 'cancelled' } : {}); }
  else if (f.id === 'uform') { ev.preventDefault(); keepUnit(); if (await post('/unit', F.u, 'Salvat.')) closeSheet(); }
  else if (f.id === 'tform') { ev.preventDefault(); if (await post('/task', v(), 'Adăugat.')) closeSheet(); }
  else if (f.id === 'gform') { ev.preventDefault(); document.activeElement.blur(); await post('/settings', v(), 'Salvat. Turiștii văd imediat.'); }
  else if (f.classList.contains('cal')) {
    ev.preventDefault(); const u = unit(f.dataset.unit), x = v(); document.activeElement.blur();
    const feeds = [...u.feeds.filter((y) => !(y.source in x)), ...Object.entries(x).filter(([, url]) => url.trim()).map(([source, url]) => ({ source, url: url.trim() }))];
    if (await post('/unit', { ...u, feeds })) post('/sync', {}, 'Salvat. Am citit calendarele.');
  }
});
document.addEventListener('change', (ev) => { const k = ev.target.dataset && ev.target.dataset.light; if (k) { H.sliding = 0; light(k, Number(ev.target.value) / 100); } });
document.addEventListener('change', (ev) => { const k = ev.target.dataset && ev.target.dataset.time; if (k && ev.target.value) post('/settings', { [k]: ev.target.value }, 'Salvat.'); });
