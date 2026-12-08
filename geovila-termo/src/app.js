import * as salus from './salus.js';

const APP_VERSION = '1.0.0';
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
  { id: 'vin', label: 'Vin la Moieciu', t: 21, color: '#FF9F43' },
  { id: 'plec', label: 'Plecăm', t: 12, color: '#5AB0FF' },
  { id: 'inghet', label: 'Antiîngheț', t: 7, color: '#7DD3FC' },
];
const MOIECIU = { lat: 45.4996, lon: 25.3333 };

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
};

// ---------- helpers ----------
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmt = (n) => (n == null ? '–' : (Number.isInteger(n) ? String(n) : n.toFixed(1)).replace('.', ','));
const store = {
  get(k, d) { try { const v = localStorage.getItem('gt.' + k); return v == null ? d : JSON.parse(v); } catch { return d; } },
  set(k, v) { try { localStorage.setItem('gt.' + k, JSON.stringify(v)); } catch { /* ignore */ } },
};
function scenes() { return store.get('scenes', DEFAULT_SCENES); }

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
  back: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F1F5FB" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M15 18l-6-6 6-6"/></svg>',
  refresh: (spin) => `<svg class="${spin ? 'spin' : ''}" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#F1F5FB" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M21 12a9 9 0 1 1-2.6-6.4M21 4v5h-5"/></svg>`,
  minus: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#5AB0FF" stroke-width="2.5" stroke-linecap="round" aria-hidden="true"><path d="M5 12h14"/></svg>',
  plus: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#FF9F43" stroke-width="2.5" stroke-linecap="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>',
  home: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z"/></svg>',
  gear: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1"/></svg>',
  snow: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#7DD3FC" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M12 2v20M4.9 6.9l14.2 10.2M19.1 6.9 4.9 17.1"/></svg>',
};

