// Checks the phone app's pure logic (app/assets/remote/store.js). Run by ./test.sh when Node is present.
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const repo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const sandbox = {};
vm.createContext(sandbox);
vm.runInContext(readFileSync(path.join(repo, 'app/assets/remote/store.js'), 'utf8'), sandbox);
const S = sandbox.CarStore;

let passed = 0;
let failed = 0;
function check(cond, name) {
  if (cond) {
    passed++;
    console.log('PASS ' + name);
  } else {
    failed++;
    console.log('FAIL ' + name);
  }
}
const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);

// Events: a full state replaces, a diff merges, an old diff is ignored, rev and now aren't sections.
const full = { rev: 3, volume: { level: 5 }, screen: { page: 'drive' }, now: 1000 };
let r = S.applyEvent(null, 'state', full);
check(r.state === full && same(r.changed, ['volume', 'screen']), 'app: a full state replaces and lists every section');
r = S.applyEvent(full, 'diff', { rev: 4, volume: { level: 6 }, now: 1100 });
check(r.state.volume.level === 6 && r.state.screen.page === 'drive' && r.state.rev === 4 && same(r.changed, ['volume']),
  'app: a diff changes only its sections');
check(full.volume.level === 5, 'app: applying a diff leaves the old state untouched');
r = S.applyEvent(r.state, 'diff', { rev: 4, volume: { level: 1 } });
check(r.changed.length === 0 && r.state.volume.level === 6, 'app: a diff that is not newer is ignored');
check(S.applyEvent(full, 'diff', null).state === full, 'app: an unreadable message changes nothing');

// Track position.
const np = { active: true, positionMs: 10000, durationMs: 60000, playing: true };
check(S.trackPosition(np, 1000, 3500) === 12500, 'app: playing moves the position on from arrival');
check(S.trackPosition({ ...np, playing: false }, 1000, 3500) === 10000, 'app: paused holds the position');
check(S.trackPosition(np, 0, 1e9) === 60000, 'app: the position stops at the end of the track');
check(S.trackPosition({ ...np, positionAt: 5000 }, 9000, 9500, 1000) === 15500,
  'app: with the car clock, a snapshot counts from when the car measured it');
check(S.trackPosition({ active: false }, 0, 5) === 0, 'app: nothing playing is position 0');

// Times.
check(S.fmtTime(0) === '0:00' && S.fmtTime(187000) === '3:07' && S.fmtTime(3729000) === '1:02:09', 'app: track time format');
check(S.fmtTime(-5) === '0:00', 'app: negative time shows 0:00');
check(S.fmtTrip(1260) === '0:21' && S.fmtTrip(3 * 3600 + 5 * 60) === '3:05', 'app: trip time is hours:minutes');

// Moving lock: above 10 km/h, back below 7, and no change without a GPS fix.
check(S.movingLock(false, 10) === false && S.movingLock(false, 11) === true, 'app: typing locks above 10 km/h');
check(S.movingLock(true, 9) === true && S.movingLock(true, 8) === true, 'app: the lock holds just under 10 (no flicker)');
check(S.movingLock(true, 7) === false, 'app: the lock lifts at 7 km/h');
check(S.movingLock(true, null) === true && S.movingLock(false, undefined) === false, 'app: no GPS fix keeps the lock as it was');

// Places.
check(S.placeKind('https://maps.app.goo.gl/AbC123') === 'google', 'app: a Google Maps short link');
check(S.placeKind('https://www.google.com/maps/place/Lahore') === 'google', 'app: a Google Maps long link');
check(S.placeKind('https://maps.apple.com/?q=Lahore&ll=31.5,74.3') === 'apple', 'app: an Apple Maps link');
check(S.placeKind('31.5204, 74.3587') === 'coords' && S.placeKind('95.1, 74') === 'address', 'app: coordinates, and out-of-range ones are text');
check(S.placeKind('  ') === null && S.placeKind('Liberty Market, Lahore') === 'address', 'app: empty and plain text');
let recent = [];
for (let i = 0; i < 7; i++) recent = S.addRecent(recent, 'Place ' + i, i);
check(recent.length === 5 && recent[0].text === 'Place 6', 'app: recent keeps the newest 5');
recent = S.addRecent(recent, '  place 3 ', 99);
check(recent.length === 5 && recent[0].text === 'place 3' && recent.filter((x) => x.text.toLowerCase().trim() === 'place 3').length === 1,
  'app: a repeated place moves to the top without a duplicate');
let saved = S.savePlace([], 'Home', 'Gulberg III');
saved = S.savePlace(saved, 'home', 'DHA Phase 5');
check(saved.length === 1 && saved[0].text === 'DHA Phase 5', 'app: saving an existing name updates it');
check(S.savePlace(saved, '', 'x').length === 1, 'app: a place needs a name');
check(S.suggestName('Liberty Market, Gulberg, Lahore') === 'Liberty Market' && S.suggestName('https://maps.app.goo.gl/x') === 'Pinned place',
  'app: suggested names for saving');

// Command queue: one at a time, slider values merge, other commands keep their order.
const q = new S.CommandQueue();
q.push('vol', '5');
q.push('next', '_');
q.push('vol', '9');
q.push('next', '_');
check(q.size() === 3 && q.take().arg === '9' && q.take().action === 'next' && q.take().action === 'next' && q.take() === null,
  'app: slider commands merge, others queue in order');
check(S.nextCounter(5, 3) === 6 && S.nextCounter(5, 1700000000000.7) === 1700000000000, 'app: the counter always goes up, at least to the clock');

// Odds and ends.
check(S.weather(0, true).icon === 'sun' && S.weather(0, false).icon === 'moon' && S.weather(63, true).label === 'Rain'
  && S.weather(95, true).icon === 'cloud_lightning' && S.weather(null, true) === null, 'app: weather codes');
check(S.waitText(9) === '9 seconds' && S.waitText(1) === '1 second' && S.waitText(61) === '2 minutes' && S.waitText(300) === '5 minutes' && S.waitText(3600) === '1 hour' && S.waitText(null) === '1 second', 'app: pairing wait in words');
check(S.sourceIcon('btmusic') === 'bluetooth' && S.sourceIcon('youtube') === 'clapperboard' && S.sourceIcon('spotify') === 'music', 'app: source icons');
check(S.monogram('Play Store') === 'PS' && S.monogram('maps') === 'M', 'app: app monograms');
check(S.hueOf('maps') === S.hueOf('maps') && S.hueOf('maps') >= 0 && S.hueOf('maps') < 360, 'app: an app keeps its colour');
check(S.phaseByClock(7) === 'dawn' && S.phaseByClock(12) === 'day' && S.phaseByClock(18) === 'dusk' && S.phaseByClock(23) === 'night',
  'app: phase by the phone clock');
check(S.cleanCode('12 3-45a67') === '123456', 'app: pairing code keeps 6 digits');

console.log(passed + ' passed, ' + failed + ' failed');
process.exit(failed ? 1 : 0);
