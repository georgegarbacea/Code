import assert from 'node:assert/strict';
import * as h from '../src/house.js';
const set = { ...h.DEFAULTS, common: ['P'] };
const units = [{ id: 'villa', zones: ['P', 'E', 'M', 'C'], inVilla: true }, { id: 'a', zones: ['E'], inVilla: true }, { id: 'b', zones: ['M'], inVilla: true }, { id: 'mica', zones: ['C'], inVilla: false }];
const B = (o) => ({ id: Math.random(), status: 'confirmed', type: 'stay', unit: 'a', ...o });
// time zone, winter and summer, and the days the clock changes
assert.equal(new Date(h.localToUtc('2027-01-15', '15:00')).toISOString(), '2027-01-15T13:00:00.000Z');
assert.equal(new Date(h.localToUtc('2027-07-15', '15:00')).toISOString(), '2027-07-15T12:00:00.000Z');
assert.equal(new Date(h.localToUtc('2027-03-28', '11:00')).toISOString(), '2027-03-28T08:00:00.000Z');
assert.equal(new Date(h.localToUtc('2027-10-31', '11:00')).toISOString(), '2027-10-31T09:00:00.000Z');
assert.equal(h.localDate(Date.parse('2027-01-14T22:30:00Z')), '2027-01-15');
assert.equal(h.nights('2027-01-30', '2027-02-02'), 3); assert.equal(h.isDate('2027-02-30'), false); assert.equal(h.isTime('24:00'), false);
// overlaps: same-day turnover is fine; the villa blocks its rooms, not the small house
const a = B({ start: '2027-01-10', end: '2027-01-12' });
assert.equal(h.conflictsOf(B({ start: '2027-01-12', end: '2027-01-14' }), [a], units).length, 0);
assert.equal(h.conflictsOf(B({ start: '2027-01-11', end: '2027-01-14' }), [a], units).length, 1);
assert.equal(h.conflictsOf(B({ unit: 'villa', start: '2027-01-11', end: '2027-01-14' }), [a], units).length, 1);
assert.equal(h.conflictsOf(B({ unit: 'b', start: '2027-01-11', end: '2027-01-14' }), [a], units).length, 0);
assert.equal(h.conflictsOf(B({ unit: 'mica', start: '2027-01-11', end: '2027-01-14' }), [B({ unit: 'villa', start: '2027-01-01', end: '2027-02-01' })], units).length, 0);
// calendars
const ab = 'BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nDTEND;VALUE=DATE:20270120\r\nDTSTART;VALUE=DATE:20270118\r\nUID:1@airbnb.com\r\nDESCRIPTION:Reservation URL: https://www.airb\r\n nb.com/x\r\nSUMMARY:Reserved\r\nEND:VEVENT\r\nBEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20270110\r\nDTEND;VALUE=DATE:20270112\r\nUID:2\r\nSUMMARY:Airbnb (Not available)\r\nEND:VEVENT\r\nEND:VCALENDAR';
const ev = h.parseIcs(ab, 'airbnb');
assert.deepEqual(ev.map((e) => [e.uid, e.start, e.end, e.type, e.name]), [['1@airbnb.com', '2027-01-18', '2027-01-20', 'stay', ''], ['2', '2027-01-10', '2027-01-12', 'block', '']]);
assert.equal(h.parseIcs('BEGIN:VCALENDAR\nBEGIN:VEVENT\nDTSTART;VALUE=DATE:20270301\nDTEND;VALUE=DATE:20270303\nUID:x\nSUMMARY:CLOSED - Not available\nEND:VEVENT\nEND:VCALENDAR', 'booking')[0].type, 'stay');
assert.throws(() => h.parseIcs('<html>login</html>', 'booking'));
// an echo of our own dates is hidden, a real block is not
const echo = B({ type: 'block', uid: '2', source: 'airbnb', start: '2027-01-10', end: '2027-01-12' }), real = B({ type: 'block', uid: '3', source: 'airbnb', start: '2027-01-11', end: '2027-01-14' });
assert.deepEqual(h.visible([a, echo], units), [a]); assert.equal(h.visible([a, real], units).length, 2);
assert.deepEqual(h.busy('a', [a, B({ start: '2027-01-12', end: '2027-01-13' }), B({ unit: 'villa', start: '2027-01-20', end: '2027-01-22' })], units), [{ start: '2027-01-10', end: '2027-01-13' }, { start: '2027-01-20', end: '2027-01-22' }]);
const fromAir = B({ uid: '9', source: 'airbnb', start: '2027-02-01', end: '2027-02-03' });
assert.equal(h.busy('a', [fromAir], units, { skip: 'airbnb' }).length, 0); assert.equal(h.busy('a', [fromAir], units, { skip: 'booking' }).length, 1);
const ics = h.buildIcs('Camera, 1', [{ start: '2027-01-10', end: '2027-01-13' }]); assert.equal(h.parseIcs(ics, 'altul')[0].end, '2027-01-13'); assert.ok(!/Popescu/.test(ics));
// heating: warm from 8 h before check-in to check-out, the room and the common floor only
const t = (d, hm) => h.localToUtc(d, hm);
assert.deepEqual(Object.keys(h.warmZones(t('2027-01-10', '06:59'), [a], units, set)), []);
assert.deepEqual(Object.keys(h.warmZones(t('2027-01-10', '07:00'), [a], units, set)).sort(), ['E', 'P']);
assert.deepEqual(Object.keys(h.warmZones(t('2027-01-12', '10:59'), [a], units, set)).sort(), ['E', 'P']);
assert.deepEqual(Object.keys(h.warmZones(t('2027-01-12', '11:00'), [a], units, set)), []);
assert.deepEqual(Object.keys(h.warmZones(t('2027-01-10', '12:00'), [{ ...a, type: 'block' }, { ...a, status: 'cancelled' }, { ...a, status: 'request' }], units, set)), []);
console.log('house ok');
