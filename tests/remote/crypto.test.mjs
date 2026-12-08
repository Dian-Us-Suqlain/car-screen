// Checks the phone's pure-JS crypto (app/assets/remote/crypto.js) against RFC test vectors and the
// shared protocol vectors the launcher's Java tests also use. Run by ./test.sh when Node is present.
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const repo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const sandbox = { crypto: globalThis.crypto };
vm.createContext(sandbox);
vm.runInContext(readFileSync(path.join(repo, 'app/assets/remote/crypto.js'), 'utf8'), sandbox);
const C = sandbox.CarCrypto;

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
const hexOf = (s) => C.hex(C.utf8(s));

// SHA-256 (FIPS 180-2 examples), including a multi-block message.
check(C.hex(C.sha256(C.utf8(''))) === 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855', 'js crypto: SHA-256 of ""');
check(C.hex(C.sha256(C.utf8('abc'))) === 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad', 'js crypto: SHA-256 of "abc"');
check(C.hex(C.sha256(C.utf8('abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq')))
  === '248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1', 'js crypto: SHA-256 two-block message');
check(C.hex(C.sha256(new Uint8Array(1000).fill(0x61)))
  === '41edece42d63e8d9bf515a9ba6932e1c20cbc9f5a5d134645adb5db1b9737ea3', 'js crypto: SHA-256 of 1000 x "a"');

// HMAC-SHA256 (RFC 4231 cases 1, 2 and 6: short key, text key, key longer than a block).
check(C.hex(C.hmac(new Uint8Array(20).fill(0x0b), C.utf8('Hi There')))
  === 'b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7', 'js crypto: HMAC RFC 4231 case 1');
check(C.hex(C.hmac(C.utf8('Jefe'), C.utf8('what do ya want for nothing?')))
  === '5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843', 'js crypto: HMAC RFC 4231 case 2');
check(C.hex(C.hmac(new Uint8Array(131).fill(0xaa), C.utf8('Test Using Larger Than Block-Size Key - Hash Key First')))
  === '60e431591ee0b67f0d8a26aacbf5b77f8e0bc6213728c5140546040f0ee37f54', 'js crypto: HMAC RFC 4231 case 6 (long key)');

// HKDF-SHA256 (RFC 5869 case 1, first 32 bytes of OKM).
const okm = C.hkdf(C.fromHex('0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b'), C.fromHex('000102030405060708090a0b0c'),
  C.fromHex('f0f1f2f3f4f5f6f7f8f9'), 32);
check(C.hex(okm) === '3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf', 'js crypto: HKDF RFC 5869 case 1');

// The shared protocol vectors (also checked by the Java tests).
const v = JSON.parse(readFileSync(path.join(repo, 'tests/vectors/protocol.json'), 'utf8'));
const key = C.deriveKey(v.code, v.screenId, v.phoneId);
check(C.hex(key) === v.key_hex, 'js protocol: pairing key matches the shared vector');
let n = 0;
for (const cmd of v.commands) {
  const wire = C.signCommand(key, cmd.counter, cmd.action, cmd.arg);
  check(wire === cmd.signing + '|' + cmd.tag_hex, 'js protocol: command tag matches the shared vector (' + cmd.action + ')');
  n++;
}
check(n >= 3, 'js protocol: loaded every command vector (' + n + ')');

// Helpers the app relies on.
check(C.hexArg('Mall Road') === hexOf('Mall Road') && C.hexArg('بادشاہی مسجد') === hexOf('بادشاہی مسجد'),
  'js protocol: hex text args (Urdu included)');
check(C.hex(C.utf8('😀')) === 'f09f9880', 'js crypto: UTF-8 of a character outside the BMP');
let threw = 0;
for (const bad of [() => C.hexArg(''), () => C.hexArg('a'.repeat(257)), () => C.signCommand(key, 1, 'vol', 'a|b'),
  () => C.signCommand(key, -1, 'vol', '1'), () => C.signCommand(key, 1.5, 'vol', '1')]) {
  try {
    bad();
  } catch (e) {
    threw++;
  }
}
check(threw === 5, 'js protocol: empty or long text, a "|" in an arg, negative or fractional counters are refused');
const id = C.newPhoneId();
check(/^phone-[0-9a-f]{32}$/.test(id) && id !== C.newPhoneId(), 'js protocol: random phone ids in the format the car accepts');
check(C.token(key, 'pair|' + v.phoneId).length === 64 && C.token(key, 'read') !== C.token(key, 'pair|' + v.phoneId),
  'js protocol: read token and pairing proof differ');

console.log('');
console.log(passed + ' passed, ' + failed + ' failed');
process.exit(failed > 0 ? 1 : 0);
