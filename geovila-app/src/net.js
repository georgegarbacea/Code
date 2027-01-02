// Climate → Diagnostic rețea: how every gateway reaches the internet (Wi-Fi) and how every thermostat reaches its gateway (ZigBee).
// Only reading. Nothing is sent to a gateway, a thermostat or the repeater; adding a device is done in the Salus app, and this page shows whether it worked.
import * as salus from './salus.js';

const DAY = 86400e3, WEEK = 7 * DAY, OK = '#7BC67E', MID = '#F2D16B', WEAK = '#FF9F5A', BAD = '#FF6B6B', OFF = '#7E8CA6';
const N = { zone: '', at: 0, look: [], busy: false, error: '', hist: null, herr: '', pt: '', text: null, seek: null, more: false };
let app, timer = 0, run = 0;
export function init(a) {
  app = a; const k = app.store.get('net', null); if (k && Array.isArray(k.look)) { N.at = k.at || 0; N.look = k.look; N.hist = k.hist || null; }
  document.addEventListener('visibilitychange', () => { if (!document.hidden && N.seek && app.state.view === 'net') peek(); });   // back from the Salus app
}
export function reset() { clearTimeout(timer); run++; Object.assign(N, { zone: '', at: 0, look: [], busy: false, hist: null, error: '', herr: '', text: null, seek: null }); app.store.set('net', null); }
const keep = () => app.store.set('net', { at: N.at, look: N.look, hist: N.hist });

// ---------- reading ----------
export async function load(force) {
  if (N.busy || !force && Date.now() - N.at < 60000) return;
  N.busy = true; N.error = ''; draw(); const mine = run;
  try { const r = await salus.network(); if (mine !== run) return; if (r.look.length) { N.look = r.look.map((g) => (g.known ? g : { ...g, devices: N.look.find((o) => o.code === g.code)?.devices || [] })); N.at = r.at * 1000; N.text = r.text; } else N.error = 'Salus nu a trimis niciun gateway.'; }
  catch (e) { if (mine !== run) return; N.error = e.message === 'NOT_LOGGED_IN' ? 'Conectează-te din nou la Salus.' : 'Nu am putut citi de la Salus. Încearcă din nou peste un minut.'; }
  N.busy = false; keep(); draw(); history(mine);
}
async function history(mine) {
  try { const r = await salus.serviceNetwork(Date.now() - WEEK); if (mine !== run) return; N.hist = { since: r.since || 0, rows: r.rows || [] }; N.herr = ''; keep(); }
  catch (e) { if (mine !== run) return; N.herr = e.status === 404 ? 'Serverul încă nu notează rețeaua.' : e.message === 'NOT_LOGGED_IN' ? '' : 'Serverul de istoric nu răspunde acum.'; }
  draw();
}
const draw = () => { if (['net', 'heat'].includes(app.state.view)) app.render(); };
export function opened() { load(); }
export const old = () => Date.now() - N.at > 30 * 60000;

