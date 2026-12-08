package com.carscreen.launcher.tests;

import com.carscreen.launcher.core.NavIntent;
import com.carscreen.launcher.core.RemoteActions;
import com.carscreen.launcher.core.CommandCodec;
import com.carscreen.launcher.core.EventHub;
import com.carscreen.launcher.core.HttpServer;
import com.carscreen.launcher.core.JsonObj;
import com.carscreen.launcher.core.Pairing;
import com.carscreen.launcher.core.PhoneRegistry;
import com.carscreen.launcher.core.RemoteApi;
import com.carscreen.launcher.core.RemoteSections;
import com.carscreen.launcher.core.RemoteState;
import com.carscreen.launcher.core.StaticFiles;
import com.carscreen.launcher.core.ThemePhase;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

/**
 * The phone remote's dev server on the Mac: the real HttpServer, RemoteApi and StaticFiles (serving
 * the app straight from app/assets, so edits show on reload) with a {@link FakeCar} that plays a
 * playlist, drives, and does what the phone asks. Run it with scripts/remote-dev.sh; no head unit.
 *
 * <p>Options: a port (default 8080), {@code --speed=N} to hold the speed at N km/h (0 = parked), and
 * {@code --idle} to start with nothing playing.
 */
public final class RemoteDev {

    /** A phone paired at start-up so curl can read without the pairing dance. */
    static final String CURL_PHONE = "dev-curl-phone";

    private RemoteDev() {
    }

    /** Pairs {@link #CURL_PHONE} exactly as a phone would and returns its read token. */
    static String pairCurlPhone(PhoneRegistry phones) {
        final String[] code = new String[1];
        phones.setListener(new PhoneRegistry.Listener() {
            public void codeShown(String c, long until) {
                code[0] = c;
            }

            public void codeClosed(boolean paired) {
            }
        });
        phones.startPairing(CURL_PHONE);
        byte[] key = Pairing.deriveKey(code[0], phones.screenId(), CURL_PHONE);
        phones.finishPairing(CURL_PHONE, PhoneRegistry.token(key, "pair|" + CURL_PHONE));
        phones.setListener(null);
        return PhoneRegistry.token(key, "read");
    }

    public static void main(String[] args) throws Exception {
        int port = 8080;
        Double fixedSpeed = null;
        boolean idle = false;
        for (String a : args) {
            if (a.startsWith("--speed=")) {
                fixedSpeed = Double.parseDouble(a.substring(8));
            } else if (a.equals("--idle")) {
                idle = true;
            } else {
                port = Integer.parseInt(a);
            }
        }
        final FakeCar car = new FakeCar(fixedSpeed, !idle);
        final EventHub hub = new EventHub();
        final PhoneRegistry phones = new PhoneRegistry("screen-dev-0001", new PhoneRegistry.Store() {
            private String data;

            public String read() {
                return data;
            }

            public void write(String d) {
                data = d; // in memory: restarting the dev server unpairs everyone
            }
        });
        String curlToken = pairCurlPhone(phones);
        phones.setListener(new PhoneRegistry.Listener() {
            public void codeShown(String code, long until) {
                System.out.println("fake car screen: PAIR PHONE · " + code.substring(0, 3) + " " + code.substring(3) + " (2 min)");
            }

            public void codeClosed(boolean paired) {
                System.out.println("fake car screen: " + (paired ? "phone paired" : "pairing closed"));
            }
        });
        final Path assets = Paths.get("app/assets");
        RemoteApi api = new RemoteApi(hub, phones,
                new RemoteApi.Images() {
                    public byte[] art() {
                        return car.art();
                    }

                    public byte[] icon(String id) {
                        return null; // the phone shows its lettered tile, as for an app without an icon
                    }
                },
                new RemoteApi.Commands() {
                    public Boolean run(String phoneId, String action, String arg) {
                        String text = CommandCodec.fromHexArg(arg);
                        boolean showText = text != null && (action.equals("nav") || action.equals("launch"));
                        System.out.println("fake car: " + action + " " + arg + (showText ? " (\"" + text + "\")" : ""));
                        return RemoteActions.run(car, action, arg);
                    }
                },
                "Dev car", "dev",
                new StaticFiles(new StaticFiles.Assets() {
                    public byte[] read(String path) {
                        try {
                            return Files.readAllBytes(assets.resolve(path));
                        } catch (IOException e) {
                            return null;
                        }
                    }
                }, false));
        HttpServer server = new HttpServer(port, api);
        server.start();
        System.out.println("Fake car on http://localhost:" + server.port()
                + (lanAddress() != null ? " and http://" + lanAddress() + ":" + server.port() : ""));
        System.out.println("  curl 'http://localhost:" + server.port() + "/api/state?t=" + curlToken + "'");
        System.out.println("  curl -N 'http://localhost:" + server.port() + "/api/events?t=" + curlToken + "'");

        long beat = 0;
        while (true) {
            hub.publish(car.state());
            if (++beat % 60 == 0) {
                hub.heartbeat();
            }
            Thread.sleep(250);
        }
    }

