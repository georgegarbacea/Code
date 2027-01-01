import assert from 'node:assert/strict';
import { make } from './fake.mjs';
import { localToUtc } from '../src/house.js';
let now = localToUtc('2027-01-04', '09:00'); Date.now = () => now;
const w = make(), { call } = w, H = 3600000;
const run = async (ms = 5 * 60000) => { now += ms; w.sent = []; await w.rec.run(); assert.equal(w.rec.get('last_error'), ''); return w.sent; };
const until = async (d, hm) => { const t = localToUtc(d, hm); const all = []; while (now < t) { all.push(...await run(Math.min(5 * 60000, t - now))); } return all; };

// only the owner
assert.equal((await call('/house', null, { auth: '' })).status, 401);
assert.equal((await call('/register', { refresh_token: 'r' })).status, 200);
assert.equal((await call('/house', null, { auth: 'altcineva' })).status, 403);
assert.equal((await call('/house/booking', { unit: 'villa' }, { auth: 'altcineva' })).status, 403);

let h = (await call('/house')).d;
assert.deepEqual(h.units.map((u) => [u.id, u.zones.length]), [['villa', 4]]); assert.equal(h.settings.auto, false);
h = (await call('/house/unit', { name: 'Camera 1', zones: ['E1'], cap: 2, price: 250 })).d.house;
h = (await call('/house/unit', { name: 'Casa mică', zones: ['C1'], inVilla: false })).d.house;
const r1 = h.units.find((u) => u.name === 'Camera 1'), cm = h.units.find((u) => u.name === 'Casa mică');
assert.equal((await call('/house/unit', { name: '' })).status, 400);
assert.equal((await call('/house/unit/delete', { id: 'villa' })).status, 400);
h = (await call('/house/settings', { common: ['P1'], wifiName: 'GeoVila', wifiPass: '<b>a"b</b>', comfort: 26, rulesRo: 'Liniște după 22' })).d.house;
assert.equal(h.settings.comfort, 23.5, 'never above the ceiling'); await call('/house/settings', { comfort: 21 });
assert.equal((await call('/house/settings', { map: 'javascript:alert(1)' })).status, 400);

// bookings and double bookings
const a = (await call('/house/booking', { unit: r1.id, start: '2027-01-08', end: '2027-01-10', name: 'Ana', guests: 2, price: 500, paid: 100 })).d; assert.ok(a.ok);
assert.equal((await call('/house/booking', { unit: 'villa', start: '2027-01-09', end: '2027-01-11' })).status, 409);
assert.equal((await call('/house/booking', { unit: cm.id, start: '2027-01-09', end: '2027-01-11', name: 'Dan' })).status, 200);
assert.equal((await call('/house/booking', { unit: r1.id, start: '2027-01-10', end: '2027-01-10' })).status, 400);
assert.equal((await call('/house/booking', { unit: 'nu', start: '2027-01-10', end: '2027-01-12' })).status, 400);
assert.equal((await call('/house/booking', { id: a.id, name: 'Ana Pop' })).status, 200, 'renaming does not clash with itself');
assert.equal((await call('/house/unit/delete', { id: r1.id })).status, 409);

// automation off: nothing is touched
assert.deepEqual(await until('2027-01-08', '06:50'), []);
await call('/house/settings', { auto: true });
assert.deepEqual(await run(), [], 'switching on does not cool an empty house');
// 8 h before check-in at 15:00: the room and the common floor, once
let s = await until('2027-01-08', '07:30'); assert.deepEqual(s.sort(), [['E1', 21], ['P1', 21]]);
assert.equal(w.z.M1.setp, 12);
// a change by hand stays
w.z.E1.setp = 19; assert.deepEqual(await until('2027-01-09', '06:00'), []); assert.equal(w.z.E1.setp, 19);
// the small house follows its own booking; the room cools only after check-out
s = await until('2027-01-10', '10:55'); assert.deepEqual(s, [['C1', 21]]);
s = await until('2027-01-10', '11:30'); assert.deepEqual(s.sort(), [['E1', 12], ['P1', 12]]);
// a thermostat that does not listen: repeated, then reported
w.deaf = true; await call('/house/booking', { unit: r1.id, start: '2027-01-12', end: '2027-01-13', name: 'Ion' }); s = await until('2027-01-12', '12:00');
assert.equal(s.filter((x) => x[0] === 'E1').length, 12); assert.ok((await call('/house')).d.alerts.some((x) => x.title.startsWith('Etaj 1 n-a luat'))); w.deaf = false;
// offline: waits for the signal
w.z.P1.online = 0; await call('/house/booking', { unit: 'villa', start: '2027-01-15', end: '2027-01-17', name: 'Grup' }); s = await until('2027-01-15', '09:00'); assert.ok(!s.some((x) => x[0] === 'P1')); assert.ok(s.some((x) => x[0] === 'M1' && x[1] === 21));
w.z.P1.online = 1; assert.deepEqual(await run(), [['P1', 21]]);

