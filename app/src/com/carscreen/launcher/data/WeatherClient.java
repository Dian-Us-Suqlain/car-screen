package com.carscreen.launcher.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.carscreen.launcher.core.AirQuality;
import com.carscreen.launcher.core.MapMath;
import com.carscreen.launcher.core.Weather;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Weather from Open-Meteo (no key; free for non-commercial use; data CC BY 4.0). Refreshes every
 * 30 minutes, or after moving 10 km, about 48 calls a day. The last answer is kept so the card has
 * something to show straight after boot or while offline.
 */
public final class WeatherClient {

    public interface Listener {
        void onWeather(Weather w, long fetchedAtMs);

        /**
         * The US AQI where the weather was fetched; fetched right after it, cached the same way. Null when
         * the weather for a place came but its AQI didn't, so an older reading for another place is dropped.
         */
        void onAirQuality(AirQuality a, long fetchedAtMs);
    }

    private static final String HOST = "https://api.open-meteo.com";
    private static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final long RETRY_MS = 5 * 60 * 1000L;
    private static final double REFETCH_AFTER_M = 10_000;

    private final SharedPreferences prefs;
    private final Listener listener;
    private final String userAgent;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private double lat = Double.NaN;
    private double lon = Double.NaN;
    private long lastAttempt;
    private long lastSuccess;
    private volatile boolean busy;
    /** Bumped by reset(): a fetch started before it is discarded when it finishes. */
    private volatile int generation;

    /** Forget the last position and any fetch in flight, so the next onPosition fetches (FAKE_PLACE). */
    public void reset() {
        generation++;
        busy = false;
        lat = Double.NaN;
        lon = Double.NaN;
        lastAttempt = 0;
    }

    public WeatherClient(Context ctx, String version, Listener listener) {
        this.prefs = ctx.getSharedPreferences("weather", Context.MODE_PRIVATE);
        this.listener = listener;
        this.userAgent = "CarScreenLauncher/" + version;
        String cached = prefs.getString("json", null);
        long at = prefs.getLong("at", 0);
        if (cached != null) {
            Weather w = Weather.parse(cached);
            if (w != null) {
                lastSuccess = at;
                lat = prefs.getFloat("lat", Float.NaN);
                lon = prefs.getFloat("lon", Float.NaN);
                listener.onWeather(w, at);
            }
        }
        String aqiCached = prefs.getString("aqi_json", null);
        if (aqiCached != null) {
            AirQuality a = AirQuality.parse(aqiCached);
            if (a != null) {
                listener.onAirQuality(a, prefs.getLong("aqi_at", 0));
            }
        }
    }

    /** Call with every position (cheap); it decides when to fetch. */
    public void onPosition(double newLat, double newLon) {
        long now = System.currentTimeMillis();
        boolean moved = Double.isNaN(lat) || MapMath.distanceMeters(lat, lon, newLat, newLon) > REFETCH_AFTER_M;
        boolean due = now - lastSuccess > REFRESH_MS && now - lastAttempt > RETRY_MS;
        if (busy || !(moved && now - lastAttempt > 60_000 || due)) {
            return;
        }
        fetch(newLat, newLon);
    }

    private void fetch(final double fLat, final double fLon) {
        busy = true;
        lastAttempt = System.currentTimeMillis();
        final int gen = generation;
        bg.execute(new Runnable() {
            public void run() {
                String body = get(HOST + Weather.query(fLat, fLon));
                final Weather w = body == null ? null : Weather.parse(body);
                final long at = System.currentTimeMillis();
                if (w != null && gen == generation) {
                    prefs.edit().putString("json", body).putLong("at", at)
                            .putFloat("lat", (float) fLat).putFloat("lon", (float) fLon).apply();
                }
                main.post(new Runnable() {
                    public void run() {
                        if (gen != generation) {
                            return; // a reset (FAKE_PLACE) came after this fetch started
                        }
                        busy = false;
                        if (w != null) {
                            lat = fLat;
                            lon = fLon;
                            lastSuccess = at;
                            listener.onWeather(w, at);
                        }
                    }
                });
                // Air quality rides on a successful weather fetch, after the weather is already shown.
                // If it fails, the old reading is dropped (it may be for another place); the weather stays.
                if (w == null || gen != generation) {
                    return;
                }
                String aqiBody = get(AirQuality.HOST + AirQuality.query(fLat, fLon));
                final AirQuality aq = aqiBody == null ? null : AirQuality.parse(aqiBody);
                final long aqAt = aq == null ? 0 : System.currentTimeMillis();
                if (gen != generation) {
                    return;
                }
                if (aq == null) {
                    prefs.edit().remove("aqi_json").remove("aqi_at").apply();
                } else {
                    prefs.edit().putString("aqi_json", aqiBody).putLong("aqi_at", aqAt).apply();
                }
                main.post(new Runnable() {
                    public void run() {
                        if (gen == generation) {
                            listener.onAirQuality(aq, aqAt);
                        }
                    }
                });
            }
        });
    }

    private String get(String url) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(10000);
            con.setRequestProperty("User-Agent", userAgent);
            if (con.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                return out.toString("UTF-8");
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
    }

    public void release() {
        bg.shutdownNow();
    }
}
