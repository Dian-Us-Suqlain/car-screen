/*
 * Car Remote: the phone app. Plain JavaScript, no framework or build step; the car serves it.
 * Talks to the launcher's RemoteApi: /api/hello and pairing (open), /api/state, /api/events,
 * /api/art, /api/icon (with the read token), and signed commands on POST /api/cmd.
 * Pure logic lives in store.js (tested in Node); the crypto in crypto.js.
 */
(function () {
  'use strict';

  var C = window.CarCrypto;
  var S = window.CarStore;
  var $ = function (id) { return document.getElementById(id); };

  // ---------- storage ----------
  function lsGet(k, d) {
    try {
      var v = localStorage.getItem('cr.' + k);
      return v === null ? d : JSON.parse(v);
    } catch (e) {
      return d;
    }
  }
  function lsSet(k, v) {
    try { localStorage.setItem('cr.' + k, JSON.stringify(v)); } catch (e) { /* private mode: lives for the session */ }
  }
  function lsDel(k) {
    try { localStorage.removeItem('cr.' + k); } catch (e) { /* nothing stored */ }
  }

  // ---------- icons (Lucide, ISC licence; the transport glyphs are filled) ----------
  var ICONS = {
    bluetooth: 'M7 7l10 10-5 5V2l5 5L7 17',
    clapperboard: 'M12.296 3.464l3.02 3.956M20.2 6 3 11l-.9-2.4c-.3-1.1.3-2.2 1.3-2.5l13.5-4c1.1-.3 2.2.3 2.5 1.3zM3 11h18v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM6.18 5.276l3.1 3.899',
    cloud: 'M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9',
    cloud_drizzle: 'M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242M8 19v1M8 14v1M16 19v1M16 14v1M12 21v1M12 16v1',
    cloud_fog: 'M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242M16 17H7M17 21H9',
    cloud_lightning: 'M6 16.326A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 .5 8.973M13 12l-3 5h4l-3 5',
    cloud_moon: 'M13 16a3 3 0 0 1 0 6H7a5 5 0 1 1 4.9-6zM18.376 14.512a6 6 0 0 0 3.461-4.127c.148-.625-.659-.97-1.248-.714a4 4 0 0 1-5.259-5.26c.255-.589-.09-1.395-.716-1.248a6 6 0 0 0-4.594 5.36',
    cloud_rain: 'M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242M16 14v6M8 14v6M12 16v6',
    cloud_snow: 'M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242M8 15h.01M8 19h.01M12 17h.01M12 21h.01M16 15h.01M16 19h.01',
    cloud_sun: 'M12 2v2M4.93 4.93l1.41 1.41M20 12h2M19.07 4.93l-1.41 1.41M15.947 12.65a4 4 0 0 0-5.925-4.128M13 22H7a5 5 0 1 1 4.9-6H13a3 3 0 0 1 0 6',
    layout_grid: 'M4 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM15 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM15 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1zM4 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1z',
    map_pin: 'M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0M9 10a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z',
    moon: 'M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401',
    moon_star: 'M18 5h4M20 3v4M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401',
    music: 'M21 16V3a1 1 0 0 0-1.28-.96l-10 2.917a1 1 0 0 0-.72.96V19M15 16a3 3 0 1 0 6 0a3 3 0 1 0 -6 0zM3 19a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z',
    navigation: 'M10.03 15.76a3 3 0 0 0-1.8-1.8l-5.71-2.08a1 1 0 0 1 .1-1.8l17-7a1 1 0 0 1 1.3 1.3l-7 17a1 1 0 0 1-1.86-.04z',
    power: 'M12 2v10M18.4 6.6a9 9 0 1 1-12.77.04',
    radio: 'M16.247 7.761a6 6 0 0 1 0 8.478M19.075 4.933a10 10 0 0 1 0 14.134M4.925 19.067a10 10 0 0 1 0-14.134M7.753 16.239a6 6 0 0 1 0-8.478M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z',
    repeat: 'M17 2l4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v1a4 4 0 0 1-4 4H3',
    repeat_1: 'M17 2l4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v1a4 4 0 0 1-4 4H3M11 10h1v4',
    shuffle: 'M18 14l4 4-4 4M18 2l4 4-4 4M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22M2 6h1.972a4 4 0 0 1 3.6 2.2M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45',
    sliders_vertical: 'M10 8h4M12 21v-9M12 8V3M17 16h4M19 12V3M19 21v-5M3 14h4M5 10V3M5 21v-7',
    sun: 'M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41',
    sun_dim: 'M10 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0zM12 4h.01M20 12h.01M12 20h.01M4 12h.01M17.657 6.343h.01M17.657 17.657h.01M6.343 17.657h.01M6.343 6.343h.01',
    sun_moon: 'M12 8a2.83 2.83 0 0 0 4 4 4 4 0 1 1-4-4M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M6.3 17.7l-1.4 1.4M19.1 4.9l-1.4 1.4',
    sunrise: 'M12 2v8M4.93 10.93l1.41 1.41M2 18h2M20 18h2M19.07 10.93l-1.41 1.41M22 22H2M8 6l4-4 4 4M16 18a4 4 0 0 0-8 0',
    sunset: 'M12 10V2M4.93 10.93l1.41 1.41M2 18h2M20 18h2M19.07 10.93l-1.41 1.41M22 22H2M16 6l-4 4-4-4M16 18a4 4 0 0 0-8 0',
    usb: 'M9 7a1 1 0 1 0 2 0a1 1 0 1 0 -2 0zM3 20a1 1 0 1 0 2 0a1 1 0 1 0 -2 0zM4.7 19.3 19 5M21 3l-3 1 2 2ZM9.26 7.68 5 12l2 5M10 14l5 2 3.5-3.5M18 12l1-1 1 1-1 1Z',
    volume_1: 'M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298zM16 9a5 5 0 0 1 0 6',
    volume_2: 'M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298zM16 9a5 5 0 0 1 0 6M19.364 18.364a9 9 0 0 0 0-12.728',
    volume_x: 'M11 4.702a.7.7 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.7.7 0 0 0 11 19.298zM16.5 14.5l5-5M16.5 9.5l5 5',
    wifi_off: 'M12 20h.01M8.5 16.429a5 5 0 0 1 7 0M5 12.859a10 10 0 0 1 5.17-2.69M19 12.859a10 10 0 0 0-2.007-1.523M2 8.82a15 15 0 0 1 4.177-2.643M22 8.82a15 15 0 0 0-11.288-3.764M2 2l20 20',
    gauge: 'M12 14l4-4M3.34 19a10 10 0 1 1 17.32 0',
    monitor: 'M4 3h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM8 21h8M12 17v4',
    x: 'M18 6L6 18M6 6l12 12',
    bookmark: 'M19 21l-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z',
    clock: 'M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0zM12 6v6l4 2',
    refresh: 'M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8M21 3v5h-5M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16M8 16H3v5',
    trash: 'M3 6h18M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2',
    home: 'M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z',
    share: 'M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8M16 6l-4-4-4 4M12 2v13',
    plus_square: 'M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM8 12h8M12 8v8',
    check: 'M20 6L9 17l-5-5',
    chevron: 'M9 18l6-6-6-6',
    smartphone: 'M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM12 18h.01',
    search: 'M3 11a8 8 0 1 0 16 0a8 8 0 1 0-16 0zM21 21l-4.3-4.3',
    alert: 'M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0zM12 8v4M12 16h.01',
    lock: 'M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM7 11V7a5 5 0 0 1 10 0v4',
    car: 'M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0zM9 17h6M15 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0z',
    link: 'M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71',
    locate: 'M2 12h3M19 12h3M12 2v3M12 19v3M5 12a7 7 0 1 0 14 0a7 7 0 1 0-14 0zM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0z'
  };
  var FILLED = {
    play: 'M7 4.6v14.8a1.1 1.1 0 0 0 1.68.93l11.7-7.4a1.1 1.1 0 0 0 0-1.86L8.68 3.67A1.1 1.1 0 0 0 7 4.6z',
    pause: 'M7 4h2.5a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM14.5 4H17a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-2.5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z',
    next: 'M4 5.6v12.8a1 1 0 0 0 1.56.83l9.2-6.4a1 1 0 0 0 0-1.66l-9.2-6.4A1 1 0 0 0 4 5.6zM18 5h1a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-1a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
    prev: 'M20 5.6v12.8a1 1 0 0 1-1.56.83l-9.2-6.4a1 1 0 0 1 0-1.66l9.2-6.4A1 1 0 0 1 20 5.6zM6 5H5a1 1 0 0 0-1 1v12a1 1 0 0 0 1 1h1a1 1 0 0 0 1-1V6a1 1 0 0 0-1-1z'
  };

  function svg(name) {
    if (FILLED[name]) {
      return '<svg class="ic fill" viewBox="0 0 24 24" aria-hidden="true"><path d="' + FILLED[name] + '"/></svg>';
    }
    return '<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="' + (ICONS[name] || ICONS.music) + '"/></svg>';
  }
  function setIcon(el, name) {
    if (el && el.getAttribute('data-icon-now') !== name) {
      el.innerHTML = svg(name);
      el.setAttribute('data-icon-now', name);
    }
  }
  function hydrate(root) {
    var list = root.querySelectorAll('[data-icon]');
    for (var i = 0; i < list.length; i++) {
      setIcon(list[i], list[i].getAttribute('data-icon'));
    }
  }
  /** An element with an icon and optional text, built without innerHTML for any car-supplied text. */
  function el(tag, cls, text) {
    var e = document.createElement(tag);
    if (cls) {
      e.className = cls;
    }
    if (text !== undefined && text !== null) {
      e.textContent = text;
    }
    return e;
  }
  function iconEl(name, cls) {
    var i = el('i', cls);
    setIcon(i, name);
    return i;
  }

  // ---------- small helpers ----------
  function buzz() {
    if (navigator.vibrate) {
      try { navigator.vibrate(8); } catch (e) { /* not allowed: fine */ }
    }
  }
  function fetchT(url, opts, ms) {
    opts = opts || {};
    var ctl = typeof AbortController !== 'undefined' ? new AbortController() : null;
    if (ctl) {
      opts.signal = ctl.signal;
    }
    var timer = setTimeout(function () { if (ctl) { ctl.abort(); } }, ms || 6000);
    return fetch(url, opts).then(function (r) {
      clearTimeout(timer);
      return r;
    }, function (e) {
      clearTimeout(timer);
      throw e;
    });
  }
  function jsonOf(r) {
    return r.json().then(function (j) { return { status: r.status, j: j || {} }; }, function () { return { status: r.status, j: {} }; });
  }
  var toastTimer = 0;
  function toast(text, kind) {
    var t = $('toast');
    $('toast-txt').textContent = text;
    t.className = 'toast show' + (kind === 'warn' ? ' warn' : '');
    setIcon($('toast-ic'), kind === 'warn' ? 'alert' : 'check');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { t.className = 'toast' + (kind === 'warn' ? ' warn' : ''); }, kind === 'warn' ? 3200 : 2200);
  }
  function setRangeFill(input) {
    var min = +input.min || 0;
    var max = +input.max || 100;
    var p = max > min ? ((+input.value - min) / (max - min)) * 100 : 0;
    input.style.setProperty('--p', p + '%');
  }
  function show(screen) {
    document.body.setAttribute('data-screen', screen);
    window.scrollTo(0, 0);
  }

  // ---------- theme ----------
  var theme = null;
  var phase = lsGet('phase', S.phaseByClock(new Date().getHours()));

  function applyPhase(p) {
    phase = p || phase;
    lsSet('phase', phase);
    document.body.setAttribute('data-phase', phase);
    if (!theme || !theme.palettes || !theme.palettes[phase]) {
      document.body.toggleAttribute('data-light', phase === 'day');
      return;
    }
    var pal = theme.palettes[phase];
    var acc = (theme.accents && theme.accents[theme.accent]) || { accent: '#00E5FF', accent2: '#FF2E97', dayAccent: '#007A94', dayAccent2: '#C8006A' };
    var root = document.documentElement.style;
    ['bg', 'surface', 'surface2', 'line', 'text', 'muted', 'soft', 'faint', 'tickOff', 'chip', 'onAccent', 'ok'].forEach(function (k) {
      if (pal[k]) {
        root.setProperty('--' + k, pal[k]);
      }
    });
    root.setProperty('--accent', pal.light ? acc.dayAccent : acc.accent);
    root.setProperty('--accent2', pal.light ? acc.dayAccent2 : acc.accent2);
    document.body.toggleAttribute('data-light', !!pal.light);
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) {
      meta.setAttribute('content', pal.bg);
    }
  }
  function loadTheme() {
    return fetchT('/theme.json', {}, 4000).then(function (r) { return r.json(); }).then(function (t) {
      theme = t;
      applyPhase(phase);
    }, function () { applyPhase(phase); });
  }

  // ---------- identity and pairing ----------
  var hello = null;
  var phoneId = lsGet('phoneId', null);
  if (!phoneId) {
    phoneId = C.newPhoneId();
    lsSet('phoneId', phoneId);
  }
  var key = null;
  var token = null;

  function isStandalone() {
    return !!(navigator.standalone || (window.matchMedia && window.matchMedia('(display-mode: standalone)').matches));
  }
  function isIOS() {
    return /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  }
  function isAndroid() {
    return /Android/i.test(navigator.userAgent);
  }

  var nfTimer = 0;
  var nfWait = 2;
  function notFound() {
    show('notfound');
    $('nf-addr').textContent = location.host;
    clearInterval(nfTimer);
    var left = nfWait;
    nfWait = Math.min(nfWait * 2, 8);
    $('nf-auto').textContent = 'Trying again in ' + left + ' s';
    nfTimer = setInterval(function () {
      left--;
      if (left <= 0) {
        clearInterval(nfTimer);
        $('nf-auto').textContent = 'Looking for the car…';
        boot();
      } else {
        $('nf-auto').textContent = 'Trying again in ' + left + ' s';
      }
    }, 1000);
  }

  function boot() {
    fetchT('/api/hello', {}, 4000).then(function (r) { return r.json(); }).then(function (h) {
      clearInterval(nfTimer);
      nfWait = 2;
      hello = h;
      if (!theme) {
        loadTheme();
      }
      $('car-name').textContent = h.name || 'Car';
      var saved = lsGet('key', null);
      if (!saved) {
        if (!isStandalone() && !lsGet('skipInstall', false) && (isIOS() || isAndroid())) {
          showWelcome();
        } else {
          showPair();
        }
      } else if (lsGet('screenId', null) !== h.screenId) {
        show('other');
      } else {
        enterApp(saved);
      }
    }, notFound);
  }

  function showWelcome() {
    if (isAndroid()) {
      $('step1').innerHTML = 'Tap <b>⋮</b> in Chrome\'s toolbar';
      $('step2').innerHTML = 'Choose <b class="inline-ic"><i data-icon="plus_square"></i> Add to Home screen</b>';
      hydrate($('install-steps'));
    }
    show('welcome');
  }

  var pairTimer = 0;
  var pairUntil = 0;

  function showPair(notice) {
    show('pair');
    $('pair-title').textContent = 'Pair with ' + ((hello && hello.name) || 'the car');
    $('pair-notice').hidden = !notice;
    $('pair-notice').textContent = notice || '';
    pairStage('a');
  }

  function pairStage(s, msg) {
    $('pair-a').hidden = s !== 'a';
    $('pair-b').hidden = s !== 'b';
    $('pair-c').hidden = s !== 'c';
    $('pair-lead').textContent = s === 'a' ? 'The car screen will show a 6-digit code. It\'s only needed once.'
      : s === 'b' ? 'Type the code shown on the car screen.' : 'This phone can now control the car.';
    var halo = $('pair-halo');
    halo.className = 'halo' + (s === 'c' ? ' ok' : '');
    setIcon(halo.querySelector('i'), s === 'c' ? 'check' : s === 'b' ? 'monitor' : 'smartphone');
    if (s === 'a') {
      clearInterval(pairTimer);
      if (msg) {
        $('pair-notice').hidden = false;
        $('pair-notice').textContent = msg;
      }
    }
  }

  function startPairing() {
    var btn = $('pair-start');
    btn.disabled = true;
    fetchT('/api/pair/start?phone=' + encodeURIComponent(phoneId), { method: 'POST' }, 6000).then(jsonOf).then(function (res) {
      btn.disabled = false;
      if (res.status !== 200 || !res.j.ok) {
        var e = res.j.error;
        if (e === 'busy') {
          pairStage('a', 'Another phone is pairing with the car right now. Try again in two minutes.');
        } else if (e === 'wait') {
          pairStage('a', 'Pairing is paused for ' + S.waitText(res.j.retryAfter) + '. Try again then.');
        } else {
          toast('The car didn\'t start pairing. Try again.', 'warn');
        }
        return;
      }
      $('pair-notice').hidden = true;
      pairStage('b');
      codeReset('');
      pairUntil = Date.now() + 120000;
      clearInterval(pairTimer);
      tickPairTime();
      pairTimer = setInterval(tickPairTime, 1000);
      setTimeout(function () { $('code-in').focus(); }, 60);
    }, function () {
      btn.disabled = false;
      toast('Can\'t reach the car', 'warn');
    });
  }

  function tickPairTime() {
    var left = Math.max(0, Math.round((pairUntil - Date.now()) / 1000));
    $('pair-time').textContent = 'Code expires in ' + Math.floor(left / 60) + ':' + (left % 60 < 10 ? '0' : '') + (left % 60);
    if (left <= 0) {
      pairStage('a', 'That code expired. Show a new one on the car.');
    }
  }

  function codeReset(msg) {
    $('code-in').value = '';
    $('pair-msg').textContent = msg || '';
    drawCode();
  }

  function drawCode() {
    var v = S.cleanCode($('code-in').value);
    if (v !== $('code-in').value) {
      $('code-in').value = v;
    }
    var cells = $('code-box').querySelectorAll('.cells b');
    var focused = document.activeElement === $('code-in');
    for (var i = 0; i < cells.length; i++) {
      cells[i].textContent = v.charAt(i);
      cells[i].className = (i === 3 ? 'gap ' : '') + (v.charAt(i) ? 'on ' : '') + (focused && i === Math.min(v.length, 5) ? 'cur' : '');
    }
    return v;
  }

  var pairBusy = false;
  function finishPairing(code) {
    if (pairBusy || !hello) {
      return;
    }
    pairBusy = true;
    $('code-box').className = 'code busy';
    var k = C.deriveKey(code, hello.screenId, phoneId);
    var proof = C.token(k, 'pair|' + phoneId);
    fetchT('/api/pair/finish?phone=' + encodeURIComponent(phoneId) + '&proof=' + proof, { method: 'POST' }, 6000)
      .then(jsonOf).then(function (res) {
        pairBusy = false;
        $('code-box').className = 'code';
        if (res.status === 200 && res.j.ok) {
          clearInterval(pairTimer);
          lsSet('key', C.hex(k));
          lsSet('screenId', hello.screenId);
          lsSet('pairedAt', Date.now());
          $('code-in').blur();
          pairStage('c');
          buzz();
          setTimeout(function () { enterApp(C.hex(k)); }, 1100);
          return;
        }
        var err = res.j.error;
        if (err === 'wrong_code') {
          wrongCode('That code didn\'t match. Check the car screen and try again.');
        } else if (err === 'locked') {
          pairStage('a', 'Too many wrong codes, so pairing is paused for a while. Try again in a minute.');
        } else if (err === 'expired') {
          pairStage('a', 'That code expired. Show a new one on the car.');
        } else if (err === 'no_pairing') {
          pairStage('a', 'No code is showing on the car any more. Show a new one.');
        } else {
          wrongCode('Something went wrong. Try again.');
        }
      }, function () {
        pairBusy = false;
        $('code-box').className = 'code';
        wrongCode('Can\'t reach the car. Is the hotspot on?');
      });
  }

  function wrongCode(msg) {
    var box = $('code-box');
    box.className = 'code bad';
    buzz();
    setTimeout(function () {
      box.className = 'code';
      codeReset(msg);
      $('code-in').focus();
    }, 450);
  }

  /** The car forgot this phone (or never knew it): back to pairing. */
  function lostPairing(msg) {
    closeStream();
    lsDel('key');
    key = null;
    token = null;
    st = null;
    showPair(msg || 'The car no longer knows this phone. Pair again.');
  }

  // ---------- live state ----------
  var st = null;
  var npAt = 0;
  var carOffset = null;
  var es = null;
  var started = false;
  var retryMs = 1000;
  var retryTimer = 0;
  var openWatch = 0;

  function enterApp(keyHex) {
    key = C.fromHex(keyHex);
    token = C.token(key, 'read');
    show('app');
    selectTab(lsGet('tab', 'media'), true);
    $('f-car').textContent = (hello && hello.name) || 'Car';
    $('f-addr').textContent = location.host;
    var at = lsGet('pairedAt', 0);
    $('f-paired').textContent = at ? new Date(at).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' }) : 'Yes';
    $('f-ver').textContent = (hello && hello.version) || '–';
    renderPlaces();
    if (!started) {
      started = true;
      setInterval(tick, 500);
    }
    connect();
  }

  function setLink(s) {
    $('link-dot').className = 'link-dot ' + (s === 'ok' ? 'ok' : s === 'off' ? 'off' : 'wait');
    var b = $('banner');
    if (s === 'ok') {
      b.classList.remove('show');
      document.body.classList.remove('stale');
      clearTimeout(bannerTimer);
      bannerTimer = 0;
    } else if (!bannerTimer && !b.classList.contains('show')) {
      // A short grace period, so a quick reconnect doesn't flash the banner.
      bannerTimer = setTimeout(function () {
        bannerTimer = 0;
        $('banner-txt').textContent = 'Reconnecting to the car…';
        b.classList.add('show');
        document.body.classList.add('stale');
      }, 1500);
    }
  }
  var bannerTimer = 0;

  /** Fetches the full state, then listens for changes. Retries with a back-off while the car is away. */
  function connect() {
    clearTimeout(retryTimer);
    if (!token) {
      return;
    }
    fetchT('/api/state?t=' + token, {}, 5000).then(function (r) {
      if (r.status === 401) {
        lostPairing();
        return null;
      }
      if (r.status !== 200) {
        throw new Error('state ' + r.status);
      }
      return r.json();
    }).then(function (j) {
      if (!j) {
        return;
      }
      onMessage('state', j);
      retryMs = 1000;
      openStream();
    }, function () {
      setLink('wait');
      retryLater();
    });
  }

  function retryLater() {
    clearTimeout(retryTimer);
    retryTimer = setTimeout(connect, retryMs);
    retryMs = Math.min(retryMs * 2, 5000);
  }

  function openStream() {
    closeStream();
    if (document.hidden) {
      return;
    }
    var src = new EventSource('/api/events?t=' + token);
    es = src;
    src.addEventListener('state', function (e) { onMessage('state', parse(e.data)); });
    src.addEventListener('diff', function (e) { onMessage('diff', parse(e.data)); });
    src.onopen = function () {
      clearTimeout(openWatch);
      setLink('ok');
    };
    src.onerror = function () {
      if (es !== src) {
        return;
      }
      setLink('wait');
      if (src.readyState === 2) {
        closeStream();
        retryLater();
        return;
      }
      // The browser retries by itself; if that drags on, start over (and find out if we're unpaired).
      clearTimeout(openWatch);
      openWatch = setTimeout(function () {
        if (es === src && src.readyState !== 1) {
          closeStream();
          connect();
        }
      }, 6000);
    };
  }

  function closeStream() {
    clearTimeout(openWatch);
    if (es) {
      es.close();
      es = null;
    }
  }

  function parse(s) {
    try { return JSON.parse(s); } catch (e) { return null; }
  }

  function onMessage(type, msg) {
    var res = S.applyEvent(st, type, msg);
    if (!res.changed.length) {
      return;
    }
    st = res.state;
    if (typeof msg.now === 'number') {
      carOffset = msg.now - Date.now();
    }
    if (type === 'state') {
      setLink('ok');
    }
    res.changed.forEach(function (name) {
      if (name === 'nowPlaying') {
        npAt = Date.now();
        renderNowPlaying();
      } else if (name === 'volume') {
        renderVolume();
      } else if (name === 'screen') {
        renderScreen();
      } else if (name === 'drive') {
        renderDrive();
      } else if (name === 'sources') {
        renderSources();
      } else if (name === 'apps') {
        renderApps();
      }
    });
  }

  // ---------- commands ----------
  var queue = new S.CommandQueue();
  var inflight = false;

  /** Queues a signed command; done(ok) is told whether the car did it. */
  function send(action, arg, done) {
    if (!key) {
      return;
    }
    queue.push(action, arg === undefined ? '_' : String(arg), done);
    pump();
  }

  function pump() {
    if (inflight) {
      return;
    }
    var item = queue.take();
    if (!item) {
      return;
    }
    inflight = true;
    var counter = S.nextCounter(lsGet('counter', 0), Date.now());
    lsSet('counter', counter);
    var wire;
    try {
      wire = C.signCommand(key, counter, item.action, item.arg);
    } catch (e) {
      inflight = false;
      pump();
      return;
    }
    fetchT('/api/cmd', { method: 'POST', headers: { 'X-Phone': phoneId, 'Content-Type': 'text/plain' }, body: wire }, 6000)
      .then(jsonOf).then(function (res) {
        if (res.status === 200 && res.j.ok) {
          if (item.done) {
            item.done(true);
          }
          return;
        }
        if (item.done) {
          item.done(false);
        }
        if (res.status === 401) {
          connect(); // finds out whether the car forgot this phone
        } else {
          toast(res.j.error === 'unavailable' ? 'The car can\'t do that right now' : 'The car didn\'t take that', 'warn');
          connect(); // put back what the car really shows
        }
      }, function () {
        if (item.done) {
          item.done(false);
        }
        toast('Not connected to the car', 'warn');
        connect();
      }).then(function () {
        inflight = false;
        pump();
      });
  }

  /** While a finger is on a control, the phone's value wins over what the car reports. */
  var holds = {};
  function hold(name, ms) {
    holds[name] = Date.now() + (ms || 1500);
  }
  function held(name) {
    return (holds[name] || 0) > Date.now();
  }

  // ---------- tabs ----------
  var tab = 'media';
  function selectTab(name, quiet) {
    if (!$('v-' + name)) {
      name = 'media';
    }
    tab = name;
    lsSet('tab', name);
    var views = document.querySelectorAll('.view');
    for (var i = 0; i < views.length; i++) {
      views[i].classList.toggle('on', views[i].id === 'v-' + name);
    }
    var btns = document.querySelectorAll('.tabs button');
    for (var j = 0; j < btns.length; j++) {
      var on = btns[j].getAttribute('data-tab') === name;
      btns[j].classList.toggle('on', on);
      btns[j].setAttribute('aria-current', on ? 'page' : 'false');
    }
    window.scrollTo(0, 0);
    if (!quiet) {
      buzz();
    }
  }

  // ---------- media ----------
  var artRev = null;

  function np() {
    return (st && st.nowPlaying) || { active: false };
  }

  function renderNowPlaying() {
    var n = np();
    $('np').hidden = !n.active;
    $('idle').hidden = !!n.active;
    $('src-block').hidden = !n.active;
    if (!n.active) {
      artRev = null;
      $('next-block').hidden = true;
      return;
    }
    $('np').classList.toggle('playing', !!n.playing);
    $('np-title').textContent = n.title || 'Unknown track';
    $('np-artist').textContent = n.artist || '';
    $('np-source').textContent = n.source || '';
    $('np-source').parentNode.hidden = !n.source;
    setIcon($('np-src-ic'), S.sourceIcon((st.sources && st.sources.active) || n.source));

    var play = $('b-play');
    setIcon(play.querySelector('i'), n.playing ? 'pause' : 'play');
    play.setAttribute('aria-label', n.playing ? 'Pause' : 'Play');

    // "toggle": the app has the button but doesn't say whether it's on, so it's shown as a plain button.
    var sh = $('b-shuffle');
    sh.classList.toggle('na', n.shuffle === null || n.shuffle === undefined);
    sh.classList.toggle('on', n.shuffle === 'on');
    pressed(sh, n.shuffle === 'toggle' ? null : n.shuffle === 'on');
    sh.setAttribute('aria-label', n.shuffle === 'toggle' ? 'Shuffle (the app’s own button)' : 'Shuffle');
    var rp = $('b-repeat');
    rp.classList.toggle('na', n.repeat === null || n.repeat === undefined);
    rp.classList.toggle('on', n.repeat === 'all' || n.repeat === 'one');
    pressed(rp, n.repeat === 'toggle' ? null : !!n.repeat && n.repeat !== 'off');
    rp.setAttribute('aria-label', n.repeat === 'toggle' ? 'Repeat (the app’s own button)'
      : n.repeat === 'one' ? 'Repeat one' : n.repeat === 'all' ? 'Repeat all' : 'Repeat');
    setIcon(rp.querySelector('i'), n.repeat === 'one' ? 'repeat_1' : 'repeat');

    var seekIn = $('seek-in');
    $('seek').classList.toggle('off', !n.canSeek);
    seekIn.disabled = !n.canSeek;
    seekIn.max = Math.max(1000, n.durationMs || 0);

    if (n.artRev !== artRev) {
      artRev = n.artRev;
      var art = $('art');
      var img = $('art-img');
      art.classList.remove('has-img');
      img.onload = function () { art.classList.add('has-img'); };
      img.onerror = function () { art.classList.remove('has-img'); };
      img.src = '/api/art?t=' + token + '&r=' + encodeURIComponent(String(n.artRev));
    }

    var list = $('upnext');
    var next = n.upNext || [];
    var sig = JSON.stringify(next);
    if (list.getAttribute('data-sig') !== sig) {
      list.setAttribute('data-sig', sig);
      list.textContent = '';
      next.forEach(function (t) {
        var li = el('li');
        li.appendChild(el('span', null, t));
        list.appendChild(li);
      });
    }
    $('next-block').hidden = next.length === 0;
    tick();
  }

  /** Moves the position on between reports from the car. */
  function tick() {
    var n = np();
    if (!n.active || held('seek')) {
      return;
    }
    var pos = S.trackPosition(n, npAt, Date.now(), carOffset);
    var seekIn = $('seek-in');
    seekIn.value = pos;
    setRangeFill(seekIn);
    $('t-pos').textContent = S.fmtTime(pos);
    $('t-left').textContent = n.durationMs > 0 ? '−' + S.fmtTime(n.durationMs - pos) : '';
  }

  function renderVolume() {
    var v = (st && st.volume) || { level: 0, max: 30, muted: false };
    var input = $('vol-in');
    input.max = v.max || 30;
    if (!held('vol')) {
      input.value = v.level;
      $('vol-num').textContent = v.level;
    }
    setRangeFill(input);
    var muted = !!v.muted;
    if (held('mute')) {
      muted = $('b-mute').classList.contains('on');
    }
    drawMute(muted, +input.value, +input.max);
  }
  function drawMute(muted, level, max) {
    var b = $('b-mute');
    b.classList.toggle('on', muted);
    b.setAttribute('aria-pressed', muted ? 'true' : 'false');
    b.setAttribute('aria-label', muted ? 'Unmute' : 'Mute');
    setIcon(b.querySelector('i'), muted || level === 0 ? 'volume_x' : level < max / 2 ? 'volume_1' : 'volume_2');
    b.parentNode.classList.toggle('muted', muted);
  }

  function chip(label, icon, on, onTap) {
    var b = el('button', 'chip' + (on ? ' on' : ''));
    if (icon) {
      b.appendChild(iconEl(icon));
    }
    b.appendChild(el('span', null, label));
    b.setAttribute('aria-pressed', on ? 'true' : 'false');
    b.addEventListener('click', function () {
      buzz();
      onTap(b);
    });
    return b;
  }

  /** Marks one chip of a row as chosen straight away; the car's next report confirms it. */
  function pick(row, b) {
    var all = row.children;
    for (var i = 0; i < all.length; i++) {
      all[i].classList.toggle('on', all[i] === b);
      all[i].setAttribute('aria-pressed', all[i] === b ? 'true' : 'false');
    }
  }

  function renderSources() {
    var s = (st && st.sources) || {};
    var list = s.list || [];
    var row = $('sources');
    row.textContent = '';
    list.forEach(function (it) {
      row.appendChild(chip(it.name, S.sourceIcon(it.id), it.id === s.active, function (b) {
        pick(row, b);
        send('source', it.id);
      }));
    });
    var tiles = $('src-tiles');
    tiles.textContent = '';
    list.forEach(function (it) {
      var t = el('button', 'src-tile');
      t.appendChild(iconEl(S.sourceIcon(it.id)));
      t.appendChild(el('span', null, it.name));
      t.addEventListener('click', function () {
        buzz();
        send('source', it.id, function (ok) {
          if (ok) {
            toast('Starting ' + it.name);
          }
        });
      });
      tiles.appendChild(t);
    });
    var prow = $('presets');
    prow.textContent = '';
    prow.hidden = !(s.presets && s.presets.length); // the head unit's presets aren't reachable yet
    (s.presets || []).forEach(function (it) {
      prow.appendChild(chip(it.name, null, it.id === s.preset, function (b) {
        pick(prow, b);
        send('preset', it.id);
      }));
    });
    if (st && st.nowPlaying) {
      setIcon($('np-src-ic'), S.sourceIcon(s.active || st.nowPlaying.source));
    }
  }

  // ---------- drive ----------
  var locked = false;
  var GAUGE_MAX = 140;

  function renderDrive() {
    var d = (st && st.drive) || {};
    var speed = d.speedKmh;
    var has = speed !== null && speed !== undefined;
    $('d-speed').textContent = has ? Math.round(speed) : '–';
    $('d-unit').textContent = has ? 'km/h' : 'Waiting for GPS';
    var frac = has ? Math.max(0, Math.min(1, speed / GAUGE_MAX)) : 0;
    $('g-val').style.strokeDasharray = (frac * 100).toFixed(2) + ' 100';
    $('g-val').style.opacity = frac > 0.005 ? '1' : '0'; // round caps would draw dots at 0
    $('d-mode').textContent = d.mode || '–';
    $('d-mode').className = 'pill' + (d.mode ? ' accent' : '');
    $('d-gear').textContent = d.gear ? (d.gear === 'P' ? 'Parked' : 'Gear ' + d.gear + ' · est.') : 'Gear –';
    $('d-avg').textContent = d.avgKmh !== null && d.avgKmh !== undefined ? Math.round(d.avgKmh) : '–';
    $('d-max').textContent = d.maxKmh !== null && d.maxKmh !== undefined ? Math.round(d.maxKmh) : '–';
    $('d-trip').textContent = d.tripSeconds ? S.fmtTrip(d.tripSeconds) : '–';
    $('d-place').textContent = d.place || 'Finding the street…';
    var w = S.weather(d.weatherCode, d.isDay);
    var temp = d.tempC !== null && d.tempC !== undefined ? Math.round(d.tempC) + '°' : null;
    $('d-weather').textContent = w ? (temp ? temp + ' · ' : '') + w.label : (temp || 'No report yet');
    setIcon($('d-w-ic'), w ? w.icon : 'cloud');
    renderTop();

    var was = locked;
    locked = S.movingLock(locked, has ? speed : null);
    if (locked !== was) {
      renderLock();
    }
  }

  function renderTop() {
    var d = (st && st.drive) || {};
    var w = S.weather(d.weatherCode, d.isDay);
    var temp = d.tempC !== null && d.tempC !== undefined ? Math.round(d.tempC) + '°' : '';
    var ph = phase.charAt(0).toUpperCase() + phase.slice(1);
    $('top-txt').textContent = temp ? ph + ' · ' + temp : ph;
    setIcon($('top-ic'), w ? w.icon : phase === 'night' ? 'moon' : phase === 'dawn' ? 'sunrise' : phase === 'dusk' ? 'sunset' : 'sun');
  }

  // ---------- go ----------
  function renderLock() {
    var input = $('go-in');
    $('go-lock').hidden = !locked;
    $('go-field').classList.toggle('locked', locked);
    input.disabled = locked;
    if (locked && document.activeElement === input) {
      input.blur();
    }
    if (locked) {
      $('savebox').hidden = true;
    }
    drawGo();
  }

  function drawGo() {
    var text = $('go-in').value;
    var kind = S.placeKind(text);
    $('go-kind').textContent = kind ? S.KIND_LABEL[kind] : '';
    $('go-clear').hidden = !text;
    $('go-send').disabled = !kind || locked;
    $('go-save').disabled = !kind || locked;
  }

  function sendNav(text, label) {
    var arg;
    try {
      arg = C.hexArg(text.trim());
    } catch (e) {
      toast('That\'s too long to send to the car', 'warn');
      return;
    }
    buzz();
    send('nav', arg, function (ok) {
      if (ok) {
        toast('Sent to the car' + (label ? ': ' + label : ''));
        lsSet('recent', S.addRecent(lsGet('recent', []), text, Date.now()));
        if ($('go-in').value.trim() === text.trim()) {
          $('go-in').value = '';
          $('savebox').hidden = true;
          drawGo();
        }
        renderPlaces();
      }
    });
  }

  var editing = false;
  function renderPlaces() {
    var saved = lsGet('places', []);
    var recent = lsGet('recent', []);
    var ul = $('saved');
    ul.textContent = '';
    saved.forEach(function (p, i) {
      ul.appendChild(placeRow(p.name, p.text, 'bookmark', false, function () {
        sendNav(p.text, p.name);
      }, editing ? function () {
        var list = lsGet('places', []);
        list.splice(i, 1);
        lsSet('places', list);
        if (!list.length) {
          editing = false;
        }
        renderPlaces();
      } : null));
    });
    ul.hidden = !saved.length;
    $('saved-empty').hidden = !!saved.length;
    $('saved-edit').hidden = !saved.length;
    $('saved-edit').textContent = editing ? 'Done' : 'Edit';

    var rl = $('recent');
    rl.textContent = '';
    rl.classList.add('recent');
    recent.forEach(function (r) {
      var kind = S.placeKind(r.text);
      rl.appendChild(placeRow(r.text, kind === 'address' ? null : S.KIND_LABEL[kind], 'clock', true, function () {
        sendNav(r.text);
      }, null));
    });
    $('recent-block').hidden = !recent.length;
  }

  function placeRow(title, detail, icon, recent, onGo, onDelete) {
    var li = el('li');
    var go = el('button', 'go');
    var ic = el('span', 'p-ic');
    ic.appendChild(iconEl(icon));
    go.appendChild(ic);
    var txt = el('span', 'txt');
    txt.appendChild(el('b', null, title));
    if (detail) {
      txt.appendChild(el('span', null, detail));
    }
    go.appendChild(txt);
    if (!onDelete) {
      go.appendChild(iconEl('navigation', 'chev'));
    }
    go.addEventListener('click', onGo);
    go.setAttribute('aria-label', 'Navigate to ' + title);
    li.appendChild(go);
    if (onDelete) {
      var del = el('button', 'icon-btn del');
      del.appendChild(iconEl('trash'));
      del.setAttribute('aria-label', 'Remove ' + title);
      del.addEventListener('click', function () {
        buzz();
        onDelete();
      });
      li.appendChild(del);
    }
    return li;
  }

  // ---------- apps ----------
  function appIcon(it, cls) {
    var box = el('span', 'app-ic mono ' + (cls || ''));
    var h = S.hueOf(it.id);
    box.style.background = 'linear-gradient(135deg, hsl(' + h + ' 70% 52%), hsl(' + ((h + 40) % 360) + ' 75% 38%))';
    box.appendChild(el('span', null, S.monogram(it.name)));
    var img = el('img');
    img.alt = '';
    img.decoding = 'async';
    img.onload = function () { box.classList.add('has-img'); };
    img.onerror = function () { img.remove(); };
    img.src = '/api/icon?t=' + token + '&id=' + encodeURIComponent(it.id);
    box.appendChild(img);
    return box;
  }

  function launch(it) {
    buzz();
    send('launch', C.hexArg(it.id), function (ok) {
      if (ok) {
        toast('Opening ' + it.name + ' on the car');
      }
    });
  }

  var appsSig = '';
  function renderApps() {
    var a = (st && st.apps) || {};
    var sig = JSON.stringify(a);
    if (sig === appsSig) {
      return;
    }
    appsSig = sig;
    var favs = a.favourites || [];
    var favIds = {};
    var fg = $('favs');
    fg.textContent = '';
    favs.forEach(function (it) {
      favIds[it.id] = true;
      var b = el('button', 'fav');
      b.appendChild(appIcon(it));
      b.appendChild(el('span', null, it.name));
      b.addEventListener('click', function () { launch(it); });
      fg.appendChild(b);
    });
    var ag = $('apps');
    ag.textContent = '';
    (a.all || []).forEach(function (it) {
      if (favIds[it.id]) {
        return;
      }
      var b = el('button', 'app');
      b.appendChild(appIcon(it));
      b.appendChild(el('span', null, it.name));
      b.addEventListener('click', function () { launch(it); });
      ag.appendChild(b);
    });
  }

  // ---------- screen ----------
  function segSet(id, value) {
    var btns = $(id).querySelectorAll('button');
    for (var i = 0; i < btns.length; i++) {
      var v = btns[i].getAttribute('data-v');
      btns[i].classList.toggle('on', v === value);
      btns[i].setAttribute('aria-checked', v === value ? 'true' : 'false');
      btns[i].setAttribute('role', 'radio');
    }
  }

  function renderScreen() {
    var s = (st && st.screen) || {};
    if (s.phase && !held('theme')) {
      applyPhase(s.phase);
      renderTop();
    }
    if (!held('page')) {
      segSet('seg-page', s.page);
    }
    if (!held('theme')) {
      segSet('seg-theme', s.theme || 'auto');
    }
    var auto = !s.theme || s.theme === 'auto';
    $('theme-note').textContent = auto ? 'Auto follows the sun' + (s.phase ? '. Showing ' + s.phase + ' now.' : '.')
      : 'Fixed on ' + s.theme + '. Choose Auto to follow the sun again.';
    if (!held('night')) {
      $('sw-night').setAttribute('aria-checked', s.nightMode ? 'true' : 'false');
    }
    if (!held('bright')) {
      drawBright(s.brightness);
    }
    if (!held('screen')) {
      drawScreenOff(!!s.screenOff);
    }
  }

  function drawBright(level) {
    var auto = level === null || level === undefined;
    var input = $('bright-in');
    if (!auto) {
      input.value = level;
    }
    setRangeFill(input);
    $('bright-row-wrap').classList.toggle('auto', auto);
    $('bright-auto').classList.toggle('on', auto);
    $('bright-auto').setAttribute('aria-pressed', auto ? 'true' : 'false');
    $('bright-txt').textContent = auto ? 'The screen\'s own level' : input.value + '%';
  }

  function drawScreenOff(off) {
    var b = $('b-screen');
    b.classList.toggle('on', off);
    $('b-screen-txt').textContent = off ? 'Screen on' : 'Screen off';
    $('b-screen-sub').textContent = off ? 'The car screen is blank' : 'Blank the car screen';
  }

  // ---------- wiring ----------
  function wire() {
    hydrate(document);
    document.addEventListener('touchstart', function () {}, { passive: true }); // lets :active show on iOS

    $('nf-retry').addEventListener('click', function () {
      clearInterval(nfTimer);
      nfWait = 2;
      $('nf-auto').textContent = 'Looking for the car…';
      boot();
    });
    $('w-skip').addEventListener('click', function () {
      lsSet('skipInstall', true);
      showPair();
    });
    $('pair-start').addEventListener('click', function () {
      buzz();
      startPairing();
    });
    $('pair-again').addEventListener('click', function () {
      startPairing();
    });
    $('other-pair').addEventListener('click', function () {
      lsDel('key');
      showPair();
    });
    var codeIn = $('code-in');
    codeIn.addEventListener('input', function () {
      $('pair-msg').textContent = '';
      var v = drawCode();
      if (v.length === 6) {
        finishPairing(v);
      }
    });
    codeIn.addEventListener('focus', drawCode);
    codeIn.addEventListener('blur', drawCode);

    var tabs = document.querySelectorAll('.tabs button');
    for (var i = 0; i < tabs.length; i++) {
      tabs[i].addEventListener('click', function () { selectTab(this.getAttribute('data-tab')); });
    }

    // Media
    $('b-play').addEventListener('click', function () {
      var n = np();
      if (!n.active) {
        return;
      }
      buzz();
      var pos = S.trackPosition(n, npAt, Date.now(), carOffset);
      n.positionMs = pos;
      n.positionAt = null;
      n.playing = !n.playing;
      npAt = Date.now();
      renderNowPlaying();
      send('toggle');
    });
    $('b-next').addEventListener('click', function () { buzz(); nudge(this, 'r'); send('next'); });
    $('b-prev').addEventListener('click', function () { buzz(); nudge(this, 'l'); send('prev'); });
    $('b-shuffle').addEventListener('click', function () {
      var n = np();
      buzz();
      if (n.shuffle === 'toggle') {
        tapped(this);
        send('shuffle', 'toggle');
        return;
      }
      n.shuffle = n.shuffle === 'on' ? 'off' : 'on';
      renderNowPlaying();
      send('shuffle', n.shuffle);
    });
    $('b-repeat').addEventListener('click', function () {
      var n = np();
      buzz();
      if (n.repeat === 'toggle') {
        tapped(this);
        send('repeat', 'toggle');
        return;
      }
      n.repeat = n.repeat === 'off' ? 'all' : n.repeat === 'all' ? 'one' : 'off';
      renderNowPlaying();
      send('repeat', n.repeat);
    });
    var seekIn = $('seek-in');
    seekIn.addEventListener('input', function () {
      hold('seek', 60000);
      setRangeFill(seekIn);
      var n = np();
      $('t-pos').textContent = S.fmtTime(+seekIn.value);
      $('t-left').textContent = '−' + S.fmtTime((n.durationMs || 0) - seekIn.value);
    });
    seekIn.addEventListener('change', function () {
      var n = np();
      var ms = Math.round(+seekIn.value);
      n.positionMs = ms;
      n.positionAt = null;
      npAt = Date.now();
      hold('seek', 1200);
      send('seek', ms);
    });

    var volIn = $('vol-in');
    volIn.addEventListener('input', function () {
      hold('vol', 1500);
      setRangeFill(volIn);
      $('vol-num').textContent = volIn.value;
      drawMute(false, +volIn.value, +volIn.max);
      send('vol', volIn.value);
    });
    volIn.addEventListener('change', function () {
      hold('vol', 1200);
      send('vol', volIn.value);
    });
    $('b-mute').addEventListener('click', function () {
      buzz();
      var on = !this.classList.contains('on');
      hold('mute', 1500);
      drawMute(on, +volIn.value, +volIn.max);
      send('mute', on ? 'on' : 'off');
    });
    $('b-eq').addEventListener('click', function () {
      buzz();
      send('eq', '_', function (ok) {
        if (ok) {
          toast('The equaliser is open on the car');
        }
      });
    });

    // Go
    var goIn = $('go-in');
    goIn.addEventListener('input', drawGo);
    goIn.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' && !$('go-send').disabled) {
        e.preventDefault();
        goIn.blur();
        sendNav(goIn.value);
      }
    });
    $('go-clear').addEventListener('click', function () {
      goIn.value = '';
      drawGo();
      $('savebox').hidden = true;
      if (!locked) {
        goIn.focus();
      }
    });
    $('go-send').addEventListener('click', function () { sendNav(goIn.value); });
    $('go-save').addEventListener('click', function () {
      buzz();
      $('savebox').hidden = false;
      $('save-name').value = S.suggestName(goIn.value);
      $('save-name').focus();
      $('save-name').select();
    });
    $('save-cancel').addEventListener('click', function () { $('savebox').hidden = true; });
    function doSave() {
      var name = $('save-name').value.trim();
      if (!name) {
        $('save-name').focus();
        return;
      }
      lsSet('places', S.savePlace(lsGet('places', []), name, goIn.value));
      $('savebox').hidden = true;
      $('save-name').blur();
      renderPlaces();
      toast('Saved: ' + name);
    }
    $('save-ok').addEventListener('click', doSave);
    $('save-name').addEventListener('keydown', function (e) {
      if (e.key === 'Enter') {
        e.preventDefault();
        doSave();
      }
    });
    $('saved-edit').addEventListener('click', function () {
      editing = !editing;
      renderPlaces();
    });
    $('recent-clear').addEventListener('click', function () {
      lsSet('recent', []);
      renderPlaces();
    });

    // Screen
    $('seg-page').addEventListener('click', function (e) {
      var b = e.target.closest('button');
      if (!b) {
        return;
      }
      buzz();
      hold('page', 1500);
      segSet('seg-page', b.getAttribute('data-v'));
      send('page', b.getAttribute('data-v'));
    });
    $('seg-theme').addEventListener('click', function (e) {
      var b = e.target.closest('button');
      if (!b) {
        return;
      }
      buzz();
      var v = b.getAttribute('data-v');
      hold('theme', 1500);
      segSet('seg-theme', v);
      if (v !== 'auto') {
        applyPhase(v); // the phone follows straight away; the car's report confirms it
        renderTop();
      }
      send('theme', v);
    });
    $('sw-night').addEventListener('click', function () {
      buzz();
      var on = this.getAttribute('aria-checked') !== 'true';
      hold('night', 1500);
      this.setAttribute('aria-checked', on ? 'true' : 'false');
      send('night', on ? 'on' : 'off');
    });
    var brIn = $('bright-in');
    brIn.addEventListener('input', function () {
      hold('bright', 1500);
      drawBright(+brIn.value);
      send('bright', brIn.value);
    });
    brIn.addEventListener('change', function () {
      hold('bright', 1200);
      send('bright', brIn.value);
    });
    $('bright-auto').addEventListener('click', function () {
      buzz();
      var auto = !this.classList.contains('on');
      hold('bright', 1500);
      drawBright(auto ? null : +brIn.value);
      send('bright', auto ? 'auto' : brIn.value);
    });
    $('b-screen').addEventListener('click', function () {
      buzz();
      var off = !this.classList.contains('on');
      hold('screen', 1500);
      drawScreenOff(off);
      send('screen', off ? 'off' : 'on');
    });
    $('b-home').addEventListener('click', function () {
      buzz();
      send('home', '_', function (ok) {
        if (ok) {
          toast('The car is on its home screen');
        }
      });
    });
    var armed = 0;
    $('b-forget').addEventListener('click', function () {
      var b = this;
      buzz();
      if (!armed) {
        b.classList.add('armed');
        $('b-forget-txt').textContent = 'Tap again to forget';
        armed = setTimeout(function () {
          armed = 0;
          b.classList.remove('armed');
          $('b-forget-txt').textContent = 'Forget this phone';
        }, 3500);
        return;
      }
      clearTimeout(armed);
      armed = 0;
      b.classList.remove('armed');
      $('b-forget-txt').textContent = 'Forget this phone';
      send('forget', '_', function (ok) {
        if (ok) {
          lostPairing('This phone was forgotten. Pair again to use the remote.');
        }
      });
    });

    document.addEventListener('visibilitychange', function () {
      if (document.body.getAttribute('data-screen') !== 'app') {
        return;
      }
      if (document.hidden) {
        closeStream(); // frees the car's stream slot while the phone is locked
      } else {
        connect();
      }
    });
  }

  /** A press with no state to show: a short flash of the accent. */
  function tapped(btn) {
    btn.classList.remove('tapped');
    void btn.offsetWidth;
    btn.classList.add('tapped');
  }

  /** aria-pressed for a toggle, or none for a plain button (null). */
  function pressed(btn, on) {
    if (on === null) {
      btn.removeAttribute('aria-pressed');
    } else {
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    }
  }

  function nudge(btn, dir) {
    btn.classList.remove('nudge-l', 'nudge-r');
    void btn.offsetWidth;
    btn.classList.add('nudge-' + dir);
  }

  wire();
  applyPhase(phase);
  loadTheme().then(boot);
})();
