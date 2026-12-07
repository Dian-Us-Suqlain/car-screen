package com.carscreen.launcher.core;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * The on-the-wire command format, shared by the BLE and HTTP links so one verifier serves both.
 *
 * <p>Wire string: {@code v1|<counter>|<action>|<arg>|<tag>} — all ASCII, '|'-separated. The signed
 * part is everything before the tag ({@link #signingString}); {@code tag = HMAC-SHA256(key, signed)}
 * as lowercase hex. {@code action} and {@code arg} are restricted to {@code [A-Za-z0-9_]} so they can
 * never contain the '|' separator and the format stays unambiguous. This layer only authenticates;
 * whether an action/arg is actually allowed to run is the Router's job.
 */
public final class CommandCodec {

    public static final String VERSION = "v1";
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_]+");
    private static final int TAG_HEX_LEN = 64; // SHA-256 = 32 bytes = 64 hex chars

    private CommandCodec() {
    }

    /** A parsed command. Immutable; {@link #signing} is the exact bytes the tag covers. */
    public static final class Command {
        public final long counter;
        public final String action;
        public final String arg;
        public final String tag;
        public final String signing;

        Command(long counter, String action, String arg, String tag, String signing) {
            this.counter = counter;
            this.action = action;
            this.arg = arg;
            this.tag = tag;
            this.signing = signing;
        }
    }

    public static String signingString(long counter, String action, String arg) {
        return VERSION + "|" + counter + "|" + action + "|" + arg;
    }

    /** Builds a signed wire string. Throws if the fields are malformed (programmer error). */
    public static String encode(byte[] key, long counter, String action, String arg) {
        if (counter < 0 || action == null || arg == null
                || !TOKEN.matcher(action).matches() || !TOKEN.matcher(arg).matches()) {
            throw new IllegalArgumentException("bad command field");
        }
        String signing = signingString(counter, action, arg);
        String tag = Hmac.hex(Hmac.sha256(key, signing.getBytes(StandardCharsets.UTF_8)));
        return signing + "|" + tag;
    }

    /**
     * Parses a wire string into its fields. Returns null for anything structurally wrong (wrong
     * version, bad counter, illegal chars, malformed tag). This does NOT check the tag or counter —
     * {@link Verifier#verify} does that, so a parse never implies authentication.
     */
    public static Command decode(String wire) {
        if (wire == null) {
            return null;
        }
        String[] p = wire.split("\\|", -1);
        if (p.length != 5 || !VERSION.equals(p[0])) {
            return null;
        }
        long counter;
        try {
            counter = Long.parseLong(p[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (counter < 0) {
            return null;
        }
        String action = p[2];
        String arg = p[3];
        String tag = p[4];
        if (!TOKEN.matcher(action).matches() || !TOKEN.matcher(arg).matches() || !isLowerHex(tag)) {
            return null;
        }
        return new Command(counter, action, arg, tag, signingString(counter, action, arg));
    }

    private static boolean isLowerHex(String s) {
        if (s.length() != TAG_HEX_LEN) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Authenticates commands for one paired phone: checks the HMAC tag (constant-time) and that the
     * counter strictly increases, which defeats replay of a captured command. Hold one Verifier per
     * phone key; it remembers the highest counter accepted. Thread-safe via a single lock.
     */
    public static final class Verifier {
        private final byte[] key;
        private long lastCounter;

        public Verifier(byte[] key) {
            this(key, -1L);
        }

        /** startCounter is the highest already-seen counter (-1 means nothing seen yet). */
        public Verifier(byte[] key, long startCounter) {
            this.key = key.clone();
            this.lastCounter = startCounter;
        }

        public synchronized long lastCounter() {
            return lastCounter;
        }

        public synchronized boolean verify(Command c) {
            if (c == null) {
                return false;
            }
            String expect = Hmac.hex(Hmac.sha256(key, c.signing.getBytes(StandardCharsets.UTF_8)));
            if (!Hmac.constantTimeEquals(expect, c.tag)) {
                return false;
            }
            if (c.counter <= lastCounter) {
                return false; // replay or out-of-order
            }
            lastCounter = c.counter;
            return true;
        }

        public boolean verify(String wire) {
            return verify(decode(wire));
        }
    }
}
