package com.carscreen.launcher.core;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;

/**
 * The phones paired with this screen, and the pairing in progress.
 *
 * <p>Pairing: a phone asks to pair; the car shows a 6-digit code for {@link #CODE_MS}; the phone
 * derives {@code key = Pairing.deriveKey(code, screenId, phoneId)} and proves it with
 * {@code HMAC(key, "pair|" + phoneId)}. The code itself never crosses the network. After
 * {@link #MAX_TRIES} wrong proofs the code is withdrawn. Each paired phone keeps its key and the
 * highest command counter seen, so a captured command can't be replayed, even after a restart.
 *
 * <p>Reads (state, events, pictures) carry {@code HMAC(key, "read")} as a token; it is computed on
 * both sides and never sent during pairing.
 */
public final class PhoneRegistry {

    /** Where the paired phones are kept (SharedPreferences on the car, memory in tests). */
    public interface Store {
        String read();

        void write(String data);
    }

    /** The car screen shows and hides the code. Called on the server thread. */
    public interface Listener {
        void codeShown(String code, long expiresAtMs);

        void codeClosed(boolean paired);
    }

    public interface Clock {
        long nowMs();
    }

    public enum Result { PAIRED, WRONG_CODE, LOCKED, EXPIRED, NO_PAIRING, BAD_REQUEST }

    /** What asking for a code did: a code is shown, the id is malformed, another phone is pairing, or wait. */
    public enum Start { SHOWN, BAD_PHONE, BUSY, WAIT }

    /** The shortest time between two codes, so nothing on the hotspot can flood the screen with them. */
    public static final long START_GAP_MS = 10_000;
    /** After every {@link #MAX_TRIES} wrong codes pairing stops for this long, doubling each time. */
    public static final long LOCK_MS = 60_000;
    public static final long LOCK_MAX_MS = 3_600_000;
    /** The owner pressed Cancel on the car: no new code for this long. */
    public static final long CANCEL_HOLD_MS = 300_000;

    public static final long CODE_MS = 120_000;
    public static final int MAX_TRIES = 5;
    /** Oldest pairing is forgotten when a new phone would exceed this. */
    public static final int MAX_PHONES = 4;
    private static final Pattern PHONE_ID = Pattern.compile("[A-Za-z0-9_-]{8,64}");
    private static final Pattern HEX64 = Pattern.compile("[0-9a-f]{64}");

    private static final class Phone {
        final String id;
        final byte[] key;
        final String readToken;
        final long pairedAt;
        final CommandCodec.Verifier verifier;

        Phone(String id, byte[] key, long pairedAt, long lastCounter) {
            this.id = id;
            this.key = key;
            this.readToken = token(key, "read");
            this.pairedAt = pairedAt;
            this.verifier = new CommandCodec.Verifier(key, lastCounter);
        }
    }

    private final String screenId;
    private final Store store;
    private final Clock clock;
    private final Random random;
    private final Map<String, Phone> phones = new LinkedHashMap<>();
    private Listener listener;

    private String pendingPhone;
    private String pendingCode;
    private long pendingUntil;
    /** Wrong codes since the last phone paired, across codes: asking for a new code doesn't reset it. */
    private int wrongTries;
    private int lockouts;
    private long lockedUntil;
    private long lastStart = Long.MIN_VALUE / 2;

    public PhoneRegistry(String screenId, Store store, Clock clock, Random random) {
        this.screenId = screenId;
        this.store = store;
        this.clock = clock;
        this.random = random;
        load();
    }

    public PhoneRegistry(String screenId, Store store) {
        this(screenId, store, new Clock() {
            public long nowMs() {
                return System.currentTimeMillis();
            }
        }, new SecureRandom());
    }

    public synchronized void setListener(Listener l) {
        listener = l;
    }

    public String screenId() {
        return screenId;
    }

    public static boolean validPhoneId(String id) {
        return id != null && PHONE_ID.matcher(id).matches();
    }

    /**
     * Starts (or restarts) pairing for a phone: the car shows a new code. Refused while another
     * phone's code is up (BUSY), and for a while after a new code, after too many wrong codes, or
     * after the owner pressed Cancel (WAIT; {@link #waitMs} says how long).
     */
    public synchronized Start startPairing(String phoneId) {
        if (!validPhoneId(phoneId)) {
            return Start.BAD_PHONE;
        }
        long now = clock.nowMs();
        if (waitMs() > 0) {
            return Start.WAIT;
        }
        if (pairingOpen() && !phoneId.equals(pendingPhone)) {
            return Start.BUSY;
        }
        lastStart = now;
        pendingPhone = phoneId;
        pendingCode = Pairing.newCode(random);
        pendingUntil = now + CODE_MS;
        if (listener != null) {
            listener.codeShown(pendingCode, pendingUntil);
        }
        return Start.SHOWN;
    }

    /** How long until a new code may be shown (0 = now). */
    public synchronized long waitMs() {
        long now = clock.nowMs();
        return Math.max(0, Math.max(lockedUntil, lastStart + START_GAP_MS) - now);
    }

    /** True while a code is on the screen. */
    public synchronized boolean pairingOpen() {
        return pendingCode != null && clock.nowMs() < pendingUntil;
    }