    private static String lanAddress() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) {
                    continue;
                }
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (IOException ignored) {
            // No LAN address to print.
        }
        return null;
    }

    /**
     * A car that behaves like the launcher for the phone: the track position is sent only when it
     * jumps (play, pause, seek, new track), the phone advances it itself; the speed sweeps between 0
     * and 70 km/h unless held; every command changes what the next state shows.
     */
    static final class FakeCar implements RemoteActions.Car {
        private static final int MAX_VOLUME = 30;
        private static final String[][] PLAYLIST = {
                {"Night Drive", "Neon Avenue", "240000"},
                {"Highway Lights", "The Overpass", "198000"},
                {"Ring Road", "City Hum", "215000"},
                {"Late Exit", "Signal Fade", "187000"},
        };
        private static final String[][] SOURCES = {
                {"bluetooth", "Bluetooth"}, {"spotify", "Spotify"}, {"youtube", "YouTube"}, {"usb", "USB"},
        };
        private static final String[][] FAVOURITES = {
                {"maps", "Maps"}, {"spotify", "Spotify"}, {"youtube", "YouTube"}, {"carplay", "CarPlay"},
        };
        private static final String[][] OTHERS = {
                {"btmusic", "Bluetooth music"}, {"radio", "Radio"}, {"phone", "Phone"}, {"music", "Music"},
                {"com.android.chrome", "Chrome"}, {"com.android.vending", "Play Store"}, {"settings", "Settings"},
        };

        private final Double fixedSpeed;
        private final long start = System.currentTimeMillis();
        private boolean active;
        private int track;
        private long anchorPos;
        private long anchorAt;
        private boolean playing;
        private int volume = 12;
        private boolean muted;
        private String source = "spotify";
        private String page = "drive";
        private String theme = "auto";
        private boolean night;
        private Integer brightness;
        private boolean screenOff;
        private long artRev;

        FakeCar(Double fixedSpeed, boolean active) {
            this.fixedSpeed = fixedSpeed;
            this.active = active;
            this.playing = active;
            this.anchorAt = System.currentTimeMillis();
        }

        private long duration() {
            return Long.parseLong(PLAYLIST[track][2]);
        }

        private long position(long now) {
            return playing ? anchorPos + (now - anchorAt) : anchorPos;
        }

        private void anchor(long pos) {
            anchorPos = Math.max(0, pos);
            anchorAt = System.currentTimeMillis();
        }

        private void skip(int by) {
            track = (track + by + PLAYLIST.length) % PLAYLIST.length;
            artRev++;
            anchor(0);
        }

        synchronized byte[] art() {
            return active ? FakeArt.jpeg(track) : null;
        }

        // ---- RemoteActions.Car: the same command parsing as the launcher, with a pretend car ----

        public synchronized boolean play() {
            return setPlaying(true);
        }

        public synchronized boolean pause() {
            return setPlaying(false);
        }

        public synchronized boolean toggle() {
            return setPlaying(!playing);
        }

        private boolean setPlaying(boolean on) {
            if (!active) {
                return false;
            }
            long pos = position(System.currentTimeMillis());
            playing = on;
            anchor(pos);
            return true;
        }

        public synchronized boolean next() {
            if (!active) {
                return false;
            }
            skip(1);
            return true;
        }

        public synchronized boolean prev() {
            if (!active) {
                return false;
            }
            skip(-1);
            return true;
        }

        public synchronized boolean seek(long ms) {
            if (!active) {
                return false;
            }
            anchor(Math.min(duration(), ms));
            return true;
        }

        public synchronized boolean shuffle() {
            return active; // like most apps: a button with no state the launcher can read
        }

        public synchronized boolean repeat() {
            return active;
        }

        public synchronized boolean volume(int level) {
            volume = Math.max(0, Math.min(MAX_VOLUME, level));
            muted = false;
            return true;
        }

        public synchronized boolean mute(boolean on) {
            muted = on;
            return true;
        }

        public synchronized boolean source(String id) {
            for (String[] s : SOURCES) {
                if (s[0].equals(id)) {
                    source = id;
                    if (!active) {
                        active = true;
                        playing = true;
                        anchor(0);
                    }
                    return true;
                }
            }
            return false;
        }

        public boolean equaliser() {
            return true;
        }

        public synchronized boolean page(String p) {
            page = p;
            return true;
        }

        public synchronized boolean theme(ThemePhase phase) {
            theme = phase == null ? "auto" : phase.name().toLowerCase(java.util.Locale.ROOT);
            return true;
        }

        public synchronized boolean night(boolean on) {
            night = on;
            return true;
        }

        public synchronized boolean brightness(Integer percent) {
            brightness = percent;
            return true;
        }

        public synchronized boolean screenOff(boolean off) {
            screenOff = off;
            return true;
        }

        public boolean launch(String key) {
            return true;
        }

        public boolean navigate(NavIntent.Target t) {
            System.out.println("fake car: would open " + t.uri + (t.link ? " (link)" : "") + ", else " + t.geoUri);
            return true;
        }

        public boolean home() {
            return true;
        }

        synchronized RemoteState state() {
            long now = System.currentTimeMillis();
            if (active && position(now) >= duration()) {
                skip(1); // the track ended: the next one starts, which re-sends the position
            }
            RemoteSections.Track tr = null;
            if (active) {
                tr = new RemoteSections.Track();
                tr.title = PLAYLIST[track][0];
                tr.artist = PLAYLIST[track][1];
                tr.source = nameOf(SOURCES, source) + " · this screen";
                tr.pkg = "com.spotify.music";
                tr.durationMs = duration();
                tr.positionMs = anchorPos;
                tr.positionAt = anchorAt;
                tr.playing = playing;
                tr.canSeek = true;
                tr.shuffle = "toggle";
                tr.repeat = "toggle";
                tr.artRev = artRev;
                for (int k = 1; k < PLAYLIST.length; k++) {
                    tr.upNext.add(PLAYLIST[(track + k) % PLAYLIST.length][0]);
                }
            }

            double seconds = (now - start) / 1000.0;
            RemoteSections.Drive d = new RemoteSections.Drive();
            d.speedKmh = fixedSpeed != null ? fixedSpeed : Math.max(0, 35 + 35 * Math.sin(seconds / 20));
            d.gear = d.speedKmh < 1 ? "P" : d.speedKmh < 10 ? "1" : d.speedKmh < 25 ? "2" : d.speedKmh < 40 ? "3" : "4";
            d.mode = d.speedKmh < 40 ? "City" : "Cruise";
            d.avgKmh = 34.0;
            d.maxKmh = 70.0;
            d.tripSeconds = (now - start) / 1000 + 1260;
            d.place = "Mall Road, Lahore";
            d.tempC = 18.0;
            d.weatherCode = 1;
            d.isDay = phase() != ThemePhase.NIGHT;

            List<JsonObj> favourites = items(FAVOURITES);
            List<JsonObj> all = new ArrayList<>(favourites);
            all.addAll(items(OTHERS));
            return new RemoteState()
                    .put(RemoteSections.NOW_PLAYING, RemoteSections.nowPlaying(tr))
                    .put(RemoteSections.VOLUME, RemoteSections.volume(volume, MAX_VOLUME, muted))
                    .put(RemoteSections.SCREEN, RemoteSections.screen(page, theme, phase(), night, brightness, screenOff))
                    .put(RemoteSections.DRIVE, RemoteSections.drive(d))
                    .put(RemoteSections.SOURCES, RemoteSections.sources(items(SOURCES), active ? source : null, new ArrayList<JsonObj>(), null))
                    .put(RemoteSections.APPS, RemoteSections.apps(favourites, all));
        }

        /** The theme phase showing: the chosen one, or by the Mac's clock for "auto". */
        private ThemePhase phase() {
            if (!theme.equals("auto")) {
                return ThemePhase.valueOf(theme.toUpperCase(Locale.ROOT));
            }
            int h = LocalTime.now().getHour();
            return h >= 6 && h < 8 ? ThemePhase.DAWN : h >= 8 && h < 17 ? ThemePhase.DAY
                    : h >= 17 && h < 19 ? ThemePhase.DUSK : ThemePhase.NIGHT;
        }

        private static List<JsonObj> items(String[][] pairs) {
            List<JsonObj> out = new ArrayList<>();
            for (String[] p : pairs) {
                out.add(RemoteSections.item(p[0], p[1]));
            }
            return out;
        }

        private static String nameOf(String[][] pairs, String id) {
            for (String[] p : pairs) {
                if (p[0].equals(id)) {
                    return p[1];
                }
            }
            return id;
        }
    }

    /** Simple generated album art, one look per track, so the phone has a picture to show. */
    static final class FakeArt {
        private static final Color[][] COLOURS = {
                {new Color(0x1B0B3A), new Color(0xFF2E97), new Color(0x00E5FF)},
                {new Color(0x04202B), new Color(0x00E5FF), new Color(0x3DFFA2)},
                {new Color(0x2A1300), new Color(0xFFB020), new Color(0xFF3B6B)},
                {new Color(0x120A2A), new Color(0xB26BFF), new Color(0x00E5FF)},
        };

        private FakeArt() {
        }

        static byte[] jpeg(int track) {
            Color[] c = COLOURS[track % COLOURS.length];
            int size = 300;
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, c[0], size, size, c[0].darker()));
            g.fillRect(0, 0, size, size);
            g.setPaint(new GradientPaint(0, size, c[1], size, 0, c[2]));
            g.fill(new Ellipse2D.Double(60 + track * 10, 40, 200, 200));
            g.setColor(c[0]);
            g.setStroke(new BasicStroke(6));
            for (int y = 150; y < size; y += 22) {
                g.drawLine(0, y, size, y);
            }
            g.dispose();
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(img, "jpg", out);
                return out.toByteArray();
            } catch (IOException e) {
                return null;
            }
        }
    }
}