// calendars
const cal = (...e) => 'BEGIN:VCALENDAR\r\n' + e.map(([u, a1, b1, t]) => `BEGIN:VEVENT\r\nUID:${u}\r\nDTSTART;VALUE=DATE:${a1}\r\nDTEND;VALUE=DATE:${b1}\r\nSUMMARY:${t}\r\nEND:VEVENT\r\n`).join('') + 'END:VCALENDAR';
const AIR = 'https://www.airbnb.com/calendar/ical/1.ics', BK = 'https://ical.booking.com/v1/export?t=1';
w.feeds[AIR] = { body: cal(['a1', '20270201', '20270204', 'Reserved'], ['a2', '20270115', '20270117', 'Airbnb (Not available)']) };
w.feeds[BK] = { body: cal(['b1', '20270210', '20270212', 'CLOSED - Not available']) };
assert.equal((await call('/house/unit', { id: r1.id, name: 'Camera 1', zones: ['E1'], feeds: [{ source: 'airbnb', url: 'http://x' }] })).status, 400);
await call('/house/unit', { id: r1.id, name: 'Camera 1', zones: ['E1'], feeds: [{ source: 'airbnb', url: AIR }, { source: 'booking', url: BK }] });
h = (await call('/house/sync', {})).d.house;
const imp = (x) => h.bookings.filter((b) => b.uid && x(b));
assert.equal(imp((b) => b.source === 'airbnb' && b.type === 'stay').length, 1); assert.equal(imp((b) => b.source === 'booking')[0].type, 'stay');
assert.equal(imp((b) => b.type === 'block')[0].hidden, true, 'Airbnb sends the villa booking back as a block: hidden');
assert.ok(!h.alerts.some((x) => x.id.startsWith('conflict')));
const air = imp((b) => b.source === 'airbnb' && b.type === 'stay')[0];
await call('/house/booking', { id: air.id, name: 'Maria', phone: '0722' });
w.feeds[AIR].body = cal(['a1', '20270202', '20270205', 'Reserved']); h = (await call('/house/sync', {})).d.house;
let m = h.bookings.find((b) => b.id === air.id); assert.deepEqual([m.start, m.end, m.name], ['2027-02-02', '2027-02-05', 'Maria'], 'new dates, same guest');
w.feeds[AIR] = { body: '<html>eroare</html>' }; h = (await call('/house/sync', {})).d.house; assert.equal(h.bookings.find((b) => b.id === air.id).status, 'confirmed', 'a broken calendar cancels nothing'); assert.ok(h.alerts.some((x) => x.id.startsWith('feed:')));
w.feeds[AIR] = { body: cal() }; h = (await call('/house/sync', {})).d.house; assert.equal(h.bookings.find((b) => b.id === air.id).status, 'cancelled');
assert.equal((await call('/house/booking/delete', { id: air.id })).status, 400);
w.feeds[AIR] = { body: cal(['a9', '20270211', '20270213', 'Reserved']) }; h = (await call('/house/sync', {})).d.house; assert.ok(h.alerts.some((x) => x.id.startsWith('conflict')), 'Booking and Airbnb sold the same nights');
// what we send out: taken dates, no names, without the site's own bookings
const unit = h.units.find((u) => u.id === r1.id);
let ics = await call(`/ical/${unit.ical}.ics?fara=airbnb`, null, { auth: '' }); assert.equal(ics.status, 200); assert.ok(ics.d.includes('20270210') && ics.d.includes('20270115') && !/Grup|Maria/.test(ics.d)); assert.ok(!ics.d.includes('DTEND;VALUE=DATE:20270213'));
assert.ok((await call(`/ical/${unit.ical}.ics?fara=booking`, null, { auth: '' })).d.includes('DTEND;VALUE=DATE:20270213'));
assert.equal((await call('/ical/aaaaaaaaaaaaaaaaaaaaaa.ics', null, { auth: '' })).status, 404);