    /** The car's Cancel button: the code goes, and no new one is shown for a while. */
    public synchronized void cancelPairing() {
        if (pendingCode != null) {
            clearPending(false);
            lockedUntil = Math.max(lockedUntil, clock.nowMs() + CANCEL_HOLD_MS);
        }
    }

    public synchronized Result finishPairing(String phoneId, String proofHex) {
        if (!validPhoneId(phoneId) || proofHex == null || !HEX64.matcher(proofHex).matches()) {
            return Result.BAD_REQUEST;
        }
        if (pendingCode == null || !phoneId.equals(pendingPhone)) {
            return Result.NO_PAIRING;
        }
        if (clock.nowMs() >= pendingUntil) {
            clearPending(false);
            return Result.EXPIRED;
        }
        byte[] key = Pairing.deriveKey(pendingCode, screenId, phoneId);
        if (!Hmac.constantTimeEquals(token(key, "pair|" + phoneId), proofHex)) {
            wrongTries++;
            if (wrongTries % MAX_TRIES == 0) {
                lockouts++;
                lockedUntil = clock.nowMs() + Math.min(LOCK_MAX_MS, LOCK_MS << Math.min(lockouts - 1, 16));
                clearPending(false);
                return Result.LOCKED;
            }
            return Result.WRONG_CODE;
        }
        wrongTries = 0;
        lockouts = 0;
        lastStart = Long.MIN_VALUE / 2; // a second phone may pair straight after
        phones.remove(phoneId);
        while (phones.size() >= MAX_PHONES) {
            phones.remove(phones.keySet().iterator().next()); // oldest first (insertion order)
        }
        phones.put(phoneId, new Phone(phoneId, key, clock.nowMs(), -1));
        clearPending(true);
        save();
        return Result.PAIRED;
    }

    /** True for a paired phone's read token. */
    public synchronized boolean canRead(String token) {
        if (token == null) {
            return false;
        }
        boolean ok = false;
        for (Phone p : phones.values()) {
            ok |= Hmac.constantTimeEquals(p.readToken, token); // check all, so timing doesn't tell which
        }
        return ok;
    }

    /** The command, if it is correctly signed by this paired phone with a fresh counter; else null. */
    public synchronized CommandCodec.Command verifyCommand(String phoneId, String wire) {
        Phone p = phoneId == null ? null : phones.get(phoneId);
        CommandCodec.Command c = CommandCodec.decode(wire);
        if (p == null || c == null || !p.verifier.verify(c)) {
            return null;
        }
        save(); // the new counter must survive a restart
        return c;
    }

    public synchronized boolean forget(String phoneId) {
        boolean removed = phones.remove(phoneId) != null;
        if (removed) {
            save();
        }
        return removed;
    }

    public synchronized void forgetAll() {
        phones.clear();
        save();
    }

    /** When a phone was paired (epoch ms), or 0 for one that isn't. */
    public synchronized long pairedAt(String phoneId) {
        Phone p = phones.get(phoneId);
        return p == null ? 0 : p.pairedAt;
    }

    public synchronized List<String> phoneIds() {
        return Collections.unmodifiableList(new ArrayList<>(phones.keySet()));
    }

    /** HMAC(key, label) as lowercase hex: the read token ("read") and pairing proof ("pair|id"). */
    public static String token(byte[] key, String label) {
        return Hmac.hex(Hmac.sha256(key, label.getBytes(StandardCharsets.UTF_8)));
    }

    private void clearPending(boolean paired) {
        pendingPhone = null;
        pendingCode = null;
        pendingUntil = 0;
        if (listener != null) {
            listener.codeClosed(paired);
        }
    }

    private void save() {
        List<JsonObj> list = new ArrayList<>();
        for (Phone p : phones.values()) {
            list.add(new JsonObj().put("id", p.id).put("key", Hmac.hex(p.key))
                    .put("pairedAt", p.pairedAt).put("counter", p.verifier.lastCounter()));
        }
        store.write(new JsonObj().put("v", 1).put("phones", list).toString());
    }

    /** A damaged store forgets every phone (they pair again) rather than crashing the launcher. */
    private void load() {
        String data = store.read();
        if (data == null || data.isEmpty()) {
            return;
        }
        try {
            Object root = JsonLite.parse(data);
            for (Object o : (List<?>) ((Map<?, ?>) root).get("phones")) {
                Map<?, ?> m = (Map<?, ?>) o;
                String id = (String) m.get("id");
                String keyHex = (String) m.get("key");
                if (!validPhoneId(id) || keyHex == null || !HEX64.matcher(keyHex).matches()) {
                    continue;
                }
                byte[] key = new byte[32];
                for (int i = 0; i < 32; i++) {
                    key[i] = (byte) Integer.parseInt(keyHex.substring(2 * i, 2 * i + 2), 16);
                }
                long pairedAt = ((Number) m.get("pairedAt")).longValue();
                long counter = ((Number) m.get("counter")).longValue();
                phones.put(id, new Phone(id, key, pairedAt, counter));
            }
        } catch (RuntimeException e) {
            phones.clear();
        }
    }
}
