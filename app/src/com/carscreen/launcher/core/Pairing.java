package com.carscreen.launcher.core;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Random;

/**
 * Pairing: the screen shows a 6-digit code once; both ends derive the same 32-byte key from the
 * code and the two device IDs with HKDF-SHA256 (RFC 5869). The code is short and low-entropy, so the
 * derived key is only as strong as the one-time code exchange — that is acceptable because pairing
 * happens in the car, over a short-lived channel, and each phone keeps its own stored key afterward.
 *
 * <p>CryptoKit's {@code HKDF<SHA256>} on the phone uses the same RFC 5869 construction with the same
 * salt/info/length, so {@link #deriveKey} matches it byte-for-byte (checked by the shared vectors).
 */
public final class Pairing {

    /** Binds the key to this protocol version; bump it if the wire format changes incompatibly. */
    public static final String INFO = "carscreen-remote-v1";

    /** Derived key length in bytes (256-bit). Must stay <= 32 so HKDF-Expand is a single block. */
    public static final int KEY_LEN = 32;

    private Pairing() {
    }

    /** The HKDF salt is both device IDs joined, so the same code pairs differently per device pair. */
    public static String salt(String screenId, String phoneId) {
        return screenId + "|" + phoneId;
    }

    public static byte[] deriveKey(String code, String screenId, String phoneId) {
        byte[] ikm = code.getBytes(StandardCharsets.UTF_8);
        byte[] salt = salt(screenId, phoneId).getBytes(StandardCharsets.UTF_8);
        byte[] info = INFO.getBytes(StandardCharsets.UTF_8);
        return hkdfSha256(ikm, salt, info, KEY_LEN);
    }

    /**
     * HKDF-SHA256 (RFC 5869). Only supports an output of one hash block (<= 32 bytes), which is all
     * this protocol needs; a larger length is rejected rather than silently truncated.
     */
    static byte[] hkdfSha256(byte[] ikm, byte[] salt, byte[] info, int length) {
        if (length <= 0 || length > 32) {
            throw new IllegalArgumentException("length must be 1..32, was " + length);
        }
        byte[] prk = Hmac.sha256(salt, ikm);                 // extract
        byte[] input = new byte[info.length + 1];            // expand, T(1) = HMAC(PRK, info | 0x01)
        System.arraycopy(info, 0, input, 0, info.length);
        input[info.length] = 0x01;
        byte[] t1 = Hmac.sha256(prk, input);
        if (length == t1.length) {
            return t1;
        }
        byte[] out = new byte[length];
        System.arraycopy(t1, 0, out, 0, length);
        return out;
    }

    /** A fresh 6-digit pairing code, zero-padded ("000123" is valid). */
    public static String newCode() {
        return newCode(new SecureRandom());
    }

    /** Seam for deterministic tests. */
    public static String newCode(Random random) {
        return String.format("%06d", random.nextInt(1_000_000));
    }
}