// the guests' page: before, during, after
const grup = h.bookings.find((b) => b.name === 'Grup'), dana = (await call('/house/booking', { unit: r1.id, start: '2027-01-20', end: '2027-01-22', name: 'Dana' })).d, g2 = dana.house.bookings.find((b) => b.id === dana.id);
const pg = await call(`/g/${g2.token}`, null, { auth: '' }); assert.equal(pg.status, 200); assert.ok(!pg.d.includes('Dana')); assert.match(pg.headers.get('Content-Security-Policy'), /nonce/);
let d = (await call(`/g/${g2.token}/data`, null, { auth: '' })).d; assert.equal(d.name, 'Dana'); assert.equal(d.wifi, null, 'no password before arrival'); assert.deepEqual(d.zones, []); assert.ok(!('price' in d) && !('notes' in d) && !('phone2' in d));
assert.equal((await call(`/g/${g2.token}/heat`, { zone: 'E1', target: 22 }, { auth: '' })).status, 403);
d = (await call(`/g/${grup.token}/data`, null, { auth: '' })).d; if (!d.here) { await until('2027-01-15', '13:30'); d = (await call(`/g/${grup.token}/data`, null, { auth: '' })).d; }
assert.equal(d.wifi.name, 'GeoVila'); assert.equal(d.zones.length, 4); assert.equal(d.zones[0].temp, 20);
w.sent = []; assert.equal((await call(`/g/${grup.token}/heat`, { zone: 'M1', target: 22.5 }, { auth: '' })).status, 200); assert.deepEqual(w.sent, [['M1', 22.5]]);
assert.equal((await call(`/g/${grup.token}/heat`, { zone: 'M1', target: 26 }, { auth: '' })).status, 400, 'guests cannot pass 23.5');
assert.equal((await call(`/g/${grup.token}/heat`, { zone: 'X', target: 20 }, { auth: '' })).status, 403);
let last; for (let i = 0; i < 9; i++) last = (await call(`/g/${grup.token}/heat`, { zone: 'M1', target: 20 }, { auth: '' })).status; assert.equal(last, 429);
await call('/house/settings', { guestHeat: false }); assert.deepEqual((await call(`/g/${grup.token}/data`, null, { auth: '' })).d.zones, []); await call('/house/settings', { guestHeat: true });
await until('2027-01-17', '11:05'); d = (await call(`/g/${grup.token}/data`, null, { auth: '' })).d; assert.equal(d.over, true); assert.equal(d.wifi, null);
await until('2027-01-18', '12:00'); assert.equal((await call(`/g/${grup.token}`, null, { auth: '' })).status, 404);
await call('/house/booking/link', { id: g2.id }); assert.equal((await call(`/g/${g2.token}/data`, null, { auth: '' })).status, 404, 'the old link stops');

// the web site
const q = { unit: r1.id, start: '2027-03-01', end: '2027-03-03', name: 'Site', phone: '0722 111 222', guests: 2, message: 'Bună' };
assert.equal((await call('/public/request', q, { auth: '' })).status, 403); await call('/house/settings', { siteRequests: true });
let av = (await call('/public/availability', null, { auth: '' })).d; assert.ok(!/Dana|Site|0722/.test(JSON.stringify(av))); assert.ok(av.units.find((u) => u.id === 'villa').busy.length);
assert.equal((await call('/public/request', { ...q, start: '2027-01-20', end: '2027-01-21' }, { auth: '' })).status, 409);
assert.equal((await call('/public/request', { ...q, phone: 'x' }, { auth: '' })).status, 400);
assert.equal((await call('/public/request', q, { auth: '' })).status, 200);
h = (await call('/house')).d; const rq = h.bookings.find((b) => b.status === 'request'); assert.equal(rq.name, 'Site'); assert.ok(h.alerts.some((x) => x.id === 'request:' + rq.id));
assert.ok(!(await call('/public/availability', null, { auth: '' })).d.units.find((u) => u.id === r1.id).busy.some((p) => p.start === '2027-03-01'), 'a request does not take the dates');
assert.equal((await call('/house/booking', { id: rq.id, status: 'confirmed' })).status, 200);
for (let i = 0; i < 6; i++) last = (await call('/public/request', { ...q, start: '2027-04-01', end: '2027-04-02' }, { auth: '' })).status; assert.equal(last, 429);

// alerts about the house
w.z.M1.temp = 4; w.z.E1.online = 0; await run(); await until('2027-01-18', '14:00'); let al = (await call('/alerts')).d.alerts; assert.ok(al[0].title.includes('îngheț')); assert.ok(al.some((x) => x.title === 'Etaj 1: fără semnal'));
for (const z of Object.values(w.z)) z.online = 0; await until('2027-01-18', '15:00'); al = (await call('/alerts')).d.alerts; assert.ok(al.some((x) => x.title === 'Toată casa e fără semnal'));
// tasks and the stay's heating
h = (await call('/house/task', { text: 'Becuri hol', due: '2027-01-20' })).d.house; assert.equal(h.tasks[0].text, 'Becuri hol'); h = (await call('/house/task', { id: h.tasks[0].id, done: true })).d.house; assert.equal(h.tasks[0].done, 1); assert.equal(h.tasks[0].text, 'Becuri hol');
assert.equal((await call(`/house/stay?id=${grup.id}`)).d.zones.length, 4);
assert.equal((await call('/house/nimic', {})).status, 404); assert.equal((await call('/stats')).status, 200);
console.log('rental ok');
