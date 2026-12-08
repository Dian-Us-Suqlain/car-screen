package com.carscreen.launcher.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The phone remote's state format, in one place: the launcher (RemoteHub) and the Mac dev server's
 * fake car both build their {@link RemoteState} through these, so the phone always sees the same
 * shape. Unknown or missing values are null, never invented.
 */
public final class RemoteSections {

    public static final String NOW_PLAYING = "nowPlaying";
    public static final String VOLUME = "volume";
    public static final String SCREEN = "screen";
    public static final String DRIVE = "drive";
    public static final String SOURCES = "sources";
    public static final String APPS = "apps";

    private RemoteSections() {
    }

    /** A playing (or paused) track; {@link #nothingPlaying()} when there's none. */
    public static final class Track {
        public String title;
        public String artist;
        /** What's playing it, as the car shows it: "Spotify · this screen", "Bluetooth · iPhone". */
        public String source;
        public String pkg;
        public long positionMs;
        /** When positionMs was true, by the car's clock (epoch ms); 0 = unknown (the phone then counts from arrival). */
        public long positionAt;
        public long durationMs;
        public boolean playing;
        public boolean canSeek;
        /** "on"/"off", or null when the app doesn't offer it. */
        public String shuffle;
        /** "off"/"all"/"one", or null when the app doesn't offer it. */
        public String repeat;
        public List<String> upNext = new ArrayList<>();
        /** Changes whenever the album art changes, so the phone knows to fetch /api/art again. */
        public long artRev;
    }

    /** How far a reported position may drift from where it should be before it counts as a jump. */
    public static final long POSITION_SLACK_MS = 1500;

    /**
     * Keeps the last reported position when the track has simply played on, so the state doesn't
     * change (and nothing is sent) four times a second; the phone moves the position on itself. A
     * pause, seek, skip or new track still changes it.
     */
    public static void keepSteady(Track now, Track last) {
        if (now == null || last == null || last.positionAt <= 0 || now.positionAt <= 0
                || now.playing != last.playing || now.durationMs != last.durationMs
                || !java.util.Objects.equals(now.title, last.title) || !java.util.Objects.equals(now.pkg, last.pkg)) {
            return;
        }
        long expected = last.positionMs + (now.playing ? now.positionAt - last.positionAt : 0);
        if (Math.abs(now.positionMs - expected) <= POSITION_SLACK_MS) {
            now.positionMs = last.positionMs;
            now.positionAt = last.positionAt;
        }
    }

    public static JsonObj nowPlaying(Track t) {
        if (t == null) {
            return nothingPlaying();
        }
        List<String> next = t.upNext.size() > 5 ? t.upNext.subList(0, 5) : t.upNext;
        return new JsonObj()
                .put("active", true)
                .put("title", t.title)
                .put("artist", t.artist)
                .put("source", t.source)
                .put("pkg", t.pkg)
                .put("positionMs", Math.max(0, t.positionMs))
                .put("positionAt", t.positionAt > 0 ? (Object) t.positionAt : null)
                .put("durationMs", Math.max(0, t.durationMs))
                .put("playing", t.playing)
                .put("canSeek", t.canSeek && t.durationMs > 0)
                .put("shuffle", t.shuffle)
                .put("repeat", t.repeat)
                .put("upNext", next)
                .put("artRev", t.artRev);
    }

    public static JsonObj nothingPlaying() {
        return new JsonObj().put("active", false);
    }

    public static JsonObj volume(int level, int max, boolean muted) {
        return new JsonObj().put("level", Math.max(0, Math.min(level, max))).put("max", max).put("muted", muted);
    }

    /**
     * @param theme      what the owner chose: "auto" (follows the sun) or a fixed phase name
     * @param phase      the phase showing now (the phone takes its colours from it)
     * @param brightness the launcher window level 10–100, or null for "follow the screen's own level"
     */
    public static JsonObj screen(String page, String theme, ThemePhase phase, boolean nightMode, Integer brightness,
                                 boolean off) {
        return new JsonObj()
                .put("page", page)
                .put("theme", theme)
                .put("phase", phase == null ? null : phase.name().toLowerCase(java.util.Locale.ROOT))
                .put("nightMode", nightMode)
                .put("brightness", brightness)
                .put("screenOff", off);
    }

    /** Drive glance. speedKmh null = no GPS fix; weather fields null until the first report. */
    public static final class Drive {
        public Double speedKmh;
        public String gear;
        public String mode;
        public Double avgKmh;
        public Double maxKmh;
        public long tripSeconds;
        public String place;
        public Double tempC;
        public Integer weatherCode;
        public Boolean isDay;
    }

    public static JsonObj drive(Drive d) {
        return new JsonObj()
                .put("speedKmh", d.speedKmh == null ? null : (double) Math.round(d.speedKmh))
                .put("gear", d.gear)
                .put("mode", d.mode)
                .put("avgKmh", d.avgKmh == null ? null : (double) Math.round(d.avgKmh))
                .put("maxKmh", d.maxKmh == null ? null : (double) Math.round(d.maxKmh))
                .put("tripSeconds", d.tripSeconds)
                .put("place", d.place)
                .put("tempC", d.tempC == null ? null : (double) Math.round(d.tempC))
                .put("weatherCode", d.weatherCode)
                .put("isDay", d.isDay);
    }

    /** An id plus a display name. */
    public static JsonObj item(String id, String name) {
        return new JsonObj().put("id", id).put("name", name);
    }

    /** Sources (Bluetooth, Spotify…) with the active one, and sound presets with the current one. */
    public static JsonObj sources(List<JsonObj> sources, String activeSource, List<JsonObj> presets, String preset) {
        return new JsonObj()
                .put("list", sources)
                .put("active", activeSource)
                .put("presets", presets)
                .put("preset", preset);
    }

    /** Favourites first, then every other launchable app; icons come from /api/icon?id=. */
    public static JsonObj apps(List<JsonObj> favourites, List<JsonObj> all) {
        return new JsonObj().put("favourites", favourites).put("all", all);
    }
}
