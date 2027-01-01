// Guesthouse logic without any I/O: dates, overlaps, calendars (iCal), what the heating should do.
export const TZ = 'Europe/Bucharest';
const DAY = 86400000;

export const DEFAULTS = {
  checkin: '15:00', checkout: '11:00',
  auto: false, comfort: 21, eco: 12, preheatH: 8, common: [],
  guestHeat: true, guestMin: 16,
  wifiName: '', wifiPass: '', phone: '', map: '', lightsUrl: 'https://github.com/georgegarbacea/Code/raw/HEAD/download/GeoVila-Light-Studio-Android.apk',
  arrivalRo: '', arrivalEn: '', rulesRo: '', rulesEn: '', tipsRo: '', tipsEn: '',
  siteRequests: false,
};
export const SOURCES = ['direct', 'booking', 'airbnb', 'site', 'altul'];
export const TYPES = ['stay', 'personal', 'block'];

// ---------- dates ----------
const fmtParts = new Intl.DateTimeFormat('en-US', { timeZone: TZ, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' });
function wall(ts) { const o = {}; for (const p of fmtParts.formatToParts(ts)) o[p.type] = p.value; return o; }
function offset(ts) { const w = wall(ts); return Date.UTC(w.year, w.month - 1, w.day, w.hour, w.minute, w.second) - Math.floor(ts / 1000) * 1000; }
// '2027-01-15' + '15:00' in Moieciu -> ms UTC
export function localToUtc(date, time) {
  const guess = Date.parse(`${date}T${time}:00Z`);
  return guess - offset(guess - offset(guess));
}
export function localDate(ts) { const w = wall(ts); return `${w.year}-${w.month}-${w.day}`; }
export function addDays(date, n) { return new Date(Date.parse(date + 'T00:00:00Z') + n * DAY).toISOString().slice(0, 10); }
export function nights(a, b) { return Math.round((Date.parse(b) - Date.parse(a)) / DAY); }
export const isDate = (s) => typeof s === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(s) && !Number.isNaN(Date.parse(s)) && new Date(s).toISOString().slice(0, 10) === s;
export const isTime = (s) => typeof s === 'string' && /^([01]\d|2[0-3]):[0-5]\d$/.test(s);

export const arriveAt = (b, set) => localToUtc(b.start, b.checkin || set.checkin);
export const leaveAt = (b, set) => localToUtc(b.end, b.checkout || set.checkout);

// ---------- overlaps ----------
// The whole villa overlaps every room that belongs to it.
export function sharesUnit(a, b, units) {
  if (a === b) return true;
  if (a !== 'villa' && b !== 'villa') return false;
  const room = units.find((u) => u.id === (a === 'villa' ? b : a));
  return !!(room && room.inVilla);
}
export const active = (b) => b.status === 'confirmed';
export function overlaps(a, b, units) { return a.start < b.end && b.start < a.end && sharesUnit(a.unit, b.unit, units); }
export function conflictsOf(b, all, units) { return all.filter((x) => x.id !== b.id && active(x) && overlaps(b, x, units)); }

// A calendar that imports ours sends our own dates back as "not available". Those copies are hidden:
// a block that is wholly covered by real bookings says nothing new.
export function visible(all, units) {
  return all.filter((b) => {
    if (!active(b) || b.type !== 'block' || !b.uid) return true;
    for (let d = b.start; d < b.end; d = addDays(d, 1)) {
      if (!all.some((x) => x.id !== b.id && active(x) && !(x.type === 'block' && x.uid) && x.start <= d && d < x.end && sharesUnit(b.unit, x.unit, units))) return true;
    }
    return false;
  });
}

// Busy periods of a unit, merged: [{ start, end }]
export function busy(unit, all, units, { skip, from } = {}) {
  const list = visible(all, units).filter((b) => active(b) && sharesUnit(unit, b.unit, units) && !(skip && b.uid && b.source === skip) && !(from && b.end <= from))
    .map((b) => ({ start: b.start, end: b.end })).sort((a, b) => (a.start < b.start ? -1 : a.start > b.start ? 1 : 0));
  const out = [];
  for (const p of list) {
    const last = out[out.length - 1];
    if (last && p.start <= last.end) { if (p.end > last.end) last.end = p.end; } else out.push({ ...p });
  }
  return out;
}

// ---------- iCal ----------
export function parseIcs(text, source) {
  if (!/BEGIN:VCALENDAR/i.test(text || '')) throw new Error('Linkul nu duce la un calendar iCal.');
  const lines = text.replace(/\r\n?/g, '\n').replace(/\n[ \t]/g, '').split('\n');
  const out = [];
  let ev = null;
  for (const line of lines) {
    if (/^BEGIN:VEVENT/i.test(line)) { ev = {}; continue; }
    if (/^END:VEVENT/i.test(line)) {
      if (ev && isDate(ev.start)) {
        if (!isDate(ev.end) || ev.end <= ev.start) ev.end = addDays(ev.start, 1);
        const s = ev.summary || '';
        // Booking.com names every reservation "CLOSED - Not available"; elsewhere that text means a closed period.
        const block = source !== 'booking' && /not available|unavailable|blocked|closed|indisponibil|blocat/i.test(s);
        const generic = !s || /^(reserved|booked|busy|rezervat|ocupat)$/i.test(s.trim()) || /not available|unavailable|blocked|closed/i.test(s);
        if (!/^CANCELLED$/i.test(ev.status || '')) out.push({ uid: ev.uid || `${ev.start}_${ev.end}`, start: ev.start, end: ev.end, type: block ? 'block' : 'stay', name: generic ? '' : s.trim().slice(0, 80) });
      }
      ev = null; continue;
    }
    if (!ev) continue;
    const m = /^([A-Z-]+)((?:;[^:]*)?):(.*)$/i.exec(line);
    if (!m) continue;
    const key = m[1].toUpperCase(), val = m[3].trim();
    const day = () => {
      const d = /^(\d{4})(\d{2})(\d{2})(?:T(\d{2})(\d{2})(\d{2})(Z)?)?$/.exec(val);
      if (!d) return null;
      if (d[7]) return localDate(Date.UTC(d[1], d[2] - 1, d[3], d[4], d[5], d[6]));
      return `${d[1]}-${d[2]}-${d[3]}`;
    };
    if (key === 'DTSTART') ev.start = day();
    else if (key === 'DTEND') ev.end = day();
    else if (key === 'UID') ev.uid = val.slice(0, 200);
    else if (key === 'STATUS') ev.status = val;
    else if (key === 'SUMMARY') ev.summary = val.replace(/\\([,;\\])/g, '$1').replace(/\\n/gi, ' ');
  }
  return out;
}
// Only "taken", never names.
export function buildIcs(unitName, periods, now = Date.now()) {
  const stamp = new Date(now).toISOString().replace(/[-:]|\.\d{3}/g, '');
  const d = (s) => s.replace(/-/g, '');
  const ev = periods.map((p) => ['BEGIN:VEVENT', `UID:${p.start}-${p.end}@geovila`, `DTSTAMP:${stamp}`, `DTSTART;VALUE=DATE:${d(p.start)}`, `DTEND;VALUE=DATE:${d(p.end)}`, 'SUMMARY:Ocupat', 'END:VEVENT'].join('\r\n'));
  return ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//GeoVila//Calendar//RO', 'CALSCALE:GREGORIAN', `X-WR-CALNAME:GeoVila ${String(unitName).replace(/[\r\n,;\\]/g, ' ')}`, ...ev, 'END:VCALENDAR', ''].join('\r\n');
}

// ---------- heating ----------
export function zonesOf(b, units, set) {
  const u = units.find((x) => x.id === b.unit);
  if (!u) return [];
  const z = new Set(u.zones);
  if (b.unit !== 'villa' && u.inVilla) for (const c of set.common || []) z.add(c);
  return [...z];
}
// Which zones should be warm at `now`: { code: booking }
export function warmZones(now, all, units, set) {
  const out = {};
  for (const b of visible(all, units)) {
    if (!active(b) || b.type === 'block') continue;
    if (now < arriveAt(b, set) - set.preheatH * 3600000 || now >= leaveAt(b, set)) continue;
    for (const c of zonesOf(b, units, set)) if (!out[c] || b.start < out[c].start) out[c] = b;
  }
  return out;
}
