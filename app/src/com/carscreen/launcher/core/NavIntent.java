package com.carscreen.launcher.core;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns what the phone sends with "Send to car" (typed text, coordinates, or a Google or Apple Maps
 * link) into something Maps on the unit can open. Pure, so it's tested on the Mac; the launcher
 * builds the Android intent from {@link Target}.
 */
public final class NavIntent {

    /** Where to go. {@link #uri} is for Google Maps; {@link #geoUri} is for any other maps app. */
    public static final class Target {
        public final String uri;
        public final String geoUri;
        /** True when {@link #uri} is a Google Maps web link (opened as a link, not as navigation). */
        public final boolean link;

        Target(String uri, String geoUri, boolean link) {
            this.uri = uri;
            this.geoUri = geoUri;
            this.link = link;
        }
    }

    private static final Pattern GOOGLE = Pattern.compile(
            "^(https?://)?(maps\\.app\\.goo\\.gl|goo\\.gl/maps|maps\\.google\\.[a-z.]+|(www\\.)?google\\.[a-z.]+/maps)(/|\\?|$).*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern APPLE = Pattern.compile("^(https?://)?maps\\.apple\\.com(/|\\?|$).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern COORDS = Pattern.compile("^(-?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*(-?\\d{1,3}(?:\\.\\d+)?)$");

    private NavIntent() {
    }

    /** The target for the text, or null when there's nothing usable (empty, or only control characters). */
    public static Target parse(String text) {
        if (text == null) {
            return null;
        }
        String t = clean(text);
        if (t.isEmpty()) {
            return null;
        }
        if (GOOGLE.matcher(t).matches()) {
            String url = t.toLowerCase(Locale.ROOT).startsWith("http") ? t : "https://" + t;
            return new Target(url, "geo:0,0?q=" + encode(url), true);
        }
        if (APPLE.matcher(t).matches()) {
            int q = t.indexOf('?');
            if (q < 0) {
                return null;
            }
            Map<String, String> p = Router.parseQuery(t.substring(q + 1));
            String place = firstOf(p, "daddr", "ll", "q", "address");
            return place == null ? null : parse(place);
        }
        Matcher m = COORDS.matcher(t);
        if (m.matches()) {
            double lat = Double.parseDouble(m.group(1));
            double lon = Double.parseDouble(m.group(2));
            if (Math.abs(lat) <= 90 && Math.abs(lon) <= 180) {
                String ll = m.group(1) + "," + m.group(2);
                return new Target("google.navigation:q=" + ll, "geo:" + ll + "?q=" + ll, false);
            }
        }
        return new Target("google.navigation:q=" + encode(t), "geo:0,0?q=" + encode(t), false);
    }

    /** One line, no control characters, single spaces. */
    static String clean(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(Character.isISOControl(c) ? ' ' : c);
        }
        return b.toString().trim().replaceAll("\\s+", " ");
    }

    private static String firstOf(Map<String, String> p, String... keys) {
        for (String k : keys) {
            String v = p.get(k);
            if (v != null && !clean(v).isEmpty()) {
                return v;
            }
        }
        return null;
    }

    /** Percent-encodes UTF-8 (spaces as %20, as Android's Uri.encode does), keeping commas for coordinates. */
    static String encode(String s) {
        StringBuilder b = new StringBuilder();
        for (byte x : s.getBytes(StandardCharsets.UTF_8)) {
            int c = x & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~' || c == ',') {
                b.append((char) c);
            } else {
                b.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 15, 16)));
            }
        }
        return b.toString();
    }
}
