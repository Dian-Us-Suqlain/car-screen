package com.carscreen.launcher.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything a user can re-theme without touching code, read from assets/theme.json. Every key is
 * optional: missing or wrongly typed values keep the built-in default, and a file that doesn't parse
 * at all gives the full default theme, so a typo never stops the launcher from starting.
 */
public final class ThemeSpec {

    /** A neon accent pair plus the hue range the speed colour sweeps through. */
    public static final class Accent {
        public final String name;
        public final int accent, accent2, dayAccent, dayAccent2;
        public final double hueLow, hueHigh;

        public Accent(String name, int accent, int accent2, int dayAccent, int dayAccent2, double hueLow, double hueHigh) {
            this.name = name;
            this.accent = accent;
            this.accent2 = accent2;
            this.dayAccent = dayAccent;
            this.dayAccent2 = dayAccent2;
            this.hueLow = hueLow;
            this.hueHigh = hueHigh;
        }

        public int primary(boolean light) {
            return light ? dayAccent : accent;
        }

        public int secondary(boolean light) {
            return light ? dayAccent2 : accent2;
        }
    }

    public final Map<ThemePhase, Palette> palettes;
    public final Map<String, Accent> accents;
    public final String accentName;
    /** Speeds (km/h) where gears 2, 3, 4, 5 begin; 0 km/h is N. Strictly increasing. */
    public final int[] gearBands;
    public final int gearHysteresis;
    /** Speeds where CITY ends and CRUISE ends (HIGHWAY above). */
    public final int[] modeThresholds;
    /** Tile URL template with {z}, {x}, {y}. */
    public final String tileUrl;
    public final String tileAttribution;
    public final String cityName;
    public final double cityLat, cityLon;
    public final List<String> favourites;
    /** Apps page grid, in order: tile ids ("radio") or package names. Missing apps are skipped. */
    public final List<String> appGrid;
    /** Optional screen brightness (0..100) per phase; empty = don't touch brightness. */
    public final Map<ThemePhase, Integer> brightnessByPhase;
    /** Station the radio is tuned to on its first open from the launcher each drive; null = off ("" in theme.json). */
    public final RadioTune radioDefault;
    /** Non-null when the file had a problem; the defaults were used for the broken parts. */
    public final String warning;

    private ThemeSpec(Builder b) {
        palettes = Collections.unmodifiableMap(b.palettes);
        accents = Collections.unmodifiableMap(b.accents);
        accentName = b.accents.containsKey(b.accentName) ? b.accentName : b.accents.keySet().iterator().next();
        gearBands = b.gearBands.clone();
        gearHysteresis = b.gearHysteresis;
        modeThresholds = b.modeThresholds.clone();
        tileUrl = b.tileUrl;
        tileAttribution = b.tileAttribution;
        cityName = b.cityName;
        cityLat = b.cityLat;
        cityLon = b.cityLon;
        favourites = Collections.unmodifiableList(b.favourites);
        appGrid = Collections.unmodifiableList(b.appGrid);
        brightnessByPhase = Collections.unmodifiableMap(b.brightness);
        radioDefault = b.radioDefault;
        warning = b.warning;
    }

    public Accent accent() {
        return accents.get(accentName);
    }

    public Palette palette(ThemePhase p) {
        Palette x = palettes.get(p);
        return x != null ? x : Palette.builtIn(p);
    }

    public static ThemeSpec defaults() {
        return new Builder().build();
    }

