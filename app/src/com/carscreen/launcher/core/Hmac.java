package com.carscreen.launcher.core;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * HMAC-SHA256 helpers. Uses {@code javax.crypto}, which is present on both Android and the JDK, so
 * the exact same code runs on the head unit and in the Mac tests. The Swift side (phase 4) mirrors
 * this with CryptoKit and is proven equal by the shared vectors in tests/vectors/protocol.json.
 */
public final class Hmac {

    private Hmac() {
    }

    public static byte[] sha256(byte[] key, byte[] msg) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(msg);
        } catch (java.security.GeneralSecurityException e) {
            // HmacSHA256 is guaranteed on every Java platform; a failure here is not recoverable.
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    /** Lowercase hex of the bytes. */
    public static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xf, 16));
            sb.append(Character.forDigit(b & 0xf, 16));
        }
        return sb.toString();
    }

    /**
     * Compares two strings in time that does not depend on where they first differ, so a network
     * attacker cannot learn the correct tag byte-by-byte from timing. Both are ASCII hex here.
     */
    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
