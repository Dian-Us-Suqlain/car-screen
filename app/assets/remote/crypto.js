/*
 * Car Remote: SHA-256, HMAC-SHA256 and single-block HKDF in plain JavaScript, plus the remote
 * protocol's helpers. WebCrypto would do this natively, but browsers only offer it on secure
 * (HTTPS) pages and the car serves plain HTTP on the hotspot. Checked against the same vectors as
 * the launcher's Java (tests/vectors/protocol.json) by tests/remote/crypto.test.mjs.
 */
(function (root) {
  'use strict';

  var K = [
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
  ];

  /** UTF-8 bytes of a string (no TextEncoder needed). */
  function utf8(s) {
    var out = [];
    for (var i = 0; i < s.length; i++) {
      var c = s.charCodeAt(i);
      if (c >= 0xd800 && c <= 0xdbff && i + 1 < s.length) {
        var d = s.charCodeAt(i + 1);
        if (d >= 0xdc00 && d <= 0xdfff) {
          c = 0x10000 + ((c - 0xd800) << 10) + (d - 0xdc00);
          i++;
        }
      }
      if (c < 0x80) {
        out.push(c);
      } else if (c < 0x800) {
        out.push(0xc0 | (c >> 6), 0x80 | (c & 63));
      } else if (c < 0x10000) {
        out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      } else {
        out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      }
    }
    return new Uint8Array(out);
  }

  function hex(bytes) {
    var s = '';
    for (var i = 0; i < bytes.length; i++) {
      s += (bytes[i] < 16 ? '0' : '') + bytes[i].toString(16);
    }
    return s;
  }

  function fromHex(h) {
    var out = new Uint8Array(h.length / 2);
    for (var i = 0; i < out.length; i++) {
      out[i] = parseInt(h.substr(2 * i, 2), 16);
    }
    return out;
  }

  function concat(a, b) {
    var out = new Uint8Array(a.length + b.length);
    out.set(a, 0);
    out.set(b, a.length);
    return out;
  }

  function sha256(msg) {
    var h = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];
    var len = msg.length;
    var padded = new Uint8Array(((len + 9 + 63) >> 6) << 6);
    padded.set(msg, 0);
    padded[len] = 0x80;
    var bits = len * 8;
    var end = padded.length;
    padded[end - 1] = bits & 255;
    padded[end - 2] = (bits >>> 8) & 255;
    padded[end - 3] = (bits >>> 16) & 255;
    padded[end - 4] = (bits >>> 24) & 255;
    var hiBits = Math.floor(bits / 0x100000000);
    padded[end - 5] = hiBits & 255;
    padded[end - 6] = (hiBits >>> 8) & 255;
    padded[end - 7] = (hiBits >>> 16) & 255;
    padded[end - 8] = (hiBits >>> 24) & 255;

    var w = new Array(64);
    for (var off = 0; off < padded.length; off += 64) {
      for (var t = 0; t < 16; t++) {
        var j = off + 4 * t;
        w[t] = (padded[j] << 24) | (padded[j + 1] << 16) | (padded[j + 2] << 8) | padded[j + 3];
      }
      for (t = 16; t < 64; t++) {
        var x = w[t - 15], y = w[t - 2];
        var s0 = ((x >>> 7) | (x << 25)) ^ ((x >>> 18) | (x << 14)) ^ (x >>> 3);
        var s1 = ((y >>> 17) | (y << 15)) ^ ((y >>> 19) | (y << 13)) ^ (y >>> 10);
        w[t] = (w[t - 16] + s0 + w[t - 7] + s1) | 0;
      }
      var a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], k = h[7];
      for (t = 0; t < 64; t++) {
        var S1 = ((e >>> 6) | (e << 26)) ^ ((e >>> 11) | (e << 21)) ^ ((e >>> 25) | (e << 7));
        var ch = (e & f) ^ (~e & g);
        var t1 = (k + S1 + ch + K[t] + w[t]) | 0;
        var S0 = ((a >>> 2) | (a << 30)) ^ ((a >>> 13) | (a << 19)) ^ ((a >>> 22) | (a << 10));
        var maj = (a & b) ^ (a & c) ^ (b & c);
        var t2 = (S0 + maj) | 0;
        k = g; g = f; f = e; e = (d + t1) | 0;
        d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      h[0] = (h[0] + a) | 0; h[1] = (h[1] + b) | 0; h[2] = (h[2] + c) | 0; h[3] = (h[3] + d) | 0;
      h[4] = (h[4] + e) | 0; h[5] = (h[5] + f) | 0; h[6] = (h[6] + g) | 0; h[7] = (h[7] + k) | 0;
    }
    var out = new Uint8Array(32);
    for (var i = 0; i < 8; i++) {
      out[4 * i] = (h[i] >>> 24) & 255;
      out[4 * i + 1] = (h[i] >>> 16) & 255;
      out[4 * i + 2] = (h[i] >>> 8) & 255;
      out[4 * i + 3] = h[i] & 255;
    }
    return out;
  }

  function hmac(key, msg) {
    if (key.length > 64) {
      key = sha256(key);
    }
    var ipad = new Uint8Array(64), opad = new Uint8Array(64);
    for (var i = 0; i < 64; i++) {
      var kb = i < key.length ? key[i] : 0;
      ipad[i] = kb ^ 0x36;
      opad[i] = kb ^ 0x5c;
    }
    return sha256(concat(opad, sha256(concat(ipad, msg))));
  }

  /** HKDF-SHA256 (RFC 5869) for one output block (length <= 32), as the launcher's Pairing does. */
  function hkdf(ikm, salt, info, length) {
    if (length < 1 || length > 32) {
      throw new Error('length must be 1..32');
    }
    var prk = hmac(salt, ikm);
    return hmac(prk, concat(info, new Uint8Array([1]))).slice(0, length);
  }

  // --- The remote protocol (mirrors core/Pairing, core/PhoneRegistry, core/CommandCodec) ---

  var INFO = 'carscreen-remote-v1';
  var TOKEN = /^[A-Za-z0-9_]+$/;
  var MAX_TEXT_BYTES = 256;

  function deriveKey(code, screenId, phoneId) {
    return hkdf(utf8(code), utf8(screenId + '|' + phoneId), utf8(INFO), 32);
  }

  /** HMAC(key, label) as hex: "read" gives the read token, "pair|<phoneId>" the pairing proof. */
  function token(key, label) {
    return hex(hmac(key, utf8(label)));
  }

  /** The signed wire string v1|counter|action|arg|tag. */
  function signCommand(key, counter, action, arg) {
    if (!(counter >= 0) || Math.floor(counter) !== counter || !TOKEN.test(action) || !TOKEN.test(arg)) {
      throw new Error('bad command field');
    }
    var signing = 'v1|' + counter + '|' + action + '|' + arg;
    return signing + '|' + token(key, signing);
  }

  /** Free text as a command argument: hex of its UTF-8 bytes (the car decodes it). */
  function hexArg(text) {
    var b = utf8(text || '');
    if (b.length === 0 || b.length > MAX_TEXT_BYTES) {
      throw new Error('text must be 1..' + MAX_TEXT_BYTES + ' bytes');
    }
    return hex(b);
  }

  /** A new random phone id (crypto.getRandomValues works on plain HTTP pages). */
  function newPhoneId() {
    var b = new Uint8Array(16);
    (root.crypto || {}).getRandomValues ? root.crypto.getRandomValues(b) : b.forEach(function (_, i) {
      b[i] = Math.floor(Math.random() * 256);
    });
    return 'phone-' + hex(b);
  }

  root.CarCrypto = {
    utf8: utf8, hex: hex, fromHex: fromHex, sha256: sha256, hmac: hmac, hkdf: hkdf,
    deriveKey: deriveKey, token: token, signCommand: signCommand, hexArg: hexArg, newPhoneId: newPhoneId,
    MAX_TEXT_BYTES: MAX_TEXT_BYTES
  };
})(typeof window !== 'undefined' ? window : globalThis);