    /** Parses theme.json text; never throws. */
    public static ThemeSpec parse(String json) {
        Builder b = new Builder();
        Object root;
        try {
            root = JsonLite.parse(json);
        } catch (JsonLite.ParseException e) {
            b.warning = "theme.json: " + e.getMessage() + " (using the built-in theme)";
            return b.build();
        }
        if (!(root instanceof Map)) {
            b.warning = "theme.json: top level must be an object (using the built-in theme)";
            return b.build();
        }
        Map<?, ?> m = (Map<?, ?>) root;

        Object acc = m.get("accents");
        if (acc instanceof Map && !((Map<?, ?>) acc).isEmpty()) {
            Map<String, Accent> parsed = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) acc).entrySet()) {
                if (!(e.getValue() instanceof Map)) {
                    continue;
                }
                Map<?, ?> a = (Map<?, ?>) e.getValue();
                String name = String.valueOf(e.getKey());
                Accent base = b.accents.containsKey(name) ? b.accents.get(name) : b.accents.get("Cyber");
                parsed.put(name, new Accent(name,
                        color(a.get("accent"), base.accent), color(a.get("accent2"), base.accent2),
                        color(a.get("dayAccent"), base.dayAccent), color(a.get("dayAccent2"), base.dayAccent2),
                        num(a.get("hueLow"), base.hueLow), num(a.get("hueHigh"), base.hueHigh)));
            }
            if (!parsed.isEmpty()) {
                b.accents = parsed;
            }
        }
        if (m.get("accent") instanceof String) {
            b.accentName = (String) m.get("accent");
        }

        Object pals = m.get("palettes");
        if (pals instanceof Map) {
            for (ThemePhase p : ThemePhase.values()) {
                Object o = ((Map<?, ?>) pals).get(p.name().toLowerCase());
                if (!(o instanceof Map)) {
                    continue;
                }
                Map<?, ?> pm = (Map<?, ?>) o;
                Palette cur = b.palettes.get(p);
                int[] cols = new int[Palette.KEYS.length];
                for (int i = 0; i < cols.length; i++) {
                    cols[i] = color(pm.get(Palette.KEYS[i]), cur.get(i));
                }
                boolean light = pm.get("light") instanceof Boolean ? (Boolean) pm.get("light") : cur.light;
                b.palettes.put(p, new Palette(cols, light));
            }
        }

        int[] bands = ints(m.get("gearBands"));
        if (bands != null && bands.length == 4 && increasing(bands) && bands[0] > 0) {
            b.gearBands = bands;
        }
        double hyst = num(m.get("gearHysteresis"), b.gearHysteresis);
        if (hyst >= 0 && hyst <= 10) {
            b.gearHysteresis = (int) hyst;
        }
        int[] modes = ints(m.get("modeThresholds"));
        if (modes != null && modes.length == 2 && increasing(modes) && modes[0] > 0) {
            b.modeThresholds = modes;
        }

        Object map = m.get("map");
        if (map instanceof Map) {
            Object url = ((Map<?, ?>) map).get("tileUrl");
            if (url instanceof String && ((String) url).startsWith("https://")
                    && ((String) url).contains("{z}") && ((String) url).contains("{x}") && ((String) url).contains("{y}")) {
                b.tileUrl = (String) url;
            }
            Object attr = ((Map<?, ?>) map).get("attribution");
            if (attr instanceof String) {
                b.tileAttribution = (String) attr;
            }
        }

        Object city = m.get("fallbackCity");
        if (city instanceof Map) {
            Map<?, ?> c = (Map<?, ?>) city;
            double lat = num(c.get("lat"), Double.NaN);
            double lon = num(c.get("lon"), Double.NaN);
            if (lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180) {
                b.cityLat = lat;
                b.cityLon = lon;
                b.cityName = c.get("name") instanceof String ? (String) c.get("name") : "";
            }
        }

        List<String> favs = strings(m.get("favourites"));
        if (favs != null) {
            b.favourites = favs;
        }
        List<String> grid = strings(m.get("apps"));
        if (grid != null) {
            b.appGrid = grid;
        }

        Object br = m.get("brightnessByPhase");
        if (br instanceof Map) {
            for (ThemePhase p : ThemePhase.values()) {
                double v = num(((Map<?, ?>) br).get(p.name().toLowerCase()), -1);
                if (v >= 0 && v <= 100) {
                    b.brightness.put(p, (int) v);
                }
            }
        }

        if (m.containsKey("radioDefault")) {
            Object radio = m.get("radioDefault");
            String s = radio instanceof String ? ((String) radio).trim() : null;
            if (radio == null || "".equals(s) || "off".equalsIgnoreCase(s)) {
                b.radioDefault = null; // null, "" or "off" turns the retune off
            } else if (s != null && RadioTune.parse(s) != null) {
                b.radioDefault = RadioTune.parse(s);
            } else {
                b.warning = "theme.json: radioDefault " + radio + " isn't a station like \"FM 106.2\" or \"AM 999\"; using "
                        + b.radioDefault;
            }
        }
        return b.build();
    }

    /** The strings in a JSON list, or null when it isn't a list. */
    private static List<String> strings(Object o) {
        if (!(o instanceof List)) {
            return null;
        }
        List<String> out = new ArrayList<>();
        for (Object e : (List<?>) o) {
            if (e instanceof String) {
                out.add((String) e);
            }
        }
        return out;
    }

    private static int color(Object o, int fallback) {
        return o instanceof String ? NeonColor.parse((String) o, fallback) : fallback;
    }

    private static double num(Object o, double fallback) {
        return o instanceof Double ? (Double) o : fallback;
    }

    private static int[] ints(Object o) {
        if (!(o instanceof List)) {
            return null;
        }
        List<?> l = (List<?>) o;
        int[] r = new int[l.size()];
        for (int i = 0; i < r.length; i++) {
            if (!(l.get(i) instanceof Double)) {
                return null;
            }
            r[i] = (int) Math.round((Double) l.get(i));
        }
        return r;
    }

    private static boolean increasing(int[] a) {
        for (int i = 1; i < a.length; i++) {
            if (a[i] <= a[i - 1]) {
                return false;
            }
        }
        return true;
    }

    private static final class Builder {
        Map<ThemePhase, Palette> palettes = new EnumMap<>(ThemePhase.class);
        Map<String, Accent> accents = new LinkedHashMap<>();
        String accentName = "Cyber";
        int[] gearBands = {10, 30, 50, 86};
        int gearHysteresis = 3;
        int[] modeThresholds = {40, 80};
        String tileUrl = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
        String tileAttribution = "© OpenStreetMap contributors";
        String cityName = "Lahore";
        double cityLat = 31.5204;
        double cityLon = 74.3587;
        List<String> favourites = new ArrayList<>(java.util.Arrays.asList("maps", "youtube", "spotify", "carplay"));
        List<String> appGrid = new ArrayList<>(java.util.Arrays.asList("btmusic", "radio", "phone", "music", "settings"));
        Map<ThemePhase, Integer> brightness = new EnumMap<>(ThemePhase.class);
        RadioTune radioDefault = RadioTune.parse("FM 106.2");
        String warning;

        Builder() {
            for (ThemePhase p : ThemePhase.values()) {
                palettes.put(p, Palette.builtIn(p));
            }
            accents.put("Cyber", new Accent("Cyber", 0xFF00E5FF, 0xFFFF2E97, 0xFF007A94, 0xFFC8006A, 188, 322));
            accents.put("Acid", new Accent("Acid", 0xFF3DFFA2, 0xFFB26BFF, 0xFF007F55, 0xFF7B35D9, 152, 282));
            accents.put("Ember", new Accent("Ember", 0xFFFFB020, 0xFFFF3B6B, 0xFF9A5A00, 0xFFC81848, 40, -12));
        }

        ThemeSpec build() {
            return new ThemeSpec(this);
        }
    }
}
