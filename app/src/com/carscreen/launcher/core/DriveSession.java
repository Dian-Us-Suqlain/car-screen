package com.carscreen.launcher.core;

/**
 * Tells the first radio open of each drive from the later ones. The head unit doesn't reboot when the
 * car is switched off: it suspends (on 2026-12-08 it showed 445 days of elapsed time against 40 days of
 * uptime). So a drive starts after a long <b>sleep</b>, measured as elapsedRealtime − uptimeMillis
 * (elapsed time counts sleep, uptime doesn't). No vendor broadcast is needed.
 *
 * <p>The caller saves {@link #lastSleepMs()} and passes it back in after a process restart, so Android
 * killing the launcher mid-drive doesn't count as a new drive (that would undo a station you picked).
 */
public final class DriveSession {

    /** A sleep at least this long since the last check means the car was switched off. */
    public static final long NEW_DRIVE_SLEEP_MS = 2 * 60 * 1000L;

    private long lastSleepMs;
    private long beforeLastMs;

    /** @param savedSleepMs {@link #lastSleepMs()} from before a restart, or -1 when there is none */
    public DriveSession(long savedSleepMs) {
        lastSleepMs = savedSleepMs;
        beforeLastMs = savedSleepMs;
    }

    /**
     * True when nothing was saved yet, after a reboot (the sleep total went backwards), and whenever the
     * unit has slept for at least {@link #NEW_DRIVE_SLEEP_MS} since the previous call.
     */
    public synchronized boolean takeFirstOpen(long elapsedMs, long uptimeMs) {
        long sleep = Math.max(0, elapsedMs - uptimeMs);
        boolean first = lastSleepMs < 0
                || sleep < lastSleepMs // the unit rebooted (sleep counts from 0 again): a new drive
                || sleep - lastSleepMs >= NEW_DRIVE_SLEEP_MS;
        beforeLastMs = lastSleepMs;
        lastSleepMs = sleep;
        return first;
    }

    /** Undoes the last {@link #takeFirstOpen}, when the tune it allowed couldn't be sent. */
    public synchronized void giveBack() {
        lastSleepMs = beforeLastMs;
    }

    public synchronized long lastSleepMs() {
        return lastSleepMs;
    }
}
