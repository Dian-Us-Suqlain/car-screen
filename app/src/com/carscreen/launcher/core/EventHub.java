package com.carscreen.launcher.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds the latest {@link RemoteState} and fans out change-only updates to the phones listening on
 * the event stream. Thread-safe. Sinks must not block: the HTTP side queues each message and writes
 * it on the stream's own thread, so a phone on a weak link can't stall the launcher that publishes.
 */
public final class EventHub {

    /** One listening phone. */
    public interface Sink {
        /** Queue an event (event "state" or "diff"), or a keep-alive when event is null. False = drop me. */
        boolean offer(String event, String data);

        /** Called once when the hub drops the sink; must unblock any pending write. */
        void close();
    }

    /** At most this many phones listen at once; the server has one thread per stream. */
    public static final int MAX_STREAMS = 3;

    /** Whether a stream's key (the phone's read token) may still read; the hub drops it when not. */
    public interface Gate {
        boolean allowed(String key);
    }

    private final List<Sink> sinks = new ArrayList<>();
    /** The key each sink was opened with (null when none), at the same index as {@link #sinks}. */
    private final List<String> keys = new ArrayList<>();
    private Gate gate;
    private RemoteState last;
    private long rev;

    /**
     * Adds a listener and queues the full snapshot for it (when there is one). False when full or the
     * first offer fails; the caller then answers 503 or closes.
     */
    public synchronized boolean subscribe(Sink s) {
        return subscribe(s, null);
    }

    /**
     * As {@link #subscribe(Sink)}, for one phone's stream. A phone that opens a new stream replaces
     * its old one: a stream whose phone vanished without closing it (Wi-Fi dropped, app killed)
     * would otherwise hold a place until a write fails, which can take minutes.
     */
    public synchronized boolean subscribe(Sink s, String key) {
        if (key != null) {
            for (int i = sinks.size() - 1; i >= 0; i--) {
                if (key.equals(keys.get(i))) {
                    drop(i);
                }
            }
        }
        if (sinks.size() >= MAX_STREAMS) {
            return false;
        }
        if (last != null && !s.offer("state", stamp(last.toJson(rev)))) {
            return false;
        }
        sinks.add(s);
        keys.add(key);
        return true;
    }

    public synchronized void unsubscribe(Sink s) {
        int i = sinks.indexOf(s);
        if (i >= 0) {
            sinks.remove(i);
            keys.remove(i);
        }
    }

    /** Checked before every message: a forgotten phone's stream is closed at the next one. */
    public synchronized void setGate(Gate g) {
        gate = g;
    }

    /** Closes the streams the gate no longer allows, now (after a phone is forgotten). */
    public synchronized void recheck() {
        for (int i = sinks.size() - 1; i >= 0; i--) {
            if (!allowed(i)) {
                drop(i);
            }
        }
    }

    public synchronized int streams() {
        return sinks.size();
    }

    public synchronized long rev() {
        return rev;
    }

    /** The full snapshot for GET /api/state, or null before the first publish. */
    public synchronized String snapshotJson() {
        return last == null ? null : stamp(last.toJson(rev));
    }

    /** Publishes a new state; listeners get only the changed sections. Returns the (maybe new) rev. */
    public synchronized long publish(RemoteState s) {
        String diff = s.diffJson(last, rev + 1);
        if (diff == null) {
            return rev;
        }
        rev++;
        last = s;
        send("diff", stamp(diff));
        return rev;
    }

    /** Keep-alive so phones and proxies don't time the stream out; also finds dead sinks. */
    public synchronized void heartbeat() {
        send(null, null);
    }

    /** Drops every listener (server stopping). */
    public synchronized void closeAll() {
        for (Sink s : sinks) {
            s.close();
        }
        sinks.clear();
        keys.clear();
    }

    /**
     * Adds the car's clock ("now", epoch ms) to a message, so the phone can tell how old a reported
     * track position is (see {@link RemoteSections.Track#positionAt}) whatever its own clock says.
     */
    private static String stamp(String json) {
        return json.substring(0, json.length() - 1) + ",\"now\":" + System.currentTimeMillis() + "}";
    }

    private void send(String event, String data) {
        for (int i = sinks.size() - 1; i >= 0; i--) {
            if (!allowed(i) || !sinks.get(i).offer(event, data)) {
                drop(i);
            }
        }
    }

    private boolean allowed(int i) {
        String key = keys.get(i);
        return key == null || gate == null || gate.allowed(key);
    }

    private void drop(int i) {
        Sink s = sinks.remove(i);
        keys.remove(i);
        s.close();
    }
}
