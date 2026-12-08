package com.carscreen.launcher.tests;

import com.carscreen.launcher.core.AppPicker;
import com.carscreen.launcher.core.CommandCodec;
import com.carscreen.launcher.core.ScreenLight;
import com.carscreen.launcher.core.Hmac;
import com.carscreen.launcher.core.EventHub;
import com.carscreen.launcher.core.HttpServer;
import com.carscreen.launcher.core.JsonObj;
import com.carscreen.launcher.core.RemoteApi;
import com.carscreen.launcher.core.RemoteSections;
import com.carscreen.launcher.core.RemoteState;
import com.carscreen.launcher.core.MapMath;
import com.carscreen.launcher.core.NowPlayingFormat;
import com.carscreen.launcher.core.Pairing;
import com.carscreen.launcher.core.PhoneRegistry;
import com.carscreen.launcher.core.Router;
import com.carscreen.launcher.core.Theme;
import com.carscreen.launcher.core.JsonLite;
import com.carscreen.launcher.core.GearEstimator;
import com.carscreen.launcher.core.SpeedFilter;
import com.carscreen.launcher.core.StaticFiles;
import com.carscreen.launcher.core.QrCode;
import com.carscreen.launcher.core.NavIntent;
import com.carscreen.launcher.core.RemoteActions;
import com.carscreen.launcher.core.Http;
import com.carscreen.launcher.core.Spectrum;
import com.carscreen.launcher.core.TripStats;
import com.carscreen.launcher.core.Weather;
import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.SunTimes;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.core.ThemeSpec;
import com.carscreen.launcher.core.RadioTune;
import com.carscreen.launcher.core.DriveSession;
import com.carscreen.launcher.core.VizGeometry;
import com.carscreen.launcher.core.AirQuality;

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

    private static String body(Router.Response r) {
        return new String(r.body, StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws Exception {
        mapMath();
        theme();
        sun();
        phases();
        json();
        colors();
        themeSpec();
        gear();
        gearOwnerBands();
        radio();
        vizGeometry();
        airQuality();
        speed();
        trip();
        spectrum();
        weather();
        appsPage();
        nowPlaying();
        protocol();
        server();
        remoteState();
        remotePairing();
        remoteApp();
        remoteCar();
        remoteActions();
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
        check(java.util.Arrays.equals(d.gearBands, new int[]{10, 30, 50, 86}) && d.gearHysteresis == 3, "spec: default gear bands (owner: 10/30/50/86)");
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

    /** The owner's bands (quick wins #1): 2nd from 10, 3rd from 30, 4th from 50, 5th from 86. */
    private static void gearOwnerBands() {
        GearEstimator g = new GearEstimator(ThemeSpec.defaults().gearBands, 3);
        check(g.rawGear(0) == 0 && g.rawGear(9.9) == 1 && g.rawGear(10) == 2 && g.rawGear(29.9) == 2 && g.rawGear(30) == 3
                && g.rawGear(49.9) == 3 && g.rawGear(50) == 4 && g.rawGear(85.9) == 4 && g.rawGear(86) == 5,
                "gear (owner): band edges 10/30/50/86");
        // Down-shifts only below the band's lower edge minus 3 km/h.
        check(g.update(0) == 0 && g.update(40) == 3 && g.update(86) == 5 && g.update(84) == 5 && g.update(83) == 5
                && g.update(82.9) == 4 && g.update(47) == 4 && g.update(46.9) == 3 && g.update(26.9) == 2 && g.update(0) == 0,
                "gear (owner): up at the edge, down 3 km/h below it");
        GearEstimator h = new GearEstimator(ThemeSpec.defaults().gearBands, 3);
        h.update(60);
        check(h.gear() == 4 && h.shiftHint(82, true) && h.shiftHint(85.9, true) && !h.shiftHint(81.9, true),
                "gear (owner): SHIFT hint from 82 km/h in 4th");
        h.update(90);
        check(h.gear() == 5 && !h.shiftHint(90, true), "gear (owner): no hint in 5th");
    }

    /** Quick wins #2: the radio's default station and the first-open-per-drive rule. */
    private static void radio() throws IOException {
        RadioTune fm = RadioTune.parse("FM 106.2");
        check(fm != null && "FM".equals(fm.band) && fm.khz == 106200, "radio: FM 106.2 is 106200 kHz (not 10620 or 1062)");
        check("FM 106.2".equals(fm.toString()), "radio: prints back as FM 106.2");
        RadioTune loose = RadioTune.parse("  fm   106.20 ");
        check(loose != null && loose.khz == 106200, "radio: any case and spacing");
        check(RadioTune.parse("FM 98").khz == 98000, "radio: whole MHz");
        check(RadioTune.parse("FM 87.5").khz == 87500 && RadioTune.parse("FM 108.0").khz == 108000, "radio: FM band edges accepted");
        check(RadioTune.parse("FM 87.4") == null && RadioTune.parse("FM 108.1") == null, "radio: off the FM band rejected");
        RadioTune am = RadioTune.parse("AM 999");
        check(am != null && "AM".equals(am.band) && am.khz == 999 && "AM 999".equals(am.toString()), "radio: AM in kHz");
        check(RadioTune.parse("AM 500") == null && RadioTune.parse("AM 1700") == null, "radio: off the AM band rejected");
        check(RadioTune.parse(null) == null && RadioTune.parse("") == null && RadioTune.parse("FM") == null
                && RadioTune.parse("FM abc") == null && RadioTune.parse("SW 9.5") == null && RadioTune.parse("FM 106.2 x") == null
                && RadioTune.parse("FM NaN") == null && RadioTune.parse("FM Infinity") == null, "radio: junk is rejected");
        check("com.imotor.radio.data".equals(RadioTune.ACTION) && "com.imotor.fmam".equals(RadioTune.PACKAGE)
                && "frequency".equals(RadioTune.EXTRA_FREQUENCY), "radio: the unit's command (action, package, extra)");

        long min = 60_000;
        DriveSession d = new DriveSession(-1);
        check(d.takeFirstOpen(10 * min, 5 * min), "drive: the first open with nothing saved is first");
        check(!d.takeFirstOpen(11 * min, 6 * min), "drive: no sleep since, not first");
        check(!d.takeFirstOpen(13 * min, 7 * min), "drive: a 1 minute sleep isn't a new drive");
        check(d.takeFirstOpen(16 * min, 8 * min), "drive: a 2 minute sleep is a new drive");
        check(!d.takeFirstOpen(17 * min, 9 * min), "drive: later opens in that drive aren't first");
        DriveSession restarted = new DriveSession(d.lastSleepMs());
        check(!restarted.takeFirstOpen(18 * min, 10 * min), "drive: a launcher restart mid-drive (saved state) isn't a new drive");
        check(d.takeFirstOpen(17 * min + 600 * min, 10 * min), "drive: a night off is a new drive");
        check(d.takeFirstOpen(5 * min, 5 * min), "drive: a reboot (sleep total back to 0) is a new drive, no crash");
        DriveSession g = new DriveSession(-1);
        g.takeFirstOpen(10 * min, 5 * min);
        g.takeFirstOpen(16 * min, 8 * min); // first of a new drive…
        g.giveBack(); // …but the tune couldn't be sent
        check(g.takeFirstOpen(16 * min + 1000, 8 * min + 1000), "drive: a first open given back counts again on the next open");

        check(ThemeSpec.defaults().radioDefault != null && ThemeSpec.defaults().radioDefault.khz == 106200, "spec: radio default FM 106.2");
        String file = new String(Files.readAllBytes(Paths.get("app/assets/theme.json")), StandardCharsets.UTF_8);
        check(ThemeSpec.parse(file).radioDefault.khz == 106200, "spec: theme.json radioDefault is FM 106.2");
        check(ThemeSpec.parse("{\"radioDefault\": \"FM 98.0\"}").radioDefault.khz == 98000, "spec: radioDefault from JSON");
        check(ThemeSpec.parse("{\"radioDefault\": \"\"}").radioDefault == null && ThemeSpec.parse("{\"radioDefault\": null}").radioDefault == null
                && ThemeSpec.parse("{\"radioDefault\": \"Off\"}").radioDefault == null, "spec: radioDefault \"\", null or \"off\" turns it off");
        ThemeSpec badStation = ThemeSpec.parse("{\"radioDefault\": \"FM 300\"}");
        ThemeSpec badType = ThemeSpec.parse("{\"radioDefault\": 106.2}");
        check(badStation.radioDefault.khz == 106200 && badType.radioDefault.khz == 106200
                && badStation.warning != null && badStation.warning.contains("radioDefault") && badType.warning != null,
                "spec: an unreadable radioDefault keeps FM 106.2 and says why");
        check(ThemeSpec.parse("{\"radioDefault\": \"FM 98\"}").warning == null, "spec: a good radioDefault gives no warning");
    }

    /** Quick wins #3: visualiser styles. */
    private static void vizGeometry() {
        VizGeometry.Style s = VizGeometry.Style.BARS;
        check(s.next() == VizGeometry.Style.WAVE && s.next().next() == VizGeometry.Style.DROPLETS
                && s.next().next().next() == VizGeometry.Style.PULSE && VizGeometry.Style.PULSE.next() == VizGeometry.Style.BARS,
                "viz: tapping cycles Bars → Wave → Droplets → Pulse → Bars");
        check(VizGeometry.Style.parse("WAVE") == VizGeometry.Style.WAVE && VizGeometry.Style.parse(" pulse ") == VizGeometry.Style.PULSE
                && VizGeometry.Style.parse(null) == VizGeometry.Style.BARS && VizGeometry.Style.parse("Disco") == VizGeometry.Style.BARS,
                "viz: saved style parses; junk is Bars");
        check("Droplets".equals(VizGeometry.Style.DROPLETS.label), "viz: style labels");

        float[] levels = new float[Spectrum.BARS];
        levels[0] = 1f;
        levels[10] = 0.5f;
        levels[63] = 2f; // above 1 is clamped
        float[] out = new float[2 * Spectrum.BARS];
        VizGeometry.wavePoints(levels, 10, 1210, 75, 70, out);
        check(near(out[0], 10, 1e-4) && near(out[126], 1210, 1e-4), "viz: wave spans the strip edge to edge");
        check(near(out[1], 5, 1e-4) && near(out[127], 5, 1e-4), "viz: a full level reaches the top (and is clamped)");
        check(near(out[21], 75 - 35, 1e-4), "viz: half a level is half way up");
        check(near(out[3], 75 - Spectrum.FLOOR * 70, 1e-4), "viz: silence sits on the floor line, not nothing");
        float[] again = out;
        VizGeometry.wavePoints(levels, 10, 1210, 75, 70, out);
        check(again == out, "viz: wave writes into the caller's array (no allocation)");

        int floats = VizGeometry.wavePolylineFloats(64, 6);
        float[] line = new float[2 * floats];
        VizGeometry.wavePoints(levels, 10, 1210, 75, 70, out);
        int end = VizGeometry.wavePolyline(out, 6, 75, false, line, 0);
        check(end == floats && near(line[0], 10, 1e-4) && near(line[floats - 2], 1210, 1e-3) && near(line[floats - 1], out[127], 1e-3),
                "viz: the wave runs from the first point to the last");
        float maxGap = 0;
        for (int k = 2; k < floats; k += 2) {
            maxGap = Math.max(maxGap, line[k] - line[k - 2]);
        }
        check(maxGap > 0 && maxGap < 4, "viz: wave dots under 4 px apart (4 px dots read as a line)");
        check(near(line[12], out[2], 1e-3) && near(line[13], out[3], 1e-3), "viz: the smooth curve passes through each point");
        int end2 = VizGeometry.wavePolyline(out, 6, 75, true, line, end);
        check(end2 == 2 * floats && near(line[end + 1], 150 - out[1], 1e-3), "viz: the lower half mirrors the upper about the centre line");

        float[] seg = new float[4];
        VizGeometry.lensBar(31, 64, true, 640, 75, 384, 22, 40, seg);
        check(seg[3] < seg[1] && Math.abs(seg[2] - seg[0]) < 2, "viz: pulse bars in the middle of the top point straight up");
        VizGeometry.lensBar(32, 64, false, 640, 75, 384, 22, 40, seg);
        check(seg[3] > seg[1], "viz: bottom-half bars point down");
        VizGeometry.lensBar(0, 64, true, 640, 75, 384, 22, 40, seg);
        check(seg[2] < seg[0], "viz: bars at the left end lean outwards (left)");
        float firstX = 0;
        float gapMin = Float.MAX_VALUE;
        float gapMax = 0;
        boolean inside = true;
        for (int i = 0; i < 64; i++) {
            for (int h = 0; h < 2; h++) {
                VizGeometry.lensBar(i, 64, h == 0, 640, 75, 1280 * 0.30f * 1.12f, 22 * 1.12f, 75 - 22 * 1.12f - 4, seg);
                inside &= seg[3] >= 0 && seg[3] <= 150 && seg[2] >= 0 && seg[2] <= 1280;
            }
            if (i > 0) {
                gapMin = Math.min(gapMin, seg[0] - firstX);
                gapMax = Math.max(gapMax, seg[0] - firstX);
            }
            firstX = seg[0];
        }
        check(inside, "viz: the largest pulse stays inside the 1280×150 strip");
        check(gapMax - gapMin < 0.01f, "viz: pulse bars are evenly spaced across the width (no crowding at the ends)");

        VizGeometry.PeakHold ph = new VizGeometry.PeakHold(2);
        float[] lv = {0.8f, 0.2f};
        check(!ph.update(lv, 0) && near(ph.peaks[0], 0.8f, 1e-6), "viz: peaks start at the level");
        lv[0] = 0.1f;
        check(ph.update(lv, 200) && near(ph.peaks[0], 0.8f, 1e-6), "viz: a peak holds for 300 ms");
        ph.update(lv, 300);
        ph.update(lv, 500);
        check(near(ph.peaks[0], 0.8f - 0.3f, 1e-4), "viz: then falls 1.5 per second");
        ph.update(lv, 5000);
        check(near(ph.peaks[0], 0.1f, 1e-6) && !ph.update(lv, 5033), "viz: never below the level; idle once settled");
        lv[1] = -1f;
        ph.update(lv, 6000);
        check(ph.peaks[1] >= 0, "viz: never below 0");
        ph.update(new float[]{0.9f, 0.9f}, 7000);
        ph.reset(new float[]{0.2f, 0.3f});
        check(near(ph.peaks[0], 0.2f, 1e-6) && near(ph.peaks[1], 0.3f, 1e-6) && !ph.update(new float[]{0.2f, 0.3f}, 90_000),
                "viz: switching to Droplets starts the peaks at the live levels (no stale dots)");
    }

    /** Quick wins #7: US AQI from Open-Meteo. */
    private static void airQuality() {
        check("/v1/air-quality?latitude=31.520&longitude=74.359&current=us_aqi&timezone=auto"
                .equals(AirQuality.query(31.5204, 74.3587)), "aqi: query asks only for us_aqi");
        // The real answer for Lahore on 2026-12-08 (trimmed to what matters).
        String real = "{\"latitude\":31.5,\"longitude\":74.40001,\"timezone\":\"Asia/Karachi\","
                + "\"current_units\":{\"time\":\"iso8601\",\"interval\":\"seconds\",\"us_aqi\":\"USAQI\"},"
                + "\"current\":{\"time\":\"2026-12-08T22:00\",\"interval\":3600,\"us_aqi\":166}}";
        AirQuality a = AirQuality.parse(real);
        check(a != null && a.usAqi == 166 && "AQI 166 · Unhealthy".equals(a.text()), "aqi: real Lahore reading → AQI 166 · Unhealthy");
        check(AirQuality.parse("{\"current\":{\"us_aqi\":42.6}}").usAqi == 43, "aqi: rounds to a whole number");
        check(AirQuality.parse("{\"latitude\":31.5}") == null && AirQuality.parse("{\"current\":{}}") == null
                && AirQuality.parse("{\"current\":{\"us_aqi\":\"166\"}}") == null && AirQuality.parse("{\"current\":{\"us_aqi\":-1}}") == null
                && AirQuality.parse("{\"current\":{\"us_aqi\":null}}") == null && AirQuality.parse("") == null
                && AirQuality.parse("[1,2]") == null && AirQuality.parse("{ nope") == null,
                "aqi: missing, string, negative, null, empty and junk give no reading");
        int[] edges = {0, 50, 51, 100, 101, 150, 151, 200, 201, 300, 301, 500};
        int[] cats = {0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5};
        boolean ok = true;
        for (int i = 0; i < edges.length; i++) {
            ok &= AirQuality.category(edges[i]) == cats[i];
        }
        check(ok, "aqi: US EPA category edges 50/51, 100/101, 150/151, 200/201, 300/301");
        check("Good".equals(AirQuality.label(50)) && "Moderate".equals(AirQuality.label(51))
                && "Unhealthy for some".equals(AirQuality.label(101)) && "Very unhealthy".equals(AirQuality.label(201))
                && "Hazardous".equals(AirQuality.label(999)), "aqi: labels");
        check(AirQuality.color(10) == 0xFF00E400 && AirQuality.color(166) == 0xFFFF0000 && AirQuality.color(400) == 0xFF7E0023,
                "aqi: EPA colours");
    }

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

    /** The HTTP server itself: requests reach the handler, bad requests are answered, it keeps going. */
    private static void server() throws Exception {
        final List<String> seen = new ArrayList<>();
        HttpServer s = new HttpServer(0, new Http.Handler() {
            public Router.Response handle(Http.Request r) {
                seen.add(r.method + " " + r.path + " " + r.param("t"));
                return r.path.equals("/hi") ? Router.json(200, "{\"ok\":true}") : Router.json(404, "{\"ok\":false}");
            }
        });
        s.start();
        int port = s.port();
        try {
            HttpURLConnection c = open(port, "/hi?t=you%74ube", "POST");
            check(c.getResponseCode() == 200 && read(c.getInputStream()).contains("\"ok\":true")
                    && seen.contains("POST /hi youtube"), "server: a request reaches the handler, query decoded");

            c = open(port, "/missing", "GET");
            check(c.getResponseCode() == 404, "server: the handler's 404 is passed on");

            try (Socket raw = new Socket("127.0.0.1", port)) {
                OutputStream o = raw.getOutputStream();
                o.write("BLAH\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                o.flush();
                String reply = read(raw.getInputStream());
                check(reply.startsWith("HTTP/1.1 400"), "server: garbage request gets a 400");
            }

            c = open(port, "/hi", "GET");
            check(c.getResponseCode() == 200, "server: still serving after a bad request");
        } finally {
            s.stop();
        }
        check(Router.jsonString("a\"b\\c\n").equals("\"a\\\"b\\\\c\\n\""), "router: JSON strings are escaped");
        check(Router.jsonString(null).equals("null"), "router: null JSON string");
    }

    /** Phone remote, step 1: state format, change-only updates, the event hub, the API and streams. */
    private static void remoteState() throws Exception {
        JsonObj o = new JsonObj().put("a", "x\"y").put("n", 3).put("d", 2.5).put("whole", 4.0)
                .put("nan", Double.NaN).put("none", null).put("list", java.util.Arrays.asList(1, "b"))
                .put("inner", new JsonObj().put("ok", true));
        Map<?, ?> parsed = (Map<?, ?>) JsonLite.parse(o.toString());
        check(parsed.get("a").equals("x\"y") && parsed.get("d").equals(2.5) && o.toString().contains("\"whole\":4,")
                && parsed.get("nan") == null && parsed.containsKey("none")
                && ((List<?>) parsed.get("list")).size() == 2 && ((Map<?, ?>) parsed.get("inner")).get("ok").equals(true),
                "remote: JSON writer output parses back, NaN becomes null, whole numbers have no .0");

        RemoteSections.Track t = new RemoteSections.Track();
        t.title = "Song";
        t.artist = "Artist";
        t.source = "Spotify · this screen";
        t.durationMs = 200000;
        t.positionMs = -5;
        t.canSeek = true;
        t.playing = true;
        for (int i = 0; i < 8; i++) {
            t.upNext.add("Next " + i);
        }
        Map<?, ?> np = (Map<?, ?>) JsonLite.parse(RemoteSections.nowPlaying(t).toString());
        check(np.get("active").equals(true) && np.get("positionMs").equals(0.0) && np.get("canSeek").equals(true)
                && ((List<?>) np.get("upNext")).size() == 5 && np.containsKey("shuffle") && np.get("shuffle") == null,
                "remote: now playing clamps position, keeps 5 up-next, shows missing shuffle as null");
        check(RemoteSections.nothingPlaying().toString().equals("{\"active\":false}")
                && RemoteSections.nowPlaying(null).toString().equals("{\"active\":false}"), "remote: nothing playing");
        check(RemoteSections.volume(40, 30, false).toString().equals("{\"level\":30,\"max\":30,\"muted\":false}"),
                "remote: volume is clamped to its max");
        RemoteSections.Drive d = new RemoteSections.Drive();
        Map<?, ?> dr = (Map<?, ?>) JsonLite.parse(RemoteSections.drive(d).toString());
        check(dr.containsKey("speedKmh") && dr.get("speedKmh") == null && dr.get("tempC") == null,
                "remote: no GPS fix and no weather are null, not zero");
        d.speedKmh = 46.6;
        check(RemoteSections.drive(d).toString().contains("\"speedKmh\":47"), "remote: speed is rounded");
        check(RemoteSections.screen("drive", "auto", ThemePhase.NIGHT, true, null, false).toString()
                        .equals("{\"page\":\"drive\",\"theme\":\"auto\",\"phase\":\"night\",\"nightMode\":true,\"brightness\":null,\"screenOff\":false}"),
                "remote: screen section");

        RemoteState s1 = new RemoteState().put("volume", RemoteSections.volume(5, 30, false))
                .put("screen", RemoteSections.screen("drive", "day", ThemePhase.DAY, false, 80, false));
        RemoteState same = new RemoteState().put("volume", RemoteSections.volume(5, 30, false))
                .put("screen", RemoteSections.screen("drive", "day", ThemePhase.DAY, false, 80, false));
        RemoteState s2 = new RemoteState().put("volume", RemoteSections.volume(6, 30, false))
                .put("screen", RemoteSections.screen("drive", "day", ThemePhase.DAY, false, 80, false));
        check(same.diffJson(s1, 2) == null, "remote: an unchanged state has no diff");
        check(s2.diffJson(s1, 2).equals("{\"rev\":2,\"volume\":{\"level\":6,\"max\":30,\"muted\":false}}"),
                "remote: a volume change sends only the volume section");
        check(s1.changed(null).size() == 2 && s1.toJson(1).startsWith("{\"rev\":1,\"volume\""),
                "remote: the first state sends every section");

        EventHub hub = new EventHub();
        final List<String> got = new ArrayList<>();
        EventHub.Sink rec = new EventHub.Sink() {
            public boolean offer(String e, String data) {
                got.add(e + ":" + data);
                return true;
            }

            public void close() {
            }
        };
        check(hub.snapshotJson() == null && hub.subscribe(rec) && got.isEmpty(), "remote: no snapshot before the first publish");
        check(hub.publish(s1) == 1 && hub.publish(same) == 1 && hub.publish(s2) == 2 && got.size() == 2
                && got.get(1).startsWith("diff:{\"rev\":2,\"volume\""), "remote: the hub sends changes only and counts revisions");
        final boolean[] closed = {false};
        EventHub.Sink dead = new EventHub.Sink() {
            public boolean offer(String e, String data) {
                return e != null; // takes the snapshot, then stops taking messages
            }

            public void close() {
                closed[0] = true;
            }
        };
        check(hub.subscribe(dead) && hub.streams() == 2, "remote: a new listener gets the snapshot");
        hub.heartbeat();
        check(hub.streams() == 1 && closed[0], "remote: a listener that stops taking messages is dropped and closed");
        check(hub.subscribe(rec) && hub.subscribe(rec) && !hub.subscribe(rec) && hub.streams() == EventHub.MAX_STREAMS,
                "remote: at most " + EventHub.MAX_STREAMS + " listeners");
        hub.closeAll();
        check(hub.streams() == 0, "remote: closeAll drops everyone");

        // The API over a real socket: auth, state, images, fallback, and live streams.
        final EventHub live = new EventHub();
        PhoneRegistry reg = new PhoneRegistry("screen-test", new MemStore());
        String tok = pairForTest(reg, "phone-test-0001");
        RemoteApi api = new RemoteApi(live, reg,
                new RemoteApi.Images() {
                    public byte[] art() {
                        return null;
                    }

                    public byte[] icon(String id) {
                        return id.equals("maps") ? new byte[]{1, 2, 3} : null;
                    }
                },
                null, "Test car", "test",
                new Http.Handler() {
                    public Router.Response handle(Http.Request r) {
                        return Router.json(404, "{\"ok\":false,\"error\":\"not_found\"}");
                    }
                });
        HttpServer srv = new HttpServer(0, api);
        srv.start();
        int port = srv.port();
        List<Socket> streams = new ArrayList<>();
        try {
            check(open(port, "/api/state", "GET").getResponseCode() == 401
                    && open(port, "/api/state?t=bad", "GET").getResponseCode() == 401
                    && open(port, "/api/events", "GET").getResponseCode() == 401, "remote api: reads need a valid token");
            check(open(port, "/api/state?t=" + tok + "", "GET").getResponseCode() == 503, "remote api: 503 before the first state");
            live.publish(s1);
            HttpURLConnection c = open(port, "/api/state?t=" + tok + "", "GET");
            String body = c.getResponseCode() == 200 ? read(c.getInputStream()) : "";
            String bare = s1.toJson(1);
            check(body.startsWith(bare.substring(0, bare.length() - 1) + ",\"now\":") && body.endsWith("}"),
                    "remote api: serves the snapshot, with the car's clock");
            check(open(port, "/api/state?t=" + tok + "", "POST").getResponseCode() == 405, "remote api: state is read-only");
            c = open(port, "/api/icon?t=" + tok + "&id=maps", "GET");
            check(c.getResponseCode() == 200 && c.getContentType().equals("image/png"), "remote api: serves an app icon");
            check(open(port, "/api/icon?t=" + tok + "&id=nope", "GET").getResponseCode() == 404
                    && open(port, "/api/icon?t=" + tok + "&id=..%20x", "GET").getResponseCode() == 400
                    && open(port, "/api/art?t=" + tok + "", "GET").getResponseCode() == 404, "remote api: unknown icon, bad id, no art");
            check(open(port, "/", "GET").getResponseCode() == 404 && open(port, "/api/launch?t=maps", "POST").getResponseCode() == 404,
                    "remote api: other paths go to the fallback; the old open routes are gone");

            String[] toks = {tok, pairForTest(reg, "phone-test-0002"), pairForTest(reg, "phone-test-0003"),
                    pairForTest(reg, "phone-test-0004")};
            for (int i = 0; i < EventHub.MAX_STREAMS; i++) {
                Socket sock = new Socket("127.0.0.1", port);
                sock.setSoTimeout(3000);
                sock.getOutputStream().write(("GET /api/events?t=" + toks[i] + " HTTP/1.1\r\nHost: x\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                sock.getOutputStream().flush();
                streams.add(sock);
            }
            String first = readUntil(streams.get(0).getInputStream(), "\n\n", "event: state");
            check(first.startsWith("HTTP/1.1 200") && first.contains("text/event-stream") && first.contains("\"rev\":1"),
                    "remote api: a stream opens with the full state");
            for (int i = 1; i < streams.size(); i++) {
                readUntil(streams.get(i).getInputStream(), "\n\n", "event: state");
            }
            c = open(port, "/api/state?t=" + tok + "", "GET");
            check(c.getResponseCode() == 200 && live.streams() == EventHub.MAX_STREAMS,
                    "remote api: normal requests still answer with " + EventHub.MAX_STREAMS + " streams open");
            check(open(port, "/api/events?t=" + toks[3] + "", "GET").getResponseCode() == 503, "remote api: one stream too many gets a 503");

            long t0 = System.nanoTime();
            live.publish(s2);
            String diff = readUntil(streams.get(0).getInputStream(), "\n\n", "event: diff");
            long ms = (System.nanoTime() - t0) / 1_000_000;
            check(diff.contains("\"rev\":2,\"volume\"") && !diff.contains("\"screen\"") && ms < 300,
                    "remote api: a change reaches the phone in " + ms + " ms, changed section only");

            streams.get(0).close();
            long until = System.currentTimeMillis() + 3000;
            while (live.streams() == EventHub.MAX_STREAMS && System.currentTimeMillis() < until) {
                live.publish(live.rev() % 2 == 0 ? s1 : s2); // writing to the closed stream fails and frees its slot
                Thread.sleep(20);
            }
            check(live.streams() < EventHub.MAX_STREAMS, "remote api: a phone that leaves frees its stream slot");

            int before = live.streams();
            Socket again = new Socket("127.0.0.1", port);
            again.setSoTimeout(3000);
            streams.add(again);
            again.getOutputStream().write(("GET /api/events?t=" + toks[1] + " HTTP/1.1\r\nHost: x\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            readUntil(again.getInputStream(), "\n\n", "event: state");
            check(live.streams() == before && read(streams.get(1).getInputStream()).length() >= 0,
                    "remote api: a phone's new stream replaces its old one (a vanished phone can't hold a place)");
            reg.forget("phone-test-0003");
            live.recheck();
            check(live.streams() == before - 1, "remote api: forgetting a phone closes its stream at once");

            try (Socket big = new Socket("127.0.0.1", port)) {
                big.setSoTimeout(3000);
                big.getOutputStream().write("POST /api/launch?t=maps HTTP/1.1\r\nContent-Length: 70000\r\n\r\n"
                        .getBytes(StandardCharsets.ISO_8859_1));
                big.getOutputStream().flush();
                check(read(big.getInputStream()).startsWith("HTTP/1.1 413"), "remote api: a body over 64 KB gets a 413");
            }
        } finally {
            for (Socket sock : streams) {
                sock.close();
            }
            srv.stop();
        }
    }

    /** Reads until the text contains {@code want} and ends with {@code end}; fails after the socket timeout. */
    private static String readUntil(InputStream in, String end, String want) throws IOException {
        StringBuilder b = new StringBuilder();
        int ch;
        while ((ch = in.read()) != -1) {
            b.append((char) ch);
            String s = b.toString();
            if (s.contains(want) && s.endsWith(end)) {
                return s;
            }
        }
        return b.toString();
    }

    /** A PhoneRegistry store in memory, so a "restart" is a new registry on the same store. */
    static final class MemStore implements PhoneRegistry.Store {
        String data;

        public String read() {
            return data;
        }

        public void write(String d) {
            data = d;
        }
    }

    /** Pairs a phone the way the phone app does and returns its read token. */
    private static String pairForTest(PhoneRegistry reg, String phoneId) {
        final String[] shown = new String[1];
        reg.setListener(new PhoneRegistry.Listener() {
            public void codeShown(String code, long until) {
                shown[0] = code;
            }

            public void codeClosed(boolean paired) {
            }
        });
        reg.startPairing(phoneId);
        byte[] key = Pairing.deriveKey(shown[0], reg.screenId(), phoneId);
        reg.finishPairing(phoneId, PhoneRegistry.token(key, "pair|" + phoneId));
        reg.setListener(null);
        return PhoneRegistry.token(key, "read");
    }

    /** Phone remote, step 2: pairing, read tokens, signed commands, replay protection, free-text args. */
    /** The phone app's files as the car serves them, and the clock the phone uses for track positions. */
    private static void remoteApp() throws Exception {
        StaticFiles files = new StaticFiles(new StaticFiles.Assets() {
            public byte[] read(String path) {
                try {
                    return Files.readAllBytes(Paths.get("app/assets").resolve(path));
                } catch (IOException e) {
                    return null;
                }
            }
        }, true);
        Map<String, String> none = new java.util.HashMap<>();
        String index = new String(files.handle(new Http.Request("GET", "/", none, "")).body, StandardCharsets.UTF_8);
        check(index.contains("apple-mobile-web-app-title\" content=\"Car Remote"), "remote app: / is the Car Remote page");
        Matcher m = Pattern.compile("(?:src|href)=\"(/[^\"]*)\"").matcher(index);
        int linked = 0;
        boolean allServed = true;
        while (m.find()) {
            linked++;
            Router.Response r = files.handle(new Http.Request("GET", m.group(1), none, ""));
            if (r.code != 200 || r.body.length == 0) {
                allServed = false;
                System.out.println("  not served: " + m.group(1));
            }
        }
        check(linked >= 7 && allServed, "remote app: every file the page links to is served");
        for (String p : new String[] {"/app.js", "/store.js", "/crypto.js", "/app.css", "/manifest.json", "/theme.json",
                "/icon-512.png", "/fonts/SpaceGrotesk.ttf"}) {
            Router.Response r = files.handle(new Http.Request("GET", p, none, ""));
            check(r.code == 200 && r.body.length > 0, "remote app: serves " + p);
        }
        Router.Response js = files.handle(new Http.Request("GET", "/app.js", none, ""));
        Router.Response font = files.handle(new Http.Request("GET", "/fonts/Inter.ttf", none, ""));
        check(js.type.startsWith("text/javascript") && js.maxAge == 0 && font.type.equals("font/ttf") && font.maxAge > 0,
                "remote app: code is never cached, fonts are");
        check(files.handle(new Http.Request("GET", "/../build.sh", none, "")).code == 404
                        && files.handle(new Http.Request("GET", "/remote/app.js", none, "")).code == 404
                        && files.handle(new Http.Request("GET", "/fonts/", none, "")).code == 404,
                "remote app: only the listed files, no paths into the assets");
        check(files.handle(new Http.Request("POST", "/app.js", none, "")).code == 405, "remote app: files are read-only");

        EventHub hub = new EventHub();
        long before = System.currentTimeMillis();
        hub.publish(new RemoteState().put("volume", RemoteSections.volume(3, 30, false)));
        Map<?, ?> snap = (Map<?, ?>) JsonLite.parse(hub.snapshotJson());
        long now = ((Number) snap.get("now")).longValue();
        check(now >= before && now <= System.currentTimeMillis() && snap.containsKey("volume"),
                "remote app: the snapshot carries the car's clock");
        RemoteSections.Track t = new RemoteSections.Track();
        t.title = "x";
        t.durationMs = 1000;
        String unknown = RemoteSections.nowPlaying(t).toString();
        t.positionAt = 1234;
        check(unknown.contains("\"positionAt\":null") && RemoteSections.nowPlaying(t).toString().contains("\"positionAt\":1234"),
                "remote app: a track says when its position was measured, or null");
    }

    /** The car side's pure parts: the address QR code, Send to car, and the steady track position. */
    private static void remoteCar() throws Exception {
        List<?> vectors = (List<?>) JsonLite.parse(new String(Files.readAllBytes(Paths.get("tests/vectors/qr.json")),
                StandardCharsets.UTF_8));
        int exact = 0;
        int forced = 0;
        for (Object o : vectors) {
            Map<?, ?> v = (Map<?, ?>) o;
            String text = (String) v.get("text");
            boolean auto = Boolean.TRUE.equals(v.get("auto"));
            int mask = ((Number) v.get("mask")).intValue();
            List<?> rows = (List<?>) v.get("rows");
            boolean[][] got = QrCode.encode(text, auto ? -1 : mask);
            boolean same = got != null && got.length == rows.size();
            for (int y = 0; same && y < got.length; y++) {
                String r = (String) rows.get(y);
                for (int x = 0; same && x < got[y].length; x++) {
                    same = got[y][x] == (r.charAt(x) == '1');
                }
            }
            if (same) {
                if (auto) {
                    exact++;
                } else {
                    forced++;
                }
            } else {
                System.out.println("  QR differs: " + (auto ? "auto mask" : "mask " + mask) + " for " + text.length() + " bytes");
            }
        }
        check(forced == 8, "qr: every mask matches the reference encoder (" + forced + "/8)");
        check(exact == 4, "qr: versions 1, 2, 4 and 6 match the reference, mask choice included (" + exact + "/4)");
        check(QrCode.encode("", -1) == null && QrCode.encode(new String(new char[QrCode.MAX_BYTES + 1]).replace('\0', 'a')) == null
                && QrCode.encode(new String(new char[QrCode.MAX_BYTES]).replace('\0', 'a')).length == 41,
                "qr: empty and too long are refused, the longest fits version 6");

        NavIntent.Target t = NavIntent.parse("https://maps.app.goo.gl/AbC123");
        check(t != null && t.link && t.uri.equals("https://maps.app.goo.gl/AbC123"), "nav: a Google Maps short link is opened as a link");
        t = NavIntent.parse("google.com/maps/place/Lahore");
        check(t != null && t.link && t.uri.equals("https://google.com/maps/place/Lahore"), "nav: a long link without https gets it");
        t = NavIntent.parse("https://maps.apple.com/?daddr=Liberty+Market,Lahore&dirflg=d");
        check(t != null && !t.link && t.uri.equals("google.navigation:q=Liberty%20Market,Lahore"),
                "nav: an Apple Maps link becomes navigation to its destination");
        t = NavIntent.parse("https://maps.apple.com/?ll=31.5204,74.3587&q=Pin");
        check(t != null && t.uri.equals("google.navigation:q=31.5204,74.3587") && t.geoUri.startsWith("geo:31.5204,74.3587"),
                "nav: Apple Maps coordinates are used as coordinates");
        t = NavIntent.parse(" 31.5204 , 74.3587 ");
        check(t != null && t.uri.equals("google.navigation:q=31.5204,74.3587"), "nav: typed coordinates");
        t = NavIntent.parse("مال روڈ، لاہور");
        check(t != null && t.uri.startsWith("google.navigation:q=%D9%85") && !t.uri.contains(" "), "nav: Urdu text is encoded");
        t = NavIntent.parse("Gulberg\nIII &amp; more");
        check(t != null && t.uri.equals("google.navigation:q=Gulberg%20III%20%26amp%3B%20more"), "nav: one line, everything escaped");
        check(NavIntent.parse("   ") == null && NavIntent.parse(null) == null && NavIntent.parse("https://maps.apple.com/") == null,
                "nav: nothing usable is refused");
        check(NavIntent.parse("95.0, 10").uri.equals("google.navigation:q=95.0,%2010"),
                "nav: out-of-range numbers are treated as text");

        RemoteSections.Track a = new RemoteSections.Track();
        a.title = "Song";
        a.pkg = "p";
        a.durationMs = 200000;
        a.playing = true;
        a.positionMs = 10000;
        a.positionAt = 1000000;
        RemoteSections.Track b = copy(a);
        b.positionMs = 10250;
        b.positionAt = 1000250;
        RemoteSections.keepSteady(b, a);
        check(b.positionMs == 10000 && b.positionAt == 1000000, "remote: a track playing on keeps its reported position");
        RemoteSections.Track c = copy(a);
        c.positionMs = 60000;
        c.positionAt = 1000250;
        RemoteSections.keepSteady(c, a);
        check(c.positionMs == 60000, "remote: a seek is a new position");
        RemoteSections.Track d = copy(a);
        d.playing = false;
        d.positionAt = 1000250;
        RemoteSections.keepSteady(d, a);
        check(d.positionAt == 1000250, "remote: a pause is reported");
        check(RemoteSections.nowPlaying(b).toString().equals(RemoteSections.nowPlaying(a).toString()),
                "remote: so the section doesn't change and nothing is sent");
    }

    private static RemoteSections.Track copy(RemoteSections.Track a) {
        RemoteSections.Track t = new RemoteSections.Track();
        t.title = a.title;
        t.pkg = a.pkg;
        t.durationMs = a.durationMs;
        t.playing = a.playing;
        t.positionMs = a.positionMs;
        t.positionAt = a.positionAt;
        return t;
    }

    /** Records each call the phone's commands make on the car. */
    static final class RecordingCar implements RemoteActions.Car {
        final List<String> calls = new ArrayList<>();

        private boolean rec(String c) {
            calls.add(c);
            return true;
        }

        public boolean play() { return rec("play"); }
        public boolean pause() { return rec("pause"); }
        public boolean toggle() { return rec("toggle"); }
        public boolean next() { return rec("next"); }
        public boolean prev() { return rec("prev"); }
        public boolean seek(long ms) { return rec("seek:" + ms); }
        public boolean shuffle() { return rec("shuffle"); }
        public boolean repeat() { return rec("repeat"); }
        public boolean volume(int level) { return rec("volume:" + level); }
        public boolean mute(boolean on) { return rec("mute:" + on); }
        public boolean source(String id) { return rec("source:" + id); }
        public boolean equaliser() { return rec("equaliser"); }
        public boolean page(String page) { return rec("page:" + page); }
        public boolean theme(ThemePhase phase) { return rec("theme:" + phase); }
        public boolean night(boolean on) { return rec("night:" + on); }
        public boolean brightness(Integer percent) { return rec("brightness:" + percent); }
        public boolean screenOff(boolean off) { return rec("screenOff:" + off); }
        public boolean launch(String key) { return rec("launch:" + key); }
        public boolean navigate(NavIntent.Target t) { return rec("navigate:" + t.uri); }
        public boolean home() { return rec("home"); }
    }

    /** Phone remote, step 4: every command calls the right thing with the right value; bad ones don't. */
    private static void remoteActions() {
        String[][] good = {
                {"play", "", "play"}, {"pause", "", "pause"}, {"toggle", "", "toggle"}, {"next", "", "next"},
                {"prev", "", "prev"}, {"seek", "61000", "seek:61000"}, {"shuffle", "toggle", "shuffle"},
                {"repeat", "off", "repeat"}, {"vol", "12", "volume:12"}, {"mute", "on", "mute:true"},
                {"mute", "off", "mute:false"}, {"source", "spotify", "source:spotify"}, {"eq", "_", "equaliser"},
                {"page", "media", "page:media"}, {"theme", "auto", "theme:null"}, {"theme", "dusk", "theme:DUSK"},
                {"night", "on", "night:true"}, {"bright", "auto", "brightness:null"}, {"bright", "40", "brightness:40"},
                {"screen", "off", "screenOff:true"}, {"screen", "on", "screenOff:false"},
                {"launch", CommandCodec.hexArg("com.spotify.music/.MainActivity"), "launch:com.spotify.music/.MainActivity"},
                {"launch", CommandCodec.hexArg("maps"), "launch:maps"},
                {"nav", CommandCodec.hexArg("Liberty Market"), "navigate:google.navigation:q=Liberty%20Market"},
                {"home", "_", "home"},
        };
        int ok = 0;
        for (String[] g : good) {
            RecordingCar car = new RecordingCar();
            Boolean r = RemoteActions.run(car, g[0], g[1]);
            if (Boolean.TRUE.equals(r) && car.calls.size() == 1 && car.calls.get(0).equals(g[2])) {
                ok++;
            } else {
                System.out.println("  " + g[0] + " " + g[1] + " -> " + r + " " + car.calls);
            }
        }
        check(ok == good.length, "actions: every command calls the right thing with the right value (" + ok + "/" + good.length + ")");

        String[][] bad = {
                {"seek", "-5"}, {"seek", "1e3"}, {"seek", ""}, {"vol", "99999"}, {"vol", "x"}, {"mute", "maybe"},
                {"source", "../x"}, {"source", "Spotify"}, {"page", "settings"}, {"theme", "noon"}, {"night", "1"},
                {"bright", "5"}, {"bright", "101"}, {"bright", "0040"}, {"screen", ""},
                {"launch", "zz"}, {"launch", CommandCodec.hexArg("a b")}, {"launch", "4D"},
                {"nav", CommandCodec.hexArg("   ")}, {"nav", "abc"},
        };
        int refused = 0;
        for (String[] b : bad) {
            RecordingCar car = new RecordingCar();
            Boolean r = RemoteActions.run(car, b[0], b[1]);
            if (Boolean.FALSE.equals(r) && car.calls.isEmpty()) {
                refused++;
            } else {
                System.out.println("  not refused: " + b[0] + " " + b[1] + " -> " + r + " " + car.calls);
            }
        }
        check(refused == bad.length, "actions: bad arguments are refused before they reach the car (" + refused + "/" + bad.length + ")");
        RecordingCar car = new RecordingCar();
        check(RemoteActions.run(car, "preset", "rock") == null && RemoteActions.run(car, "reboot", "") == null
                && RemoteActions.run(car, "forget", "_") == null && car.calls.isEmpty(),
                "actions: unknown actions are refused (and forget is the server's, not the car's)");
    }

    private static void remotePairing() throws Exception {
        check(CommandCodec.fromHexArg(CommandCodec.hexArg("Badshahi Mosque, Lahore")).equals("Badshahi Mosque, Lahore")
                && CommandCodec.fromHexArg(CommandCodec.hexArg("بادشاہی مسجد")).equals("بادشاہی مسجد"),
                "pairing: free-text args round-trip as hex, Urdu included");
        boolean tooLong = false;
        try {
            CommandCodec.hexArg(new String(new char[257]).replace('\0', 'a'));
        } catch (IllegalArgumentException e) {
            tooLong = true;
        }
        check(tooLong && CommandCodec.fromHexArg("4") == null && CommandCodec.fromHexArg("4G") == null
                && CommandCodec.fromHexArg("4A") == null && CommandCodec.fromHexArg("ff") == null,
                "pairing: over-long text, odd length, non-hex, uppercase and invalid UTF-8 are refused");

        final long[] now = {1_000_000L};
        PhoneRegistry.Clock clock = new PhoneRegistry.Clock() {
            public long nowMs() {
                return now[0];
            }
        };
        MemStore store = new MemStore();
        PhoneRegistry reg = new PhoneRegistry("screen-ABC123", store, clock, new java.util.Random(7));
        final List<String> events = new ArrayList<>();
        final String[] code = new String[1];
        reg.setListener(new PhoneRegistry.Listener() {
            public void codeShown(String c, long until) {
                code[0] = c;
                events.add("shown");
            }

            public void codeClosed(boolean paired) {
                events.add(paired ? "paired" : "closed");
            }
        });
        String phone = "phone-XYZ789";
        check(reg.startPairing("bad id!") == PhoneRegistry.Start.BAD_PHONE && reg.startPairing("short") == PhoneRegistry.Start.BAD_PHONE,
                "pairing: a malformed phone id is refused");
        check(reg.finishPairing(phone, repeat64('0')) == PhoneRegistry.Result.NO_PAIRING, "pairing: finishing with no code shown");
        check(reg.startPairing(phone) == PhoneRegistry.Start.SHOWN && code[0].matches("\\d{6}") && reg.pairingOpen(), "pairing: a 6-digit code is shown");
        byte[] key = Pairing.deriveKey(code[0], "screen-ABC123", phone);
        String proof = PhoneRegistry.token(key, "pair|" + phone);
        check(reg.finishPairing("phone-OTHER01", proof) == PhoneRegistry.Result.NO_PAIRING, "pairing: another phone can't finish this code");
        check(reg.finishPairing(phone, "zz") == PhoneRegistry.Result.BAD_REQUEST, "pairing: malformed proof");
        byte[] wrongKey = Pairing.deriveKey(code[0].equals("000000") ? "111111" : "000000", "screen-ABC123", phone);
        check(reg.finishPairing(phone, PhoneRegistry.token(wrongKey, "pair|" + phone)) == PhoneRegistry.Result.WRONG_CODE
                && reg.pairingOpen(), "pairing: a wrong code is refused and the code stays up");
        check(reg.finishPairing(phone, proof) == PhoneRegistry.Result.PAIRED && !reg.pairingOpen()
                && reg.phoneIds().contains(phone) && events.contains("paired"), "pairing: the right code pairs the phone");
        String readToken = PhoneRegistry.token(key, "read");
        check(reg.canRead(readToken) && !reg.canRead(PhoneRegistry.token(wrongKey, "read")) && !reg.canRead(null),
                "pairing: only the paired phone's read token reads");
        check(store.data != null && !store.data.contains(code[0] + "\""), "pairing: the code itself is never stored");

        String w1 = CommandCodec.encode(key, 1, "vol", "12");
        check(reg.verifyCommand(phone, w1) != null, "pairing: a signed command is accepted");
        check(reg.verifyCommand(phone, w1) == null, "pairing: the same command replayed is refused");
        check(reg.verifyCommand("phone-OTHER01", CommandCodec.encode(key, 2, "vol", "12")) == null,
                "pairing: a command claiming another phone is refused");
        check(reg.verifyCommand(phone, CommandCodec.encode(wrongKey, 3, "vol", "12")) == null, "pairing: a wrong signature is refused");
        check(reg.verifyCommand(phone, CommandCodec.encode(key, 5, "next", "_")) != null, "pairing: counters may skip ahead");

        PhoneRegistry restarted = new PhoneRegistry("screen-ABC123", store, clock, new java.util.Random(1));
        check(restarted.canRead(readToken) && restarted.verifyCommand(phone, CommandCodec.encode(key, 5, "next", "_")) == null
                && restarted.verifyCommand(phone, CommandCodec.encode(key, 6, "next", "_")) != null,
                "pairing: after a restart the phone is still paired and old counters stay refused");

        check(reg.startPairing("phone-SECOND1") == PhoneRegistry.Start.SHOWN
                && reg.startPairing("phone-THIRD01") == PhoneRegistry.Start.WAIT, "pairing: one code at a time, 10 s apart");
        now[0] += PhoneRegistry.START_GAP_MS;
        check(reg.startPairing("phone-THIRD01") == PhoneRegistry.Start.BUSY && reg.pairingOpen(),
                "pairing: another phone can't replace a code that's up");
        reg.finishPairing("phone-SECOND1", repeat64('a'));
        reg.finishPairing("phone-SECOND1", repeat64('a'));
        check(reg.startPairing("phone-SECOND1") == PhoneRegistry.Start.SHOWN, "pairing: the same phone may ask for a new code");
        for (int i = 0; i < PhoneRegistry.MAX_TRIES - 3; i++) {
            reg.finishPairing("phone-SECOND1", repeat64('a'));
        }
        check(reg.finishPairing("phone-SECOND1", repeat64('a')) == PhoneRegistry.Result.LOCKED && !reg.pairingOpen(),
                "pairing: " + PhoneRegistry.MAX_TRIES + " wrong tries withdraw the code, counted across new codes");
        check(reg.startPairing("phone-SECOND1") == PhoneRegistry.Start.WAIT && reg.waitMs() == PhoneRegistry.LOCK_MS,
                "pairing: then no new code for a minute");
        now[0] += PhoneRegistry.LOCK_MS;
        reg.startPairing("phone-SECOND1");
        for (int i = 0; i < PhoneRegistry.MAX_TRIES; i++) {
            reg.finishPairing("phone-SECOND1", repeat64('a'));
        }
        check(reg.waitMs() == 2 * PhoneRegistry.LOCK_MS, "pairing: each lock-out doubles the wait");
        now[0] += 2 * PhoneRegistry.LOCK_MS;
        reg.startPairing("phone-SECOND1");
        reg.cancelPairing();
        check(reg.startPairing("phone-SECOND1") == PhoneRegistry.Start.WAIT && reg.waitMs() == PhoneRegistry.CANCEL_HOLD_MS,
                "pairing: Cancel on the car holds off new codes for 5 minutes");
        now[0] += PhoneRegistry.CANCEL_HOLD_MS;
        reg.startPairing("phone-SECOND1");
        now[0] += PhoneRegistry.CODE_MS;
        check(!reg.pairingOpen() && reg.finishPairing("phone-SECOND1", repeat64('a')) == PhoneRegistry.Result.EXPIRED,
                "pairing: a code expires after 2 minutes");
        for (int i = 0; i < PhoneRegistry.MAX_PHONES; i++) {
            pairForTest(reg, "phone-extra" + i);
        }
        check(reg.phoneIds().size() == PhoneRegistry.MAX_PHONES && !reg.phoneIds().contains(phone),
                "pairing: at most " + PhoneRegistry.MAX_PHONES + " phones, the oldest is forgotten");
        store.data = "{not json";
        check(new PhoneRegistry("screen-ABC123", store).phoneIds().isEmpty(), "pairing: a damaged store forgets phones instead of crashing");

        // Over HTTP, as the phone app does it.
        MemStore st2 = new MemStore();
        PhoneRegistry phones = new PhoneRegistry("screen-http", st2);
        final String[] httpCode = new String[1];
        phones.setListener(new PhoneRegistry.Listener() {
            public void codeShown(String c, long until) {
                httpCode[0] = c;
            }

            public void codeClosed(boolean paired) {
            }
        });
        final List<String> ran = new ArrayList<>();
        EventHub hub = new EventHub();
        RemoteApi api = new RemoteApi(hub, phones, null, new RemoteApi.Commands() {
            public Boolean run(String phoneId, String action, String arg) {
                ran.add(action + ":" + arg);
                return action.equals("nope") ? null : action.equals("busy") ? Boolean.FALSE : Boolean.TRUE;
            }
        }, "Test car", "1.2.3", null);
        HttpServer srv = new HttpServer(0, api);
        srv.start();
        int port = srv.port();
        try {
            HttpURLConnection c = open(port, "/api/hello", "GET");
            String hello = read(c.getInputStream());
            check(hello.contains("\"screenId\":\"screen-http\"") && hello.contains("\"pairing\":false"), "pairing http: hello names the screen");
            String ph = "phone-http-0001";
            check(open(port, "/api/pair/start?phone=" + ph, "POST").getResponseCode() == 200 && httpCode[0] != null,
                    "pairing http: start shows a code");
            byte[] k = Pairing.deriveKey(httpCode[0], "screen-http", ph);
            check(open(port, "/api/pair/finish?phone=" + ph + "&proof=" + repeat64('b'), "POST").getResponseCode() == 401,
                    "pairing http: a wrong code gets 401");
            check(open(port, "/api/pair/finish?phone=" + ph + "&proof=" + PhoneRegistry.token(k, "pair|" + ph), "POST")
                    .getResponseCode() == 200, "pairing http: the right code pairs");
            check(open(port, "/api/pair/finish?phone=" + ph + "&proof=" + PhoneRegistry.token(k, "pair|" + ph), "POST")
                    .getResponseCode() == 409, "pairing http: the code can't be used twice");

            check(post(port, ph, CommandCodec.encode(k, 1, "vol", "9")) == 200 && ran.contains("vol:9"), "pairing http: a signed command runs");
            check(post(port, ph, CommandCodec.encode(k, 1, "vol", "9")) == 401 && ran.size() == 1, "pairing http: a replay gets 401 and doesn't run");
            check(post(port, null, CommandCodec.encode(k, 2, "vol", "9")) == 401, "pairing http: no phone header gets 401");
            check(post(port, ph, "v1|3|vol|9|" + repeat64('c')) == 401, "pairing http: a forged tag gets 401");
            check(post(port, ph, CommandCodec.encode(k, 4, "nope", "_")) == 400, "pairing http: an unknown action gets 400");
            check(post(port, ph, CommandCodec.encode(k, 5, "nav", CommandCodec.hexArg("Mall Road"))) == 200
                    && ran.contains("nav:" + CommandCodec.hexArg("Mall Road")), "pairing http: a hex text argument arrives intact");
            check(post(port, ph, CommandCodec.encode(k, 6, "forget", "_")) == 200 && phones.phoneIds().isEmpty()
                    && !phones.canRead(PhoneRegistry.token(k, "read")), "pairing http: forget unpairs the phone");
            check(post(port, ph, CommandCodec.encode(k, 7, "vol", "9")) == 401, "pairing http: a forgotten phone can't send commands");
        } finally {
            srv.stop();
        }
    }

    private static int post(int port, String phoneId, String wire) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/cmd").openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(3000);
        c.setReadTimeout(3000);
        if (phoneId != null) {
            c.setRequestProperty("X-Phone", phoneId);
        }
        c.getOutputStream().write(wire.getBytes(StandardCharsets.UTF_8));
        c.getOutputStream().close();
        return c.getResponseCode();
    }

    private static String repeat64(char ch) {
        return new String(new char[64]).replace('\0', ch);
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
