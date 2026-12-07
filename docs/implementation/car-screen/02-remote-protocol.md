# Phase 2 — Pairing + signed-command protocol (shared by both ends)

Bluetooth reaches beyond the car, so commands must be authenticated. One protocol, implemented
twice (Java on the unit, Swift on the phone), proven equal by **shared test vectors**.

## Design

- **Pairing (once):** the screen shows a 6-digit code. Phone + screen derive a shared key from the
  code (HKDF over the code + both device IDs). Key stored in the iPhone **Keychain** and the
  launcher's private files. Multiple phones allowed; each has its own key. "Forget phone" clears it.
- **Every command:** `payload = {counter, action, arg}`; `tag = HMAC-SHA256(key, payload)`; send
  `payload + tag`. Receiver checks the tag and that `counter` strictly increases (replay defence).
  Same envelope over BLE (GATT write) and HTTP (header), so one verifier serves both links.
- **No pairing yet / bad tag / stale counter →** rejected; the Safari page keeps working only after
  its browser has paired (code entered once).

## Files

- Unit: `app/src/.../core/Pairing.java`, `core/CommandCodec.java`, `core/Hmac.java` (pure Java;
  `javax.crypto` is available on Android and the JDK, so the **same code runs in Mac tests**).
- Phone: `ios/.../CarProtocol/Pairing.swift`, `CommandCodec.swift`, `Hmac.swift` (CryptoKit).
- Shared vectors: `tests/vectors/protocol.json` — fixed code + IDs → expected key, tags, encoded
  bytes. Both test suites load this file.

## Tests

- Java (`tests/AllTests.java`) and Swift (XCTest) both: key derivation matches a vector; a correct
  tag verifies; a flipped bit fails; replayed/old counter fails; encode→decode round-trips.
- Cross-proof: both suites assert against the **same** `protocol.json`, so unit and phone cannot
  drift apart.

## Verification

- Wrong code on the phone never controls the screen.
- A captured command replayed later is rejected.