// ---------- what the numbers mean ----------
// [word, colour, how bad]. The limits are the usual ones for 2.4 GHz radio, for orientation.
const wifiOf = (g) => (g.on === false ? ['fără legătură', BAD, 9] : !g.wifi ? ['necunoscut', OFF, 0] : g.wifi[0] >= -67 ? ['bun', OK, 0] : g.wifi[0] >= -77 ? ['mediu', MID, 1] : ['slab', WEAK, 3]);
const thermo = (g) => g.devices.find((d) => /^IT|therm/i.test(d.model)) || g.devices[0] || null;
const fresh = (x) => !!x && Date.now() - x[1] < DAY;
function zigOf(g) {
  const d = thermo(g);
  if (!d) return [g.known ? 'niciun termostat' : 'nu știm', OFF, 0];
  if (g.on === false) return ['nu știm', OFF, 0];
  if (d.on === false) return ['fără legătură', BAD, 8];
  if (!fresh(d.rssi)) return ['răspunde', OFF, 0];
  return d.rssi[0] >= -70 ? ['bun', OK, 0] : d.rssi[0] >= -79 ? ['mediu', MID, 1] : ['slab', WEAK, 2];
}
const zoneOf = (g) => app.state.zones.find((z) => g.devices.some((d) => d.code === z.code));
const label = (g) => zoneOf(g)?.label || thermo(g)?.name || g.name.replace(/_GT$/, '').replace(/_/g, ' ') || 'Gateway';
const extras = (g) => { const t = thermo(g); return g.devices.filter((d) => d !== t); };
const order = (g) => { const i = app.state.zones.findIndex((z) => g.devices.some((d) => d.code === z.code)); return i < 0 ? 99 : i; };
const list = () => [...N.look].sort((a, b) => order(a) - order(b));
const bad = (g) => Math.max(wifiOf(g)[2], zigOf(g)[2]) * 100 - (g.wifi ? g.wifi[0] : 0);
const chosen = () => N.look.find((g) => g.code === N.zone) || [...N.look].sort((a, b) => bad(b) - bad(a))[0];
const hour = (t) => new Date(t).toLocaleTimeString('ro-RO', { hour: '2-digit', minute: '2-digit' });
function when(t) {
  const d = new Date(t), n = new Date(), days = Math.round((new Date(n.getFullYear(), n.getMonth(), n.getDate()) - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / DAY);
  return days <= 0 ? `azi, ${hour(t)}` : days === 1 ? `ieri, ${hour(t)}` : days < 7 ? `${d.toLocaleDateString('ro-RO', { weekday: 'long' })}, ${hour(t)}` : d.toLocaleDateString('ro-RO', { day: 'numeric', month: 'short', year: 'numeric' });
}
const dbm = (v) => `${v < 0 ? '−' : ''}${Math.abs(v)}\u00a0dBm`;
const long = (ms) => { const m = Math.max(1, Math.round(ms / 60000)); return m < 60 ? `${m} min` : m < 2880 ? `${Math.floor(m / 60)} h${m % 60 ? ` ${m % 60} min` : ''}` : `${Math.round(m / 1440)} zile`; };
const names = (gs) => gs.map(label).join(', ').replace(/, ([^,]*)$/, ' și $1');

function verdict() {
  const gs = list(), gone = gs.filter((g) => g.on === false), lost = gs.filter((g) => g.on !== false && thermo(g)?.on === false), weak = gs.filter((g) => wifiOf(g)[2] === 3), zig = gs.filter((g) => zigOf(g)[2] === 2);
  const some = (x, one, many) => (x.length === 1 ? one : many);
  if (gone.length) return [BAD, `${some(gone, 'Un gateway nu răspunde', 'Gateway-uri fără legătură')}: ${names(gone)}`, 'Problema e la Wi-Fi, la internet sau la priza gateway-ului, nu la termostat.'];
  if (lost.length) return [BAD, `${some(lost, 'Un termostat nu răspunde', 'Termostate fără legătură')}: ${names(lost)}`, 'Gateway-ul merge, deci problema e la legătura ZigBee sau la bateriile termostatului.'];
  if (weak.length) return [WEAK, `Wi-Fi slab la ${weak.length === gs.length && gs.length > 1 ? `toate cele ${gs.length} gateway\u2011uri` : names(weak)}`, 'Răspund acum, dar se pot deconecta. În aplicația Deco, vezi de ce Deco e legat fiecare gateway și alege-l pe cel mai apropiat.'];
  if (zig.length) return [WEAK, `ZigBee slab la ${names(zig)}`, 'Termostatul răspunde, dar e la limită față de gateway. Aici ajută un amplificator între ele.'];
  return [OK, 'Rețeaua e în regulă', gs.some((g) => thermo(g) && !fresh(thermo(g).rssi)) ? 'Toate răspund. Salus nu a măsurat de curând semnalul ZigBee.' : 'Toate gateway-urile și termostatele răspund.'];
}

// ---------- drawing ----------
const mark = (c) => `<i class="nd-mark" style="color:${c}">${c === OK ? '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12.5l4.500 4.500L19 7.500"/></svg>' : '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><path d="M12 6v7.500M12 17.500h.01"/></svg>'}</i>`;
function map() {
  const gs = list(), sel = chosen(), H = 74, T = 58, e = app.esc, box = (x, y, w, h, on, c) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="11" fill="${on ? '#2C3D5F' : '#22304B'}" stroke="${c}"/>`;
  const t = (x, y, s, o = '') => `<text x="${x}" y="${y}" text-anchor="middle" ${o}>${s}</text>`, big = 'class="nd-b"', small = 'class="nd-s"';
  const wire = (x1, x2, y, c, w) => `<path d="M${x1} ${y}H${x2}" stroke="${c}" stroke-width="3" ${w >= 8 ? 'stroke-dasharray="2 7" stroke-linecap="round"' : w > 1 ? 'stroke-dasharray="9 6"' : ''}/>`;
  let s = box(4, 4, 112, 34, false, '#44567A') + t(60, 26, 'Deco · Wi-Fi', big) + `<path d="M18 38V${T + (gs.length - 1) * H + 23}" stroke="#44567A" stroke-width="3" fill="none"/>`;
  gs.forEach((g, i) => {
    const y = T + i * H, m = y + 23, a = wifiOf(g), b = zigOf(g), d = thermo(g), on = g === sel, edge = on ? '#8FB4F0' : '#44567A', x = extras(g).length;
    s += `<g data-act="n:zone" data-c="${e(g.code)}"><rect x="0" y="${y - 12}" width="340" height="${H - 2}" fill="transparent"/>${wire(18, 96, m, a[1], a[2])}${t(58, m - 8, g.on !== false && g.wifi ? dbm(g.wifi[0]) : '', big)}${t(58, m + 17, a[0], small)}`
      + box(96, y, 70, 46, on, edge) + t(131, y + 20, 'Gateway', big) + t(131, y + 36, x ? `+${x} ${x === 1 ? 'aparat' : 'aparate'}` : 'WZ600', small)
      + wire(166, 246, m, b[1], b[2]) + t(206, m - 8, d && d.rssi && fresh(d.rssi) && d.on !== false && g.on !== false ? dbm(d.rssi[0]) : '', big) + t(206, m + 17, b[0], small)
      + box(246, y, 90, 46, on, edge) + t(291, y + 20, e(label(g)), big) + t(291, y + 36, 'termostat', small) + '</g>';
  });
  return `<div class="card soft nd-map"><svg viewBox="0 0 340 ${T + (gs.length - 1) * H + 62}" role="img" aria-label="Harta rețelei">${s}</svg>
    <div class="nd-leg"><span><i style="background:${OK}"></i>bun</span><span><i style="background:${MID}"></i>mediu</span><span><i style="background:${WEAK}"></i>slab</span><span><i style="background:${BAD}"></i>fără legătură</span><span><i style="background:${OFF}"></i>nemăsurat azi</span></div></div>`;
}
function outages(g) {
  const d = thermo(g), rows = (N.hist?.rows || []).filter((r) => d && r.code === d.code), out = [], cut = { g: 'Wi-Fi sau internet', t: 'ZigBee sau baterii', o: '' };
  for (const k of ['g', 't', 'o']) {
    let from = null;
    for (const r of rows.filter((x) => x.kind === k).sort((a, b) => a.ts - b.ts)) { if (!r.v) from = from ?? r.ts; else if (from != null) { out.push({ k, from, to: r.ts }); from = null; } }
    if (from != null) out.push({ k, from, to: 0 });
  }
  const main = out.filter((x) => x.k === 'g'), mine = out.filter((x) => x.k !== 't' || !main.some((m) => x.from >= m.from - 6e5 && x.from <= (m.to || Infinity) + 6e5));   // silent because its gateway was: said once
  const ev = mine.map((x) => ({ t: x.from, a: x.to ? `Deconectat ${long(x.to - x.from)}` : 'Deconectat și acum', b: cut[x.k] })), near = (t) => main.some((m) => t >= m.from - 6e5 && t <= (m.to || Infinity) + 6e5);
  const drops = new Map(rows.filter((r) => r.kind === 'd').map((r) => [r.ts, r.v])); if (g.drop && Date.now() - g.drop[1] < WEEK) drops.set(g.drop[1], g.drop[0]);
  for (const [t] of drops) if (!near(t)) ev.push({ t, a: 'Întrerupere scurtă', b: 'legătura gateway-ului cu internetul' });
  return ev.sort((a, b) => b.t - a.t);
}
function chart(g) {
  const d = thermo(g), now = Date.now(), from = now - WEEK, rows = (N.hist?.rows || []).filter((r) => d && r.code === d.code && r.ts >= from);
  const get = (k, last) => { const m = new Map(rows.filter((r) => r.kind === k).map((r) => [r.ts, r.v])); if (last && last[1] >= from) m.set(last[1], last[0]); return [...m].sort((a, b) => a[0] - b[0]); };
  const S = [['Wi-Fi', '#5AB0FF', get('w', g.wifi)], ['ZigBee', '#F59A45', get('z', d?.rssi)]], n = S[0][2].length + S[1][2].length;
  if (n < 3) return '';
  const X = (t) => 36 + (t - from) / WEEK * 294, Y = (v) => 10 + (-45 - Math.max(-100, Math.min(-45, v))) / 55 * 100, pt = N.pt.split('|');
  const body = S.map(([name, c, p]) => `<path d="${p.map(([t, v], i) => `${i ? 'L' : 'M'}${X(t).toFixed(1)} ${Y(v).toFixed(1)}`).join('')}" fill="none" stroke="${c}" stroke-width="2" stroke-linejoin="round"/>${p.slice(-60).map(([t, v]) => `<circle cx="${X(t).toFixed(1)}" cy="${Y(v).toFixed(1)}" r="${pt[0] === name && Number(pt[1]) === t ? 6 : 4}" fill="${c}" stroke="#1A2437" stroke-width="2"/><circle cx="${X(t).toFixed(1)}" cy="${Y(v).toFixed(1)}" r="15" fill="transparent" data-act="n:pt" data-k="${name}|${t}|${v}"/>`).join('')}`).join('');
  return `<div class="nd-ch"><p class="small muted">Semnal, ultimele 7 zile (dBm). Mai sus e mai bine.</p><svg viewBox="0 0 340 132" role="img" aria-label="Semnalul în ultimele 7 zile">${[-50, -70, -90].map((v) => `<path d="M36 ${Y(v)}H330" stroke="#2B3852"/><text x="30" y="${Y(v) + 4}" text-anchor="end" class="nd-s">−${-v}</text>`).join('')}${body}<text x="36" y="128" class="nd-s">acum 7 zile</text><text x="330" y="128" text-anchor="end" class="nd-s">acum</text></svg>
    <div class="nd-leg">${S.map(([name, c]) => `<span><i style="background:${c}"></i>${name}</span>`).join('')}<span>${pt[2] ? `<b>${pt[0]} ${dbm(Number(pt[2]))}</b>${when(Number(pt[1]))}` : 'Apasă pe un punct pentru valoare.'}</span></div></div>`;
}
function detail() {
  const g = chosen(), d = thermo(g), a = wifiOf(g), b = zigOf(g), e = app.esc, ev = outages(g), shown = N.more ? ev : ev.slice(0, 4), c = chart(g);
  const tile = (name, w, line) => `<div><b><i style="background:${w[1]}"></i>${name} ${w[0]}</b><em>${line}</em></div>`;
  const zig = !d ? 'Salus nu arată un termostat aici.' : d.rssi ? `${fresh(d.rssi) ? '' : 'ultima măsurătoare: '}${dbm(d.rssi[0])}, ${when(d.rssi[1])}` : 'Salus nu a măsurat semnalul.';
  return `<div class="card soft nd-col"><div class="row between"><h3 class="h">${e(label(g))}</h3><span class="small muted">${d && d.heard ? `ultima veste ${when(d.heard)}` : ''}</span></div>
    <div class="nd-two">${tile('Wi-Fi', a, g.wifi ? `${dbm(g.wifi[0])}, ${when(g.wifi[1])}` : 'Salus nu spune cât e semnalul.')}${tile('ZigBee', b, zig)}</div>
    <p class="small muted">${[g.channel ? `Canal ZigBee ${g.channel}` : '', d && d.battery != null ? `baterii ${d.battery >= 2 ? 'bune' : 'slabe'}` : '', d && d.lqi && fresh(d.rssi) ? `calitate ${d.lqi[0]} din 255` : ''].filter(Boolean).join(' · ')}</p>
    ${extras(g).map((x) => `<p class="small"><b>${e(x.name || x.model)}</b> · ${e(x.model)} · ${x.on === false ? 'fără legătură' : 'conectat'}</p>`).join('')}
    ${c}<div class="nd-evs"><p class="small muted">Deconectări, ultimele 7 zile</p>${shown.map((x) => `<div class="nd-ev"><div><b>${x.a}</b>${x.b ? `<em>${x.b}</em>` : ''}</div><span>${when(x.t)}</span></div>`).join('') || `<p class="small">${N.hist && !N.herr ? 'Niciuna notată.' : 'Nu știm încă.'}</p>`}${ev.length > 4 ? `<button class="nd-more" data-act="n:more">${N.more ? 'Arată mai puține' : `Arată toate (${ev.length})`}</button>` : ''}
    ${N.herr ? `<p class="small muted">${e(N.herr)}</p>` : N.hist && N.hist.since > Date.now() - WEEK ? `<p class="small muted">Semnalul e notat din ${when(N.hist.since)}.</p>` : ''}</div></div>`;
}

// ---------- the repeater ----------
const REP = /^(RE\d|SPE?600|SR600)/i;
function repeater() {
  const g = chosen(), e = app.esc, k = N.seek, all = list().flatMap((x) => extras(x).map((d) => [x, d])), have = all.filter(([, d]) => REP.test(d.model)), p = k && k.now, more = (x, n) => (x === 1 ? '1 aparat' : `${x} ${n}`);
  const isOpen = p && p.open && p.open[0] > 0, line = (c, t) => `<p class="nd-live"><i style="background:${c}"></i>${t}</p>`;
  const live = !k ? '' : `<div class="nd-seek">${k.found ? line(OK, `<b>L-am găsit: ${e(k.found)}.</b>`) : k.joined ? line(OK, '<b>Un aparat nou s-a legat la gateway.</b> Salus încă nu îl arată în cont; termină adăugarea în aplicația Salus.') : line(isOpen ? OK : OFF, isOpen ? '<b>Rețeaua e deschisă.</b> Acum bagă amplificatorul în priză sau ține-i apăsat butonul, circa 3 secunde.' : 'Rețeaua ZigBee e închisă. Pornește căutarea în aplicația Salus.')}
    ${p ? line(OFF, `Aparate legate la gateway: ${p.joined == null ? 'necunoscut' : more(p.joined, 'aparate')}`) : ''}${p && p.open && !isOpen ? line(OFF, `Ultima căutare s-a încheiat ${when(p.open[1])}`) : ''}${k.error ? line(WEAK, e(k.error)) : ''}</div>`;
  return `<div class="card soft nd-col"><div class="row between"><h3 class="h">Amplificator</h3><span class="small muted">${have.length ? 'legat' : 'nu apare în cont'}</span></div>
    ${have.map(([x, d]) => `<p>${e(d.model)} la ${e(label(x))}, ${d.on === false ? 'fără legătură' : 'conectat'}.</p>`).join('')}
    ${have.length && !k ? '' : `<ol class="s-steps"><li>Du-l la 1–2 m de gateway-ul de la ${e(label(g))} și lasă-l scos din priză. Îl muți la locul lui după ce e legat.</li><li>În aplicația Salus, intră la gateway-ul „${e(g.name)}” și pornește căutarea de aparate.</li><li>Cât caută, bagă amplificatorul în priză. Roșu aprins continuu înseamnă că e legat.</li><li>Dacă tot clipește, ține-i apăsat butonul circa 3 secunde. La cutia albă, butonul e probabil în spatele găurii de pe față: apasă cu o scobitoare, nu cu metal.</li></ol>`}
    ${live}<button class="ghost wide" data-act="n:seek">${k ? 'Oprește urmărirea' : `Urmărește gateway-ul de la ${e(label(g))}`}</button>
    <p class="small muted">GeoVila doar se uită. Căutarea se pornește din aplicația Salus. Nu apăsa resetare la gateway sau la termostat.</p></div>`;
}
function seek() {
  clearTimeout(timer);
  if (N.seek) { N.seek = null; return draw(); }
  const g = chosen(); N.seek = { code: g.code, had: g.devices.map((d) => d.code), base: g.joined, until: Date.now() + 10 * 60000, now: null, busy: false }; draw(); peek();
}
async function peek() {
  const k = N.seek; clearTimeout(timer); if (!k || k.busy) return;
  const g = N.look.find((x) => x.code === k.code); if (!g || app.state.view !== 'net' || document.hidden) { if (k && app.state.view !== 'net') N.seek = null; return; }
  k.busy = true;
  try {
    const r = await salus.networkPeek(g); if (N.seek !== k) return;
    k.now = r; k.error = ''; if (k.base == null) k.base = r.joined;
    k.joined = r.joined != null && k.base != null && r.joined > k.base;
    const x = (r.devices || []).find((d) => !k.had.includes(d.code)); if (x) { const first = !k.found; k.found = `${x.model}${x.name && x.name !== x.model ? ` „${x.name}”` : ''}`; if (first) { app.vibrate(30); load(true); } }
  } catch (e) { if (N.seek !== k) return; k.error = e.message === 'NOT_LOGGED_IN' ? 'Conectează-te din nou la Salus.' : 'Salus nu a răspuns acum; încerc din nou.'; }
  k.busy = false;
  if (Date.now() > k.until) { N.seek = null; app.toast('Am oprit urmărirea după 10 minute.'); } else timer = setTimeout(peek, 5000);
  draw();
}

// ---------- page, and its card in Climate ----------
export function view() {
  const head = app.head('Diagnostic rețea', `<button class="iconbtn soft" data-act="n:read" aria-label="Citește din nou">${app.refreshIcon(N.busy)}</button>`);
  if (!N.look.length) return `<section class="screen">${head}<div class="card soft"><p>${N.error ? app.esc(N.error) : 'Citesc rețeaua de la Salus…'}</p></div></section>`;
  const v = verdict();
  return `<section class="screen">${head}<div class="card soft nd-sum">${mark(v[0])}<div><b>${app.esc(v[1])}</b><span>${app.esc(v[2])}</span></div></div>
    ${N.error ? `<p class="zlost">${app.esc(N.error)} Arăt ce știam la ${when(N.at)}.</p>` : ''}${map()}${detail()}${repeater()}
    <p class="small muted">Citit ${when(N.at)}. Salus nu măsoară semnalul continuu, așa că fiecare valoare are ora ei. Pragurile sunt orientative.</p>
    ${N.text ? '<button class="ghost wide" data-act="n:share">Trimite raportul complet</button>' : ''}</section>`;
}
export function card() {
  const v = N.look.length ? verdict() : [OFF, 'Diagnostic rețea', 'Semnalul Wi-Fi și ZigBee, pe fiecare zonă.'];
  return `<button class="card soft nd-sum nd-go" data-act="net">${N.look.length ? mark(v[0]) : ''}<div><b>Diagnostic rețea</b><span>${N.look.length ? app.esc(v[1]) : v[2]}</span></div>${app.chevron}</button>`;
}
export function click(act, el) {
  if (!act.startsWith('n:')) return false;
  if (act === 'n:read') { app.vibrate(6); load(true); }
  else if (act === 'n:zone') { if (N.zone !== el.dataset.c) { N.zone = el.dataset.c; N.pt = ''; N.more = false; if (N.seek) { clearTimeout(timer); N.seek = null; } } app.vibrate(6); app.render(); }
  else if (act === 'n:pt') { N.pt = el.dataset.k; app.vibrate(4); app.render(); }
  else if (act === 'n:more') { N.more = !N.more; app.render(); }
  else if (act === 'n:seek') { app.vibrate(8); seek(); }
  else if (act === 'n:share') app.share({ name: 'GeoVila-raport-retea.json', text: N.text() }).catch((e) => app.toast(`Nu am putut trimite: ${e.message || e}`));
  return true;
}
