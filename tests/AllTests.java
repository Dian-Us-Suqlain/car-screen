package com.carscreen.launcher.tests;

import com.carscreen.launcher.core.AppPicker;
import com.carscreen.launcher.core.CommandCodec;
import com.carscreen.launcher.core.ScreenLight;
import com.carscreen.launcher.core.Hmac;
import com.carscreen.launcher.core.HttpServer;
import com.carscreen.launcher.core.MapMath;
import com.carscreen.launcher.core.NowPlayingFormat;
import com.carscreen.launcher.core.Pairing;
import com.carscreen.launcher.core.Router;
import com.carscreen.launcher.core.Theme;
import com.carscreen.launcher.core.JsonLite;
import com.carscreen.launcher.core.GearEstimator;
import com.carscreen.launcher.core.SpeedFilter;
import com.carscreen.launcher.core.Spectrum;
import com.carscreen.launcher.core.TripStats;
import com.carscreen.launcher.core.Weather;
import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.SunTimes;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.core.ThemeSpec;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Mac-side tests for the launcher's pure-Java core (no JUnit, so nothing to download). */
public final class AllTests {
    private static int passed;
    private static int failed;

    private static void check(boolean cond, String name) {
        if (cond) {
            passed++;
            System.out.println("PASS " + name);
        } else {
            failed++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(double a, double b, double eps) {
        return Math.abs(a - b) <= eps;
    }

    static final class FakeActions implements Router.Actions {
        final List<String> calls = new ArrayList<>();
        boolean result = true;

        public boolean launch(String t) {
            calls.add("launch:" + t);
            return result;
        }

        public boolean mediaKey(String k) {
            calls.add("key:" + k);
            return result;
        }

        public boolean volume(String d) {
            calls.add("vol:" + d);
            return result;
        }

        public String statusJson() {
            return "{\"ok\":true,\"version\":\"test\",\"overlay\":false}";
        }
    }

    private static String body(Router.Response r) {
        return new String(r.body, StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws Exception {
        String html = args.length > 0
                ? new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8)
                : "<html>test</html>";
        mapMath();
        theme();
        sun();
        phases();
        json();
        colors();
        themeSpec();
        gear();
        speed();
        trip();
        spectrum();
        weather();
        appsPage();
        nowPlaying();
        protocol();
        router(html);
        server(html);
        remotePage(html);
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void mapMath() {
        check(near(MapMath.lonToTileX(0, 1), 1.0, 1e-9), "map: Greenwich is the middle column at zoom 1");
        check(near(MapMath.lonToTileX(-180, 3), 0.0, 1e-9), "map: -180 longitude is column 0");
        check(near(MapMath.latToTileY(0, 1), 1.0, 1e-9), "map: equator is the middle row at zoom 1");
        check(near(MapMath.latToTileY(MapMath.MAX_LAT, 0), 0.0, 1e-6), "map: Mercator top edge is row 0");
        check(!Double.isNaN(MapMath.latToTileY(90, 5)), "map: the pole is clamped, not NaN");
        check(near(MapMath.distanceMeters(0, 0, 1, 0), 111194.93, 1.0), "map: one degree of latitude is about 111.19 km");
        check(near(MapMath.distanceMeters(31.52, 74.35, 31.52, 74.35), 0.0, 1e-9), "map: same point is 0 m apart");
        double x = MapMath.lonToTileX(74.3587, 16);
        check(x > 0 && x < (1 << 16), "map: Lahore falls inside the zoom-16 grid");
    }

    // ---------------------------------------------------------------- Apps page

    private static void appsPage() {
        // Installed: maps (by id or its package), radio, settings, chrome, a, b, c. Not installed: youtube, spotify.
        final Map<String, String> installed = new java.util.HashMap<>();
        installed.put("maps", "gmaps");
        installed.put("com.google.android.apps.maps", "gmaps");
        installed.put("radio", "fm");
        installed.put("settings", "set");
        installed.put("com.android.chrome", "chrome");
        installed.put("a", "a");
        installed.put("b", "b");
        installed.put("c", "c");
        AppPicker.Resolver r = new AppPicker.Resolver() {
            public String resolve(String key) {
                return installed.get(key);
            }
        };
        List<String> favs = java.util.Arrays.asList("maps", "youtube", "spotify", "radio");
        List<String> grid = java.util.Arrays.asList("com.google.android.apps.maps", "settings", "com.android.chrome", "nope");
        List<String> others = java.util.Arrays.asList("a", "b", "c", "settings");

        AppPicker.Picked p = AppPicker.pick(favs, grid, others, r, 4, 3);
        check(p.favourites.equals(java.util.Arrays.asList("maps", "radio", "settings", "com.android.chrome")),
                "apps: missing favourites are skipped and refilled from the grid list, in order");
        check(p.grid.equals(java.util.Arrays.asList("a", "b", "c")),
                "apps: the same app (maps by id and by package) shows once; others fill the grid");
        AppPicker.Picked small = AppPicker.pick(favs, grid, java.util.Collections.<String>emptyList(), r, 4, 11);
        check(small.favourites.size() == 4 && small.grid.isEmpty(), "apps: few apps installed: favourites first, grid may be empty");
        AppPicker.Picked full = AppPicker.pick(java.util.Arrays.asList("a"), grid, others, r, 1, 2);
        check(full.favourites.equals(java.util.Arrays.asList("a")) && full.grid.equals(java.util.Arrays.asList("com.google.android.apps.maps", "settings")),
                "apps: stops when every slot is full");

        ThemeSpec spec = ThemeSpec.parse("{\"apps\": [\"radio\", 7, \"com.android.chrome\"]}");
        check(spec.appGrid.equals(java.util.Arrays.asList("radio", "com.android.chrome")), "spec: apps grid list (non-strings ignored)");
        check(ThemeSpec.parse("{}").appGrid.contains("btmusic"), "spec: built-in apps grid when theme.json has none");

        // Screen light: no override until something asks for one.
        java.util.EnumMap<ThemePhase, Integer> auto = new java.util.EnumMap<>(ThemePhase.class);
        ScreenLight none = new ScreenLight(auto);
        none.onSunPhase(ThemePhase.DAY, 100);
        check(none.window(0.5f) == ScreenLight.SYSTEM, "light: follows the system by default");
        none.setManual(0.02f);
        check(near(none.window(0.5f), ScreenLight.MIN_MANUAL, 1e-6), "light: slider can't go below the minimum");

        auto.put(ThemePhase.DAY, 90);
        auto.put(ThemePhase.NIGHT, 35);
        ScreenLight l = new ScreenLight(auto);
        l.onSunPhase(ThemePhase.DAY, 100);
        check(near(l.window(0.5f), 0.90, 1e-6), "light: auto level for the phase");
        l.setManual(0.6f);
        l.onSunPhase(ThemePhase.DAY, 100);
        check(near(l.window(0.5f), 0.60, 1e-6), "light: manual level holds within a phase");
        l.onSunPhase(ThemePhase.DUSK, 100);
        check(near(l.window(0.5f), 0.60, 1e-6), "light: a phase without an auto level keeps the manual one");
        l.onSunPhase(ThemePhase.NIGHT, 100);
        check(near(l.window(0.5f), 0.35, 1e-6), "light: a phase with an auto level replaces the manual one");

        l.setNight(true, 100);
        check(near(l.window(0.5f), 0.25, 1e-6) && l.night(), "light: night mode caps brightness");
        l.setOff(true);
        check(near(l.window(0.5f), ScreenLight.OFF, 1e-6), "light: screen off is the dimmest level");
        l.setOff(false);
        check(!l.onSunPhase(ThemePhase.NIGHT, 100) && l.night(), "light: night mode holds through the night");
        check(l.onSunPhase(ThemePhase.DAWN, 100) && !l.night(), "light: night mode ends in the morning");

        ScreenLight noon = new ScreenLight(null);
        noon.onSunPhase(ThemePhase.DAY, 100);
        noon.setNight(true, 100);
        check(near(noon.window(0.5f), ScreenLight.NIGHT_CAP, 1e-6), "light: night mode with no other level uses the cap");
        check(!noon.onSunPhase(ThemePhase.DAY, 100) && noon.night(), "light: night mode turned on at noon doesn't end the same day");
        noon.onSunPhase(ThemePhase.DUSK, 100);
        check(noon.onSunPhase(ThemePhase.DAWN, 100) && !noon.night(), "light: ... it ends the next morning");
        noon.setNight(true, 100);
        noon.setNight(false, 100);
        check(noon.window(0.5f) == ScreenLight.SYSTEM, "light: tapping night mode off restores the level");

        // The launcher wasn't on screen all evening: night mode still ends the next morning.
        ScreenLight away = new ScreenLight(null);
        away.onSunPhase(ThemePhase.DAY, 100);
        away.setNight(true, 100);
        check(away.onSunPhase(ThemePhase.DAY, 101) && !away.night(), "light: night mode ends the next day even if the evening was missed");
        // Night mode never brightens a screen that is already dimmer than its cap.
        ScreenLight dim = new ScreenLight(null);
        dim.onSunPhase(ThemePhase.NIGHT, 100);
        dim.setNight(true, 100);
        check(dim.window(0.10f) == ScreenLight.SYSTEM, "light: night mode leaves a dimmer system level alone");
        check(near(dim.window(0.80f), ScreenLight.NIGHT_CAP, 1e-6), "light: night mode caps a brighter system level");
    }

    private static void theme() {
        check(Theme.isNight(19) && Theme.isNight(23) && Theme.isNight(0) && Theme.isNight(6),
                "theme: 19:00–06:59 is night");
        check(!Theme.isNight(7) && !Theme.isNight(12) && !Theme.isNight(18),
                "theme: 07:00–18:59 is day");
        check(!Theme.isNight(18) && Theme.isNight(19), "theme: day flips to night at 19:00");
        check(Theme.isNight(6) && !Theme.isNight(7), "theme: night flips to day at 07:00");
        check(Theme.isNight(-1) == Theme.isNight(23), "theme: hour wraps (-1 == 23)");
        check(Theme.minutesUntilSwitch(6, 30) == 30, "theme: 06:30 -> 30 min to day");
        check(Theme.minutesUntilSwitch(18, 0) == 60, "theme: 18:00 -> 60 min to night");
        check(Theme.minutesUntilSwitch(19, 0) == 12 * 60, "theme: 19:00 -> 12 h to next day");
        int m = Theme.minutesUntilSwitch(3, 15);
        check(m > 0 && m <= 720, "theme: minutes-until-switch stays in 1..720");
    }

    // ---------------------------------------------------------------- neon theme engine

    private static final int PKT = 300;

    private static void sun() {
        int doy = SunTimes.dayOfYear(2026, 12, 6);
        check(doy == 340, "sun: 6 Dec 2026 is day 340");
        check(SunTimes.dayOfYear(2024, 3, 1) == 61 && SunTimes.dayOfYear(2026, 3, 1) == 60, "sun: leap years add a day after Feb");
        SunTimes lhr = SunTimes.compute(31.5204, 74.3587, doy, PKT);
        check(near(lhr.rise, 6 * 60 + 47, 2), "sun: Lahore sunrise 6 Dec ~06:47 PKT (" + ThemePhase.clock(lhr.rise) + ")");
        check(near(lhr.set, 16 * 60 + 59, 2), "sun: Lahore sunset 6 Dec ~16:59 PKT (" + ThemePhase.clock(lhr.set) + ")");
        SunTimes june = SunTimes.compute(31.5204, 74.3587, SunTimes.dayOfYear(2026, 6, 21), PKT);
        check(near(june.rise, 4 * 60 + 59, 3) && near(june.set, 19 * 60 + 9, 3), "sun: Lahore 21 Jun ~04:59 / ~19:09");
        SunTimes lon = SunTimes.compute(51.5074, -0.1278, SunTimes.dayOfYear(2026, 12, 21), 0);
        check(near(lon.rise, 8 * 60 + 4, 3) && near(lon.set, 15 * 60 + 54, 3), "sun: London 21 Dec ~08:04 / ~15:54 GMT");
        SunTimes tromsoSummer = SunTimes.compute(69.6492, 18.9553, SunTimes.dayOfYear(2026, 6, 21), 120);
        check(tromsoSummer.polarDay && !tromsoSummer.polarNight && Double.isNaN(tromsoSummer.rise), "sun: Tromsø midsummer is polar day");
        SunTimes tromsoWinter = SunTimes.compute(69.6492, 18.9553, SunTimes.dayOfYear(2026, 12, 21), 60);
        check(tromsoWinter.polarNight, "sun: Tromsø midwinter is polar night");
    }

    private static void phases() {
        SunTimes s = SunTimes.compute(31.5204, 74.3587, 340, PKT);
        int rise = (int) Math.round(s.rise);
        int set = (int) Math.round(s.set);
        check(ThemePhase.of(rise - 46, s) == ThemePhase.NIGHT && ThemePhase.of(rise - 44, s) == ThemePhase.DAWN, "phase: dawn starts 45 min before sunrise");
        check(ThemePhase.of(rise + 29, s) == ThemePhase.DAWN && ThemePhase.of(rise + 31, s) == ThemePhase.DAY, "phase: day starts 30 min after sunrise");
        check(ThemePhase.of(set - 46, s) == ThemePhase.DAY && ThemePhase.of(set - 44, s) == ThemePhase.DUSK, "phase: dusk starts 45 min before sunset");
        check(ThemePhase.of(set + 29, s) == ThemePhase.DUSK && ThemePhase.of(set + 31, s) == ThemePhase.NIGHT, "phase: night starts 30 min after sunset");
        check(ThemePhase.of(0, s) == ThemePhase.NIGHT && ThemePhase.of(12 * 60, s) == ThemePhase.DAY, "phase: midnight night, noon day");
        int at = 23 * 60;
        int until = ThemePhase.minutesUntilNextSwitch(at, s);
        check(until > 0 && ThemePhase.of((at + until) % 1440, s) == ThemePhase.DAWN
                && ThemePhase.of((at + until - 1) % 1440, s) == ThemePhase.NIGHT, "phase: next switch from 23:00 crosses midnight into dawn");
        int noon = 12 * 60;
        int u2 = ThemePhase.minutesUntilNextSwitch(noon, s);
        check(ThemePhase.of(noon + u2, s) == ThemePhase.DUSK && ThemePhase.of(noon + u2 - 1, s) == ThemePhase.DAY, "phase: next switch from noon is dusk");
        SunTimes polar = SunTimes.compute(69.6492, 18.9553, SunTimes.dayOfYear(2026, 6, 21), 120);
        check(ThemePhase.of(0, polar) == ThemePhase.DAY && ThemePhase.minutesUntilNextSwitch(600, polar) == 840, "phase: polar day stays day, rechecks at midnight");
        check(ThemePhase.parse("Dusk") == ThemePhase.DUSK && ThemePhase.parse("auto") == null && ThemePhase.parse(null) == null, "phase: parse names, auto is null");
        check("6:47 AM".equals(ThemePhase.clock(407)) && "12:00 PM".equals(ThemePhase.clock(720))
                && "12:05 AM".equals(ThemePhase.clock(5)) && "4:59 PM".equals(ThemePhase.clock(1019)), "phase: 12-hour clock text");
    }

    private static void json() {
        Object o = JsonLite.parse("{\"a\": [1, -2.5, 3e2, true, false, null], \"b\": {\"c\": \"x\\\"y\\u00e9\\n\"}}");
        Map<?, ?> m = (Map<?, ?>) o;
        List<?> a = (List<?>) m.get("a");
        check(a.size() == 6 && ((Double) a.get(0)) == 1.0 && ((Double) a.get(1)) == -2.5 && ((Double) a.get(2)) == 300.0,
                "json: numbers incl. negative and exponent");
        check(Boolean.TRUE.equals(a.get(3)) && Boolean.FALSE.equals(a.get(4)) && a.get(5) == null, "json: true/false/null");
        check("x\"y\u00e9\n".equals(((Map<?, ?>) m.get("b")).get("c")), "json: escapes incl. \\u");
        check(((Map<?, ?>) JsonLite.parse(" { } ")).isEmpty() && ((List<?>) JsonLite.parse("[]")).isEmpty(), "json: empty object and array");
        String[] bad = {"", "{", "{\"a\" 1}", "[1,]", "{\"a\":1,}", "tru", "\"open", "01x", "{} x", "\"\\q\""};
        int rejected = 0;
        for (String b : bad) {
            try {
                JsonLite.parse(b);
            } catch (JsonLite.ParseException e) {
                rejected++;
            }
        }
        check(rejected == bad.length, "json: malformed inputs are rejected (" + rejected + "/" + bad.length + ")");
        try {
            JsonLite.parse("{\"a\": @}");
            check(false, "json: error carries offset");
        } catch (JsonLite.ParseException e) {
            check(e.offset == 6, "json: error carries offset (" + e.offset + ")");
        }
    }

    private static void colors() {
        check(NeonColor.hsl(0, 1, 0.5) == 0xFFFF0000 && NeonColor.hsl(120, 1, 0.5) == 0xFF00FF00
                && NeonColor.hsl(240, 1, 0.5) == 0xFF0000FF, "color: hsl primaries");
        check(NeonColor.hsl(-12, 1, 0.5) == NeonColor.hsl(348, 1, 0.5), "color: negative hue wraps (Ember)");
        check(NeonColor.lerp(0xFF000000, 0xFFFFFFFF, 0f) == 0xFF000000 && NeonColor.lerp(0xFF000000, 0xFFFFFFFF, 1f) == 0xFFFFFFFF
                && NeonColor.lerp(0x00000000, 0xFFFFFFFF, 0.5f) == 0x80808080, "color: lerp ends and midpoint (alpha too)");
        check(NeonColor.parse("#00E5FF", 0) == 0xFF00E5FF && NeonColor.parse("#05060AE6", 0) == 0xE605060A
                && NeonColor.parse("red", 7) == 7 && NeonColor.parse("#12345", 7) == 7, "color: parse #RRGGBB and CSS #RRGGBBAA");
        check(NeonColor.speedColor(188, 322, 0, false) == NeonColor.hsl(188, 1, 0.6)
                && NeonColor.speedColor(188, 322, 500, false) == NeonColor.hsl(322, 1, 0.6), "color: speed colour clamps to the hue range");
        check(NeonColor.speedColor(188, 322, 0, true) == NeonColor.hsl(188, 0.9, 0.4), "color: day speed colour is deeper");
        Palette mid = Palette.lerp(Palette.NIGHT, Palette.DAY, 0.5f);
        check(!Palette.lerp(Palette.NIGHT, Palette.DAY, 0.49f).light && mid.light
                && mid.get(Palette.BG) == NeonColor.lerp(0xFF05060A, 0xFFEEF1F6, 0.5f), "color: palette blend and light flip");
    }

    private static void themeSpec() throws IOException {
        ThemeSpec d = ThemeSpec.defaults();
        check("Cyber".equals(d.accentName) && d.accents.size() == 3 && d.warning == null, "spec: defaults Cyber + 3 accents");
        check(java.util.Arrays.equals(d.gearBands, new int[]{10, 25, 40, 60}) && d.gearHysteresis == 3, "spec: default gear bands");
        String file = new String(Files.readAllBytes(Paths.get("app/assets/theme.json")), StandardCharsets.UTF_8);
        ThemeSpec f = ThemeSpec.parse(file);
        boolean same = f.warning == null;
        for (ThemePhase p : ThemePhase.values()) {
            for (int i = 0; i < Palette.KEYS.length; i++) {
                same &= f.palette(p).get(i) == Palette.builtIn(p).get(i);
            }
            same &= f.palette(p).light == Palette.builtIn(p).light;
        }
        check(same, "spec: shipped theme.json parses and matches the built-in palettes");
        check(f.accent().accent == 0xFF00E5FF && f.accents.get("Ember").hueHigh == -12, "spec: theme.json accents");
        check(f.tileUrl.contains("{z}") && "Lahore".equals(f.cityName) && f.favourites.size() == 4
                        && Integer.valueOf(35).equals(f.brightnessByPhase.get(ThemePhase.NIGHT))
                        && Integer.valueOf(100).equals(f.brightnessByPhase.get(ThemePhase.DAY)),
                "spec: theme.json map, city, favourites, brightness");
        ThemeSpec empty = ThemeSpec.parse("{}");
        check(empty.warning == null && empty.palette(ThemePhase.DAY).get(Palette.BG) == 0xFFEEF1F6, "spec: {} gives all defaults");
        ThemeSpec broken = ThemeSpec.parse("{ not json");
        check(broken.warning != null && "Cyber".equals(broken.accentName), "spec: broken file falls back with a warning");
        ThemeSpec wrong = ThemeSpec.parse("{\"gearBands\": [30, 20, 40, 60], \"gearHysteresis\": \"x\", \"accent\": \"Nope\","
                + " \"map\": {\"tileUrl\": \"http://insecure/{z}/{x}/{y}\"}, \"fallbackCity\": {\"lat\": 200, \"lon\": 0},"
                + " \"palettes\": {\"night\": {\"bg\": \"#123456\", \"text\": 5}}}");
        check(wrong.gearBands[0] == 10 && wrong.gearHysteresis == 3 && "Cyber".equals(wrong.accentName)
                && wrong.tileUrl.startsWith("https://tile.openstreetmap.org") && "Lahore".equals(wrong.cityName),
                "spec: bad values keep defaults (bands, types, accent, http tiles, latitude)");
        check(wrong.palette(ThemePhase.NIGHT).get(Palette.BG) == 0xFF123456
                && wrong.palette(ThemePhase.NIGHT).get(Palette.TEXT) == Palette.NIGHT.get(Palette.TEXT), "spec: partial palette override");
        ThemeSpec custom = ThemeSpec.parse("{\"accent\": \"Acid\", \"gearBands\": [15, 30, 45, 65],"
                + " \"brightnessByPhase\": {\"night\": 35, \"day\": 90, \"dusk\": 140}}");
        check("Acid".equals(custom.accentName) && custom.gearBands[0] == 15 && custom.brightnessByPhase.get(ThemePhase.NIGHT) == 35
                && !custom.brightnessByPhase.containsKey(ThemePhase.DUSK), "spec: custom accent, bands, brightness (out of range ignored)");
    }

    // ---------------------------------------------------------------- drive page logic

    private static void gear() {
        GearEstimator g = new GearEstimator(new int[]{10, 25, 40, 60}, 3);
        check(g.rawGear(0) == 0 && g.rawGear(5) == 1 && g.rawGear(10) == 2 && g.rawGear(24.9) == 2 && g.rawGear(25) == 3
                && g.rawGear(39) == 3 && g.rawGear(40) == 4 && g.rawGear(59) == 4 && g.rawGear(60) == 5 && g.rawGear(140) == 5,
                "gear: band edges (N/<10/<25/<40/<60/60+)");
        check(g.update(0) == 0 && "N".equals(GearEstimator.label(0)) && "3".equals(GearEstimator.label(3)), "gear: parked is N");
        int[] up = {5, 12, 30, 45, 70};
        boolean ok = true;
        for (int i = 0; i < up.length; i++) {
            ok &= g.update(up[i]) == i + 1;
        }
        check(ok, "gear: accelerating through every band shifts up 1→5");
        check(g.update(58) == 5 && g.update(57.1) == 5 && g.update(56.9) == 4, "gear: 5→4 only below 60−3");
        GearEstimator h = new GearEstimator(new int[]{10, 25, 40, 60}, 3);
        h.update(26);
        boolean steady = true;
        for (double v : new double[]{24, 26, 23, 25.5, 22.5, 24.9}) {
            steady &= h.update(v) == 3;
        }
        check(steady, "gear: cruising around 25 stays in 3rd (no flicker)");
        check(h.update(21.9) == 2, "gear: drops to 2nd below 22");
        check(h.update(0) == 0 && h.update(30) == 3, "gear: from N it picks the band directly");
        GearEstimator s = new GearEstimator(new int[]{10, 25, 40, 60}, 3);
        s.update(22);
        check(s.shiftHint(22, true) && !s.shiftHint(22, false) && !s.shiftHint(20.5, true), "gear: SHIFT hint within 4 km/h while accelerating");
        s.update(70);
        check(!s.shiftHint(70, true), "gear: no hint in top gear");
        s.update(0);
        check(!s.shiftHint(0, true), "gear: no hint in neutral");
        int[] m = {40, 80};
        check("PARKED".equals(GearEstimator.mode(0, m)) && "CITY".equals(GearEstimator.mode(39, m))
                && "CRUISE".equals(GearEstimator.mode(40, m)) && "HIGHWAY".equals(GearEstimator.mode(80, m)), "gear: mode labels");
    }

    private static void speed() {
        SpeedFilter f = new SpeedFilter();
        check(f.displayAt(0) == 0 && f.isStale(0), "speed: no fix yet is 0 and stale");
        f.onFix(50 / 3.6, true, 5, 1000);
        check(near(f.displayAt(1000), 0, 1e-9) && near(f.displayAt(1500), 25, 1e-6) && near(f.displayAt(2000), 50, 1e-6),
                "speed: glides 0→50 over one second");
        check(f.accelerating(1500), "speed: accelerating while rising");
        f.onFix(60 / 3.6, true, 5, 2000);
        f.onFix(70 / 3.6, true, 5, 3000);
        check(near(f.target(3000), 60, 1e-6), "speed: 3-fix moving average (50,60,70 → 60)");
        check(!f.isStale(6900) && f.isStale(7001) && f.displayAt(7001) == 0, "speed: stale after 4 s without a fix → 0");
        SpeedFilter p = new SpeedFilter();
        p.onFix(2 / 3.6, true, 5, 0);
        check(p.target(0) == 0, "speed: crawl under 3 km/h shows 0");
        p.onFix(8 / 3.6, true, 80, 1000);
        check(p.target(1000) == 0, "speed: under 10 km/h with a poor (80 m) fix shows 0");
        p.onFix(8 / 3.6, true, 8, 2000);
        check(p.target(2000) > 0, "speed: same speed with a good fix counts");
        SpeedFilter stop = new SpeedFilter();
        stop.onFix(4 / 3.6, true, 5, 0);
        stop.onFix(5 / 3.6, true, 5, 1000);
        stop.onFix(0, true, 5, 2000);
        check(stop.target(2000) == 0, "speed: coming to a stop shows 0 at once");
        SpeedFilter ns = new SpeedFilter();
        ns.onFix(40 / 3.6, true, 5, 0);
        ns.onFix(0, false, 5, 1000);
        check(near(ns.target(1000), 40, 1e-6) && !ns.isStale(4500), "speed: a fix without speed keeps the value and isn't stale");
    }

    private static void spectrum() {
        float[] a = new float[Spectrum.BARS];
        Spectrum.simulate(1.234, "Flat", 0f, a);
        boolean floor = true;
        for (float v : a) floor &= v == Spectrum.FLOOR;
        check(floor, "spectrum: gain 0 leaves every bar at the floor");

        double period = 60.0 / 118;
        float[] onBeat = new float[Spectrum.BARS];
        float[] offBeat = new float[Spectrum.BARS];
        Spectrum.simulate(period * 10, "Flat", 1f, onBeat);
        Spectrum.simulate(period * 10.9, "Flat", 1f, offBeat);
        check(onBeat[0] > offBeat[0] + 0.3f, "spectrum: bass peaks on the beat (" + onBeat[0] + " vs " + offBeat[0] + ")");

        float[] flat = new float[Spectrum.BARS];
        float[] bass = new float[Spectrum.BARS];
        float[] vocal = new float[Spectrum.BARS];
        double t = period * 10.5;
        Spectrum.simulate(t, "Flat", 0.5f, flat);
        Spectrum.simulate(t, "Bass+", 0.5f, bass);
        Spectrum.simulate(t, "Vocal", 0.5f, vocal);
        check(bass[2] > flat[2] && bass[30] < flat[30], "spectrum: Bass+ lifts lows and trims mids");
        check(vocal[30] > flat[30] && vocal[2] < flat[2], "spectrum: Vocal lifts mids and trims lows");
        check(Spectrum.weights("nonsense") == Spectrum.weights("Flat"), "spectrum: unknown preset is Flat");

        int[] e = Spectrum.edges(2048);
        boolean ordered = e[0] == 1 && e[Spectrum.BARS] <= 1024;
        for (int k = 0; k < Spectrum.BARS; k++) ordered &= e[k + 1] > e[k];
        check(ordered, "spectrum: every bar owns at least one bin, in order");
        check(near(e[Spectrum.BARS] * 44100.0 / 2048, 16000, 50), "spectrum: bars reach ~16 kHz (" + e[Spectrum.BARS] + " bins)");
        check(e[1] == 2 && e[2] == 3, "spectrum: low bars step one bin at a time (no twins)");

        byte[] fft = new byte[2048];
        int bin = 80; // ~3.4 kHz
        fft[2 * bin] = 100;
        fft[2 * bin + 1] = 60;
        float[] out = new float[Spectrum.BARS];
        float peak = Spectrum.fromFft(fft, e, "Flat", null, out);
        int loudest = 0;
        for (int b = 1; b < Spectrum.BARS; b++) if (out[b] > out[loudest]) loudest = b;
        check(e[loudest] <= bin && bin < e[loudest + 1] && peak > 0.8f,
                "spectrum: a single tone lights the bar holding its bin (bar " + loudest + ", peak " + peak + ")");
        check(out[0] == Spectrum.FLOOR && out[Spectrum.BARS - 1] == Spectrum.FLOOR, "spectrum: other bars stay at the floor");
        check(Spectrum.fromFft(new byte[2048], e, "Flat", null, out) == Spectrum.FLOOR, "spectrum: silence has a floor peak");

        // AGC: a steady loud bass bar is pulled below full height once it has been loud a while;
        // a quiet bar whose reference is the minimum stays quiet.
        float[] agc = new float[Spectrum.BARS];
        byte[] low = new byte[2048];
        low[2] = 127;
        low[3] = 127;
        Spectrum.fromFft(low, e, "Flat", agc, out);
        float first = out[0];
        low[2] = 60;
        low[3] = 60;
        Spectrum.fromFft(low, e, "Flat", agc, out);
        check(first > 0.9f && out[0] < first - 0.15f, "agc: a quieter hit after a loud one shows lower (" + first + " → " + out[0] + ")");
        check(Spectrum.fromFft(new byte[2048], e, "Flat", agc, out) == Spectrum.FLOOR && out[10] == Spectrum.FLOOR, "agc: silence stays at the floor");

        float up = Spectrum.smooth(0.1f, 1f);
        float down = Spectrum.smooth(1f, 0f);
        check(near(up, 0.595, 1e-4) && near(down, 0.9, 1e-4), "spectrum: fast attack 0.55, slow decay 0.9");
        check(Spectrum.smooth(0f, 0f) == Spectrum.FLOOR, "spectrum: smoothing never goes below the floor");

        Spectrum.FallbackDetector d = new Spectrum.FallbackDetector();
        check(!d.update(true, 0f, 1000) && !d.update(true, 0f, 3900), "fallback: silent but inside the 3 s grace stays real");
        check(d.update(true, 0f, 4000), "fallback: 3 s of silence while playing switches to simulated");
        check(!d.update(true, 0.5f, 4100), "fallback: real sound switches straight back");
        check(!d.update(false, 0f, 20000), "fallback: paused never switches to simulated");
        check(!d.update(true, 0f, 21000) && d.update(true, 0f, 24000), "fallback: restarting playback gets a fresh grace");
    }

    private static void trip() {
        TripStats t = new TripStats();
        check(t.average() == 0 && t.max() == 0 && t.elapsedMs(5000) == 0, "trip: nothing before moving");
        long now = 0;
        for (int i = 0; i < 60; i++) {
            t.sample(60, now += 1000);
        }
        for (int i = 0; i < 60; i++) {
            t.sample(0, now += 1000);
        }
        for (int i = 0; i < 60; i++) {
            t.sample(30, now += 1000);
        }
        check(t.average() == 45, "trip: average ignores stopped time (60 and 30 → 45, got " + t.average() + ")");
        check(t.max() == 60, "trip: max");
        check(t.elapsedMs(now) == 179000, "trip: drive time includes stops (" + t.elapsedMs(now) + ")");
        t.sample(0, now + 10 * 60 * 1000L);
        t.sample(20, now + 40 * 60 * 1000L);
        check(t.max() == 20 && t.elapsedMs(now + 40 * 60 * 1000L) == 0, "trip: 30 min parked starts a new trip");
        check("0:00".equals(TripStats.clock(0)) && "2:05".equals(TripStats.clock(125000))
                && "1:00:09".equals(TripStats.clock(3609000)), "trip: clock text");
    }

    private static void weather() {
        String json = "{\"latitude\":31.5,\"current\":{\"time\":\"2026-12-06T22:30\",\"temperature_2m\":13.6,"
                + "\"weather_code\":0,\"wind_speed_10m\":7.9,\"relative_humidity_2m\":58,\"is_day\":0},"
                + "\"daily\":{\"time\":[\"2026-12-06\"],\"temperature_2m_max\":[22.4],\"temperature_2m_min\":[8.7]}}";
        Weather w = Weather.parse(json);
        check(w != null && near(w.temperature, 13.6, 1e-9) && w.code == 0 && !w.isDay && w.humidity == 58
                && near(w.high, 22.4, 1e-9) && near(w.low, 8.7, 1e-9) && near(w.windKmh, 7.9, 1e-9), "weather: parses Open-Meteo current + daily");
        check(Weather.parse("{\"current\":{\"weather_code\":3}}") == null && Weather.parse("nope") == null
                && Weather.parse("[]") == null, "weather: missing fields / bad JSON → null");
        Weather noDaily = Weather.parse("{\"current\":{\"temperature_2m\":20,\"weather_code\":61}}");
        check(noDaily != null && Double.isNaN(noDaily.high) && noDaily.isDay && noDaily.humidity == -1, "weather: optional fields default");
        check(Weather.query(31.52041, 74.35874).contains("latitude=31.520&longitude=74.359")
                && Weather.query(1, 2).contains("timezone=auto"), "weather: request query");
        check("moon_star".equals(Weather.icon(0, false)) && "sun".equals(Weather.icon(1, true)) && "cloud_moon".equals(Weather.icon(2, false))
                && "cloud_rain".equals(Weather.icon(81, true)) && "cloud_lightning".equals(Weather.icon(95, true))
                && "cloud_fog".equals(Weather.icon(45, true)) && "cloud_snow".equals(Weather.icon(73, true))
                && "cloud_drizzle".equals(Weather.icon(53, true)) && "cloud".equals(Weather.icon(3, true)), "weather: WMO code icons");
        check("Clear night".equals(Weather.describe(0, false)) && "Sunny".equals(Weather.describe(0, true))
                && "Heavy rain".equals(Weather.describe(65, true)) && "Thunderstorm".equals(Weather.describe(99, true))
                && "—".equals(Weather.describe(42, true)), "weather: WMO code words");
        java.io.File dir = new java.io.File("app/res/drawable");
        boolean all = true;
        for (int c : new int[]{0, 1, 2, 3, 45, 51, 61, 71, 95, 4}) {
            for (boolean d : new boolean[]{true, false}) {
                all &= new java.io.File(dir, "ic_l_" + Weather.icon(c, d) + ".xml").exists();
            }
        }
        check(all, "weather: every icon key has a drawable");
    }

    private static void nowPlaying() {
        check(NowPlayingFormat.line("Bohemian Rhapsody", "Queen").equals("Bohemian Rhapsody  —  Queen"),
                "nowplaying: title and artist joined");
        check(NowPlayingFormat.line("Track", "").equals("Track"), "nowplaying: title only");
        check(NowPlayingFormat.line("", "Artist").equals("Artist"), "nowplaying: artist only");
        check(NowPlayingFormat.line(null, null).equals(NowPlayingFormat.NOTHING), "nowplaying: nulls -> Nothing playing");
        check(NowPlayingFormat.line("  ", "null").equals(NowPlayingFormat.NOTHING),
                "nowplaying: blank and literal \"null\" treated as empty");
        check(NowPlayingFormat.isNothing(null, " ") && !NowPlayingFormat.isNothing("x", null),
                "nowplaying: isNothing");
    }

    /**
     * The pairing + signed-command protocol, proven against tests/vectors/protocol.json — the same
     * file the Swift side will assert against, so the two implementations cannot drift apart.
     */
    private static void protocol() throws Exception {
        String json;
        try {
            json = new String(Files.readAllBytes(Paths.get("tests/vectors/protocol.json")), StandardCharsets.UTF_8);
        } catch (IOException e) {
            check(false, "protocol: shared vectors tests/vectors/protocol.json present");
            return;
        }
        String code = field(json, "code");
        String screenId = field(json, "screenId");
        String phoneId = field(json, "phoneId");
        String keyHex = field(json, "key_hex");

        byte[] key = Pairing.deriveKey(code, screenId, phoneId);
        check(Hmac.hex(key).equals(keyHex), "protocol: HKDF key matches the shared (OpenSSL) vector");
        check(Pairing.salt(screenId, phoneId).equals(field(json, "salt")), "protocol: salt format matches vector");

        Matcher m = Pattern.compile(
                "\\{\\s*\"counter\":\\s*(\\d+),\\s*\"action\":\\s*\"([^\"]+)\",\\s*\"arg\":\\s*\"([^\"]+)\","
                        + "\\s*\"signing\":\\s*\"([^\"]+)\",\\s*\"tag_hex\":\\s*\"([0-9a-f]+)\"\\s*\\}").matcher(json);
        int n = 0;
        long lastCounter = -1;
        CommandCodec.Verifier verifier = new CommandCodec.Verifier(key);
        while (m.find()) {
            n++;
            long counter = Long.parseLong(m.group(1));
            String action = m.group(2);
            String arg = m.group(3);
            String signing = m.group(4);
            String tagHex = m.group(5);
            check(CommandCodec.signingString(counter, action, arg).equals(signing),
                    "protocol: signing string matches vector (" + action + ")");
            String wire = CommandCodec.encode(key, counter, action, arg);
            check(wire.equals(signing + "|" + tagHex), "protocol: encode reproduces the vector tag (" + action + ")");
            CommandCodec.Command c = CommandCodec.decode(wire);
            check(c != null && c.counter == counter && c.action.equals(action) && c.arg.equals(arg)
                    && c.tag.equals(tagHex), "protocol: decode round-trips (" + action + ")");
            check(verifier.verify(wire), "protocol: verifier accepts a valid, increasing command (" + action + ")");
            lastCounter = counter;
        }
        check(n >= 3, "protocol: loaded every command vector (" + n + ")");

        // Replay / non-increasing counter is rejected (counter == the last one accepted).
        check(!verifier.verify(CommandCodec.encode(key, lastCounter, "vol", "up")),
                "protocol: replayed / non-increasing counter is rejected");

        String good = CommandCodec.encode(key, 100, "launch", "maps");
        check(new CommandCodec.Verifier(key).verify(good), "protocol: fresh verifier accepts a good command");
        check(!new CommandCodec.Verifier(key).verify(flipLastChar(good)), "protocol: a single flipped tag char fails");

        byte[] wrongKey = Pairing.deriveKey("000000", screenId, phoneId);
        check(!new CommandCodec.Verifier(wrongKey).verify(good), "protocol: wrong pairing code cannot control the screen");

        String z64 = new String(new char[64]).replace('\0', '0');
        check(CommandCodec.decode("v1|1|launch") == null, "protocol: too few fields -> null");
        check(CommandCodec.decode("v2|1|launch|youtube|" + z64) == null, "protocol: wrong version -> null");
        check(CommandCodec.decode("v1|1|la unch|youtube|" + z64) == null, "protocol: illegal action char -> null");
        check(CommandCodec.decode("v1|-1|launch|youtube|" + z64) == null, "protocol: negative counter -> null");
        check(CommandCodec.decode("v1|1|launch|youtube|zzzz") == null, "protocol: malformed tag -> null");

        check(Pairing.newCode(new java.util.Random(7)).matches("\\d{6}"), "protocol: pairing code is 6 digits");
        java.util.Random fixed = new java.util.Random() {
            public int nextInt(int bound) {
                return 123;
            }
        };
        check(Pairing.newCode(fixed).equals("000123"), "protocol: pairing code is zero-padded");
    }

    private static String field(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static String flipLastChar(String wire) {
        char[] a = wire.toCharArray();
        a[a.length - 1] = (a[a.length - 1] == '0') ? '1' : '0';
        return new String(a);
    }

    private static void router(String html) {
        FakeActions a = new FakeActions();
        Router.Response r = Router.handle("GET", "/", a, html);
        check(r.code == 200 && body(r).equals(html) && r.type.startsWith("text/html"), "router: GET / serves the remote page");
        check(Router.handle("POST", "/", a, html).code == 405, "router: POST / is refused");
        r = Router.handle("GET", "/api/status", a, html);
        check(r.code == 200 && body(r).contains("\"version\""), "router: status returns JSON");

        r = Router.handle("POST", "/api/launch?t=youtube", a, html);
        check(r.code == 200 && body(r).contains("\"ok\":true") && a.calls.contains("launch:youtube"), "router: launch youtube");
        a.calls.clear();
        r = Router.handle("POST", "/api/launch?t=evil", a, html);
        check(r.code == 400 && a.calls.isEmpty(), "router: unknown launch target is rejected and not run");
        check(Router.handle("GET", "/api/launch?t=youtube", a, html).code == 405, "router: launch needs POST");
        r = Router.handle("POST", "/api/launch?t=you%74ube", a, html);
        check(r.code == 200 && a.calls.contains("launch:youtube"), "router: URL-encoded target is decoded");
        a.calls.clear();
        r = Router.handle("POST", "/api/launch?t=%zz", a, html);
        check(r.code == 400 && a.calls.isEmpty(), "router: malformed escape is a 400, not a crash");
        check(Router.handle("POST", "/api/launch", a, html).code == 400, "router: missing target is a 400");

        r = Router.handle("POST", "/api/key?k=next", a, html);
        check(r.code == 200 && a.calls.contains("key:next"), "router: media key next");
        check(Router.handle("POST", "/api/key?k=eject", a, html).code == 400, "router: unknown media key rejected");
        r = Router.handle("POST", "/api/vol?d=up", a, html);
        check(r.code == 200 && a.calls.contains("vol:up"), "router: volume up");
        check(Router.handle("POST", "/api/vol?d=sideways", a, html).code == 400, "router: bad volume direction rejected");

        a.result = false;
        r = Router.handle("POST", "/api/launch?t=spotify", a, html);
        check(r.code == 200 && body(r).contains("\"ok\":false"), "router: missing app reports ok:false");
        check(Router.handle("GET", "/nope", a, html).code == 404, "router: unknown path is a 404");

        check(Router.jsonString("a\"b\\c\n").equals("\"a\\\"b\\\\c\\n\""), "router: JSON strings are escaped");
        check(Router.jsonString(null).equals("null"), "router: null JSON string");
    }

    private static void server(String html) throws Exception {
        FakeActions a = new FakeActions();
        HttpServer s = new HttpServer(0, a, html);
        s.start();
        int port = s.port();
        try {
            HttpURLConnection c = open(port, "/", "GET");
            check(c.getResponseCode() == 200 && read(c.getInputStream()).equals(html), "server: serves the remote page over HTTP");

            c = open(port, "/api/launch?t=maps", "POST");
            check(c.getResponseCode() == 200 && read(c.getInputStream()).contains("\"ok\":true")
                    && a.calls.contains("launch:maps"), "server: POST launch reaches the action");

            c = open(port, "/missing", "GET");
            check(c.getResponseCode() == 404, "server: unknown path is a 404");

            try (Socket raw = new Socket("127.0.0.1", port)) {
                OutputStream o = raw.getOutputStream();
                o.write("BLAH\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                o.flush();
                String reply = read(raw.getInputStream());
                check(reply.startsWith("HTTP/1.1 400"), "server: garbage request gets a 400");
            }

            c = open(port, "/api/status", "GET");
            check(c.getResponseCode() == 200, "server: still serving after a bad request");
        } finally {
            s.stop();
        }
    }

    /** Every button on the remote page must map to something the router accepts. */
    private static void remotePage(String html) {
        check(html.contains("name=\"viewport\""), "page: has a mobile viewport");
        check(html.contains("apple-mobile-web-app-capable"), "page: can be added to the iPhone home screen");
        boolean allKnown = true;
        int count = 0;
        Matcher m = Pattern.compile("data-t=\"([^\"]+)\"").matcher(html);
        while (m.find()) {
            count++;
            if (!Router.TARGETS.contains(m.group(1))) {
                allKnown = false;
                System.out.println("  unknown target on page: " + m.group(1));
            }
        }
        check(count >= 8 && allKnown, "page: every app button targets a known launch id (" + count + ")");
        m = Pattern.compile("data-key=\"([^\"]+)\"").matcher(html);
        boolean keysOk = true;
        while (m.find()) {
            keysOk &= Router.KEYS.contains(m.group(1));
        }
        check(keysOk, "page: every media button sends a known key");
        m = Pattern.compile("data-vol=\"([^\"]+)\"").matcher(html);
        boolean volOk = true;
        while (m.find()) {
            volOk &= Router.VOLUMES.contains(m.group(1));
        }
        check(volOk, "page: every volume button sends a known direction");
    }

    private static HttpURLConnection open(int port, String path, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(3000);
        c.setReadTimeout(3000);
        if ("POST".equals(method)) {
            c.setDoOutput(true);
            c.getOutputStream().close();
        }
        return c;
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
