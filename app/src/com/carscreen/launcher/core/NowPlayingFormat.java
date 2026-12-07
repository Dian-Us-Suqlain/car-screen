package com.carscreen.launcher.core;

/** Formats now-playing metadata into one line. Pure so it can be unit-tested on the Mac. */
public final class NowPlayingFormat {
    public static final String NOTHING = "Nothing playing";

    private NowPlayingFormat() {
    }

    public static String line(String title, String artist) {
        String t = clean(title);
        String a = clean(artist);
        if (t.isEmpty() && a.isEmpty()) {
            return NOTHING;
        }
        if (a.isEmpty()) {
            return t;
        }
        if (t.isEmpty()) {
            return a;
        }
        return t + "  —  " + a;
    }

    public static boolean isNothing(String title, String artist) {
        return clean(title).isEmpty() && clean(artist).isEmpty();
    }

    private static String clean(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.equalsIgnoreCase("null") ? "" : t;
    }
}
