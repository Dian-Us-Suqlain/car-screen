/*
 * Car Remote: the app's pure logic (no DOM, no network), so it can be tested in Node by
 * tests/remote/app.test.mjs. app.js does the drawing and talking to the car.
 */
(function (root) {
  'use strict';

  /** Message keys that aren't state sections: the revision and the car's clock. */
  function isSection(k) {
    return k !== 'rev' && k !== 'now';
  }

  /** The car's state after a "state" (full) or "diff" (changed sections) event. Older diffs are ignored. */
  function applyEvent(state, type, msg) {
    if (!msg || typeof msg.rev !== 'number') {
      return { state: state, changed: [] };
    }
    if (type === 'state' || !state) {
      return { state: msg, changed: Object.keys(msg).filter(isSection) };
    }
    if (msg.rev <= state.rev) {
      return { state: state, changed: [] };
    }
    var next = {};
    Object.keys(state).forEach(function (k) { next[k] = state[k]; });
    var changed = [];
    Object.keys(msg).forEach(function (k) {
      next[k] = msg[k];
      if (isSection(k)) {
        changed.push(k);
      }
    });
    return { state: next, changed: changed };
  }

  /**
   * Where the track is now. The car sends the position only when it jumps (play, pause, seek, new
   * track); while playing, the phone moves it on. With positionAt (car clock) and carOffset (car
   * clock minus phone clock) it counts from when the car measured it, so a snapshot of a track that
   * started minutes ago is right; without them, from when the report arrived.
   */
  function trackPosition(np, receivedAt, now, carOffset) {
    if (!np || !np.active) {
      return 0;
    }
    var since = typeof np.positionAt === 'number' && typeof carOffset === 'number'
      ? now + carOffset - np.positionAt : now - receivedAt;
    var p = (np.positionMs || 0) + (np.playing ? Math.max(0, since) : 0);
    return np.durationMs > 0 ? Math.min(p, np.durationMs) : p;
  }

  /** "3:07", or "1:02:09" past an hour. */
  function fmtTime(ms) {
    var s = Math.max(0, Math.floor((ms || 0) / 1000));
    var h = Math.floor(s / 3600);
    var m = Math.floor((s % 3600) / 60);
    var sec = s % 60;
    var ss = (sec < 10 ? '0' : '') + sec;
    return h > 0 ? h + ':' + (m < 10 ? '0' : '') + m + ':' + ss : m + ':' + ss;
  }

  /** Trip time as "0:21" (hours:minutes). */
  function fmtTrip(seconds) {
    var m = Math.max(0, Math.floor((seconds || 0) / 60));
    var h = Math.floor(m / 60);
    m = m % 60;
    return h + ':' + (m < 10 ? '0' : '') + m;
  }

  /** Typing on the Go tab locks above this speed and unlocks once below it minus the hysteresis. */
  var LOCK_KMH = 10;
  var LOCK_HYSTERESIS = 3;

  /** Whether typing is locked, given whether it was and the speed now (null = no GPS fix: no change). */
  function movingLock(wasLocked, speedKmh) {
    if (speedKmh === null || speedKmh === undefined || isNaN(speedKmh)) {
      return !!wasLocked;
    }
    if (speedKmh > LOCK_KMH) {
      return true;
    }
    if (speedKmh <= LOCK_KMH - LOCK_HYSTERESIS) {
      return false;
    }
    return !!wasLocked;
  }

  /** What a destination looks like: "google", "apple", "coords", "address", or null when empty. */
  function placeKind(text) {
    var t = (text || '').trim();
    if (!t) {
      return null;
    }
    if (/^(https?:\/\/)?(maps\.app\.goo\.gl|goo\.gl\/maps|maps\.google\.[a-z.]+|(www\.)?google\.[a-z.]+\/maps)/i.test(t)) {
      return 'google';
    }
    if (/^(https?:\/\/)?maps\.apple(\.com)?/i.test(t)) {
      return 'apple';
    }
    var m = /^(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)$/.exec(t);
    if (m && Math.abs(+m[1]) <= 90 && Math.abs(+m[2]) <= 180) {
      return 'coords';
    }
    return 'address';
  }

  var KIND_LABEL = {
    google: 'Google Maps link',
    apple: 'Apple Maps link',
    coords: 'Coordinates',
    address: 'Address or place'
  };

  function norm(s) {
    return (s || '').trim().replace(/\s+/g, ' ').toLowerCase();
  }

  var MAX_RECENT = 5;
  var MAX_SAVED = 20;

  /** Recent destinations, newest first, no repeats, at most 5. */
  function addRecent(list, text, now) {
    var t = (text || '').trim();
    if (!t) {
      return list || [];
    }
    var out = [{ text: t, at: now }];
    (list || []).forEach(function (r) {
      if (norm(r.text) !== norm(t) && out.length < MAX_RECENT) {
        out.push(r);
      }
    });
    return out;
  }

  /** Saved places: a new name is added at the end, an existing name (any case) is updated in place. */
  function savePlace(list, name, text) {
    var n = (name || '').trim();
    var t = (text || '').trim();
    var out = (list || []).slice();
    if (!n || !t) {
      return out;
    }
    for (var i = 0; i < out.length; i++) {
      if (norm(out[i].name) === norm(n)) {
        out[i] = { name: n, text: t };
        return out;
      }
    }
    if (out.length < MAX_SAVED) {
      out.push({ name: n, text: t });
    }
    return out;
  }

  /** A short name to suggest when saving: the first part of an address, or the kind of link. */
  function suggestName(text) {
    var kind = placeKind(text);
    if (kind === 'google' || kind === 'apple') {
      return 'Pinned place';
    }
    if (kind === 'coords') {
      return 'Pinned spot';
    }
    var first = (text || '').split(',')[0].trim();
    return first.length > 24 ? first.slice(0, 24).trim() : first;
  }

  /** Commands that are values from a slider: only the newest waiting one matters. */
  var MERGE = { vol: true, seek: true, bright: true };

  /**
   * Commands wait here and go to the car one at a time, because each carries a counter that must
   * arrive in order. A slider sends many values while it moves; a newer one replaces a waiting one.
   */
  function CommandQueue() {
    this.items = [];
  }

  CommandQueue.prototype.push = function (action, arg, done) {
    if (MERGE[action]) {
      for (var i = 0; i < this.items.length; i++) {
        if (this.items[i].action === action) {
          this.items[i].arg = arg;
          this.items[i].done = done;
          return;
        }
      }
    }
    this.items.push({ action: action, arg: arg, done: done });
  };

  CommandQueue.prototype.take = function () {
    return this.items.shift() || null;
  };

  CommandQueue.prototype.size = function () {
    return this.items.length;
  };

  /**
   * The next command counter: above the last one and at least the clock, so it keeps going up even
   * if the phone's saved counter is lost (the car refuses any counter it has already seen).
   */
  function nextCounter(last, now) {
    return Math.max((last || 0) + 1, Math.floor(now));
  }

  /** WMO weather code (Open-Meteo) → words and an icon name. */
  function weather(code, isDay) {
    var night = isDay === false;
    if (code === null || code === undefined) {
      return null;
    }
    if (code === 0) {
      return { label: 'Clear', icon: night ? 'moon' : 'sun' };
    }
    if (code === 1) {
      return { label: 'Mainly clear', icon: night ? 'moon' : 'sun' };
    }
    if (code === 2) {
      return { label: 'Partly cloudy', icon: night ? 'cloud_moon' : 'cloud_sun' };
    }
    if (code === 3) {
      return { label: 'Overcast', icon: 'cloud' };
    }
    if (code === 45 || code === 48) {
      return { label: 'Fog', icon: 'cloud_fog' };
    }
    if (code >= 51 && code <= 57) {
      return { label: 'Drizzle', icon: 'cloud_drizzle' };
    }
    if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) {
      return { label: code >= 80 ? 'Showers' : 'Rain', icon: 'cloud_rain' };
    }
    if ((code >= 71 && code <= 77) || code === 85 || code === 86) {
      return { label: 'Snow', icon: 'cloud_snow' };
    }
    if (code >= 95) {
      return { label: 'Thunderstorm', icon: 'cloud_lightning' };
    }
    return { label: 'Weather', icon: 'cloud' };
  }

  /** An icon for a music source id. */
  /** "45 seconds", "2 minutes", "1 hour": how long pairing is paused. */
  function waitText(seconds) {
    var s = Math.max(1, Math.round(Number(seconds) || 0));
    if (s < 60) {
      return s + (s === 1 ? ' second' : ' seconds');
    }
    var m = Math.ceil(s / 60);
    if (m < 60) {
      return m + (m === 1 ? ' minute' : ' minutes');
    }
    var h = Math.ceil(m / 60);
    return h + (h === 1 ? ' hour' : ' hours');
  }

  function sourceIcon(id) {
    var s = (id || '').toLowerCase();
    if (s.indexOf('bt') === 0 || s.indexOf('bluetooth') >= 0) {
      return 'bluetooth';
    }
    if (s.indexOf('youtube') >= 0) {
      return 'clapperboard';
    }
    if (s.indexOf('usb') >= 0) {
      return 'usb';
    }
    if (s.indexOf('radio') >= 0 || s === 'fm') {
      return 'radio';
    }
    return 'music';
  }

  /** One or two letters for an app without an icon. */
  function monogram(name) {
    var words = (name || '?').trim().split(/\s+/);
    var a = words[0] ? words[0].charAt(0) : '?';
    var b = words.length > 1 ? words[1].charAt(0) : '';
    return (a + b).toUpperCase();
  }

  /** A steady hue (0–359) for an id, so an app's lettered tile keeps its colour. */
  function hueOf(id) {
    var h = 0;
    var s = id || '';
    for (var i = 0; i < s.length; i++) {
      h = (h * 31 + s.charCodeAt(i)) % 360;
    }
    return h;
  }

  /** The theme phase by the phone's clock, for the screens shown before the car has said. */
  function phaseByClock(hour) {
    if (hour >= 6 && hour < 8) {
      return 'dawn';
    }
    if (hour >= 8 && hour < 17) {
      return 'day';
    }
    if (hour >= 17 && hour < 19) {
      return 'dusk';
    }
    return 'night';
  }

  /** Pairing code as typed: digits only, at most 6. */
  function cleanCode(s) {
    return (s || '').replace(/\D/g, '').slice(0, 6);
  }

  root.CarStore = {
    applyEvent: applyEvent,
    trackPosition: trackPosition,
    fmtTime: fmtTime,
    fmtTrip: fmtTrip,
    movingLock: movingLock,
    LOCK_KMH: LOCK_KMH,
    placeKind: placeKind,
    KIND_LABEL: KIND_LABEL,
    addRecent: addRecent,
    savePlace: savePlace,
    suggestName: suggestName,
    CommandQueue: CommandQueue,
    nextCounter: nextCounter,
    weather: weather,
    waitText: waitText,
    sourceIcon: sourceIcon,
    monogram: monogram,
    hueOf: hueOf,
    phaseByClock: phaseByClock,
    cleanCode: cleanCode
  };
})(typeof window !== 'undefined' ? window : globalThis);