function zoneView(z) {
  const live = state.live[z.code] || {};
  const p = state.pending[z.code];
  const setpoint = p ? p.target : live.setpoint;
  return { ...z, ...live, setpoint, pending: !!p };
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
    // Clear pending commands the thermostat has confirmed (or that are too old).
    for (const [code, p] of Object.entries(state.pending)) {
      const live = state.live[code];
      if (live && live.setpoint != null && Math.abs(live.setpoint - p.target) < 0.01) delete state.pending[code];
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
    const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${MOIECIU.lat}&longitude=${MOIECIU.lon}&current=temperature_2m`);
    const d = await r.json();
    if (typeof d?.current?.temperature_2m === 'number') { state.outside = d.current.temperature_2m; render(); }
  } catch { /* weather is optional */ }
}

let pollTimer;
function schedulePoll(ms) {
  clearTimeout(pollTimer);
  pollTimer = setTimeout(async () => {
    if (document.visibilityState === 'visible' && state.view !== 'login') await refresh({ quiet: true });
    schedulePoll(Object.keys(state.pending).length ? 5000 : 30000);
  }, ms);
}

async function setZone(z, target) {
  state.pending[z.code] = { target, since: Date.now() };
  render();
  try {
    await salus.setSetpoint(z.code, target);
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
  const results = await Promise.allSettled(state.zones.map((z) => salus.setSetpoint(z.code, t)));
  results.forEach((r, i) => { if (r.status === 'rejected') delete state.pending[state.zones[i].code]; });
  const failed = results.filter((r) => r.status === 'rejected');
  if (failed.length) handleError(failed[0].reason);
  else toast(`„${s.label}”: toate zonele pe ${fmt(t)}°.`);
  render();
  schedulePoll(5000);
}

// ---------- views ----------
function viewLogin() {
  return `<section class="screen login">
    <div><p class="muted small">Încălzire Moieciu</p><h1 class="title" style="font-size:34px;margin-top:4px">Geovila Termo</h1></div>
    <p class="muted">Intră cu același cont ca în aplicația Salus. Parola nu se salvează: telefonul păstrează doar sesiunea.</p>
    <form id="loginForm" style="display:flex;flex-direction:column;gap:14px">
      <label class="field"><span class="small muted">Email Salus</span><input id="email" type="email" autocomplete="username" required value="${esc(salus.currentEmail() || store.get('email', ''))}"></label>
      <label class="field"><span class="small muted">Parolă</span><input id="password" type="password" autocomplete="current-password" required></label>
      ${state.error ? `<p class="error">${esc(state.error)}</p>` : ''}
      <button class="primary" type="submit" ${state.loading ? 'disabled' : ''}>${state.loading ? 'Se conectează…' : 'Intră în cont'}</button>
    </form>
  </section>`;
}

function viewHome() {
  const zs = state.zones.map(zoneView);
  const heating = zs.filter((z) => z.running).length;
  const updated = state.lastUpdate ? state.lastUpdate.toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' }) : '–';
  const offline = zs.filter((z) => z.online === false).length;
  return `<section class="screen">
    <div class="row between" style="align-items:flex-start">
      <div><p class="muted small" style="font-weight:500">Moieciu · ${greeting()}</p><h1 class="title" style="font-size:28px;margin-top:4px;white-space:nowrap">Geovila Termo</h1></div>
      <div class="row" style="gap:8px">
        ${state.outside != null ? `<div class="chip">${ICON.snow}<b>${fmt(Math.round(state.outside))}°</b><span class="small muted">afară</span></div>` : ''}
        <button class="iconbtn" data-act="refresh" aria-label="Reîmprospătează">${ICON.refresh(state.loading)}</button>
      </div>
    </div>

    <div class="card row">
      <div class="boiler-icon ${heating ? 'on' : ''}">${ICON.flame(heating ? '#FF9F43' : '#9AA8BF')}</div>
      <div style="flex:1;min-width:0"><p style="font-weight:600">Ariston 65 kW</p><p class="small muted">${heating ? (heating === 1 ? '1 zonă cere căldură' : heating + ' zone cer căldură') : 'Nicio zonă nu cere căldură'}</p></div>
      <span class="pill ${heating ? 'on' : ''}">${heating ? 'Pornită' : 'Repaus'}</span>
    </div>

    <div style="display:flex;flex-direction:column;gap:10px">
      <h2 class="label">Scenarii rapide</h2>
      <div class="scenes">${scenes().map((s, i) => `<button class="scene" data-act="scene" data-i="${i}"><b style="color:${esc(s.color)}">${fmt(s.t)}°</b><span>${esc(s.label)}</span></button>`).join('')}</div>
    </div>

    <div style="display:flex;flex-direction:column;gap:10px">
      <div class="row between"><h2 class="label">Zone</h2><span class="small muted">${heating} din ${zs.length} încălzesc</span></div>
      <div class="zones">${zs.length ? zs.map((z, i) => `
        <button class="zone ${z.running ? 'heating' : ''} ${z.online === false ? 'offline' : ''}" data-act="zone" data-i="${i}">
          <div class="row between" style="width:100%"><span style="font-weight:600">${esc(z.label)}</span>${z.running ? ICON.flame('#FF9F43') : ''}</div>
          <span class="temp">${fmt(z.temp)}<small>°</small></span>
          <span class="row" style="gap:6px"><span class="small muted">setat</span><span class="set ${z.running ? 'heat' : ''}">${fmt(z.setpoint)}°</span>${z.pending ? '<span class="pending">se trimite…</span>' : ''}</span>
        </button>`).join('') : `<p class="muted">${state.loading ? 'Se încarcă zonele…' : 'Nu am găsit termostate.'}</p>`}</div>
      <p class="small muted" style="text-align:center">Actualizat la ${updated}${offline ? ` · ${offline} offline` : ''}</p>
    </div>
  </section>`;
}

function viewZone() {
  const z = zoneView(state.zones[state.selected]);
  const t = z.setpoint ?? 12;
  const len = Math.max(0, Math.min(1, (t - 5) / 25)) * 471.24;
  const color = z.running ? '#FF9F43' : '#5AB0FF';
  const holdLabel = z.hold === 2 ? 'Manual' : z.hold === 0 ? 'Program' : '–';
  return `<section class="screen">
    <div class="row">
      <button class="iconbtn" data-act="home" aria-label="Înapoi">${ICON.back}</button>
      <div style="flex:1;min-width:0"><h1 class="title" style="font-size:24px">${esc(z.label)}</h1><p class="small muted">${esc(z.name)}</p></div>
      <span class="pill ${z.running ? 'on' : ''}">${z.pending ? 'Se trimite…' : z.running ? 'Încălzește' : 'Temperatură atinsă'}</span>
    </div>
    <div class="dial">
      <svg width="250" height="250" viewBox="0 0 250 250" aria-hidden="true">
        <circle cx="125" cy="125" r="100" fill="none" stroke="#1F2D47" stroke-width="16" stroke-linecap="round" stroke-dasharray="471.24 628.32" transform="rotate(135 125 125)"/>
        <circle cx="125" cy="125" r="100" fill="none" stroke="${color}" stroke-width="16" stroke-linecap="round" stroke-dasharray="${len.toFixed(2)} 628.32" transform="rotate(135 125 125)"/>
      </svg>
      <div class="center"><span class="small muted">acum</span><span class="big">${fmt(z.temp)}°</span></div>
    </div>
    <div class="stepper">
      <button data-act="step" data-d="-0.5" aria-label="Scade temperatura">${ICON.minus}</button>
      <div class="val"><span class="small muted">setat</span><b style="color:${color}">${fmt(t)}°</b>${z.pending ? '<span class="pending">aștept confirmarea</span>' : ''}</div>
      <button data-act="step" data-d="0.5" aria-label="Crește temperatura">${ICON.plus}</button>
    </div>
    <div class="facts">
      <div class="card"><span class="small muted">Mod</span><b>${holdLabel}</b></div>
      <div class="card"><span class="small muted">Baterie</span><b>${z.battery == null ? '–' : z.battery >= 2 ? 'OK' : 'Slabă'}</b></div>
      <div class="card"><span class="small muted">Legătură</span><b>${z.online === false ? 'Offline' : 'Online'}</b></div>
    </div>
    <p class="small muted" style="text-align:center">Modificările se trimit după ce te oprești din apăsat.</p>
  </section>`;
}

function viewSettings() {
  return `<section class="screen">
    <h1 class="title" style="font-size:26px">Setări</h1>
    <div class="card">
      <h2 class="label" style="margin-bottom:6px">Scenarii rapide</h2>
      ${scenes().map((s, i) => `<div class="setrow"><span style="font-weight:600">${esc(s.label)}</span>
        <div class="mini"><button data-act="sc" data-i="${i}" data-d="-0.5" aria-label="Scade">−</button><b>${fmt(s.t)}°</b><button data-act="sc" data-i="${i}" data-d="0.5" aria-label="Crește">+</button></div></div>`).join('')}
      <button class="ghost" data-act="scReset" style="width:100%;margin-top:10px">Valorile inițiale</button>
    </div>
    <div class="card" style="display:flex;flex-direction:column;gap:10px">
      <h2 class="label">Cont Salus</h2>
      <p>${esc(salus.currentEmail() || '')}</p>
      <button class="ghost" data-act="logout">Ieși din cont</button>
    </div>
    <p class="small muted" style="text-align:center">Geovila Termo ${APP_VERSION} · conexiune neoficială la cloud-ul Salus</p>
  </section>`;
}

function viewNav() {
  if (!['home', 'settings', 'zone'].includes(state.view)) return '';
  return `<nav>
    <button class="${state.view !== 'settings' ? 'active' : ''}" data-act="home">${ICON.home}Acasă</button>
    <button class="${state.view === 'settings' ? 'active' : ''}" data-act="settings">${ICON.gear}Setări</button>
  </nav>`;
}

function viewModal() {
  if (!state.modal) return '';
  const s = scenes()[state.modal.i];
  return `<div class="modal" data-act="closeModal"><div class="card" data-stop>
    <h2 class="title" style="font-size:20px">${esc(s.label)}?</h2>
    <p class="muted">Toate cele ${state.zones.length} zone vor fi setate la <b style="color:${esc(s.color)}">${fmt(s.t)}°</b>.</p>
    <button class="primary" data-act="sceneGo" data-i="${state.modal.i}">Da, aplică</button>
    <button class="ghost" data-act="closeModal">Renunță</button>
  </div></div>`;
}

function render() {
  let html = '';
  if (state.view === 'loading') html = '<section class="screen login"><p class="muted">Se pornește…</p></section>';
  else if (state.view === 'login') html = viewLogin();
  else if (state.view === 'zone' && state.zones[state.selected]) html = viewZone();
  else if (state.view === 'settings') html = viewSettings();
  else html = viewHome();
  $app.innerHTML = html + viewNav() + viewModal();
}

// ---------- events ----------
let stepTimer;
$app.addEventListener('click', (ev) => {
  if (ev.target.closest('[data-stop]') && !ev.target.closest('[data-act]:not(.modal)')) return;
  const el = ev.target.closest('[data-act]');
  if (!el) return;
  const act = el.dataset.act;
  if (act === 'refresh') refresh();
  else if (act === 'home') { state.view = 'home'; render(); }
  else if (act === 'settings') { state.view = 'settings'; render(); }
  else if (act === 'zone') { state.selected = Number(el.dataset.i); state.view = 'zone'; render(); }
  else if (act === 'scene') { state.modal = { i: Number(el.dataset.i) }; render(); }
  else if (act === 'sceneGo') applyScene(scenes()[Number(el.dataset.i)]);
  else if (act === 'closeModal') { state.modal = null; render(); }
  else if (act === 'step') {
    const z = state.zones[state.selected];
    const cur = zoneView(z).setpoint ?? 12;
    const next = Math.min(30, Math.max(5, cur + Number(el.dataset.d)));
    state.pending[z.code] = { target: next, since: Date.now(), local: true };
    render();
    clearTimeout(stepTimer);
    stepTimer = setTimeout(() => setZone(z, next), 1200);
  } else if (act === 'sc') {
    const list = scenes().map((s) => ({ ...s }));
    const s = list[Number(el.dataset.i)];
    s.t = Math.min(30, Math.max(5, s.t + Number(el.dataset.d)));
    store.set('scenes', list); render();
  } else if (act === 'scReset') { store.set('scenes', DEFAULT_SCENES); render(); }
  else if (act === 'logout') {
    salus.logout(); state.zones = []; state.live = {}; state.view = 'login'; state.error = ''; render();
  }
});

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
  } catch (e) {
    state.loading = false;
    state.error = e.message || 'Logarea a eșuat.';
    render();
  }
});

document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible' && state.view !== 'login' && state.view !== 'loading') { refresh({ quiet: true }); loadWeather(); }
});

// ---------- start ----------
(async function start() {
  render();
  state.zones = store.get('zones', []);
  try {
    await salus.idToken();
    state.view = 'home';
    await refresh();
    schedulePoll(30000);
  } catch {
    state.view = 'login';
    render();
  }
  loadWeather();
})();
