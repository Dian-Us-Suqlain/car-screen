package com.carscreen.launcher.data;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;

import com.carscreen.launcher.core.MapMath;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Street and city names for the map card, via Android's Geocoder (backed by Google Play services on
 * this unit). At most one lookup per 30 s or 150 m. Without a geocoder it reports coordinates.
 */
public final class PlaceNamer {

    public interface Listener {
        void onPlace(String street, String area);
    }

    private static final long MIN_INTERVAL_MS = 30_000;
    private static final double MIN_MOVE_M = 150;

    private final Geocoder geocoder;
    private final Listener listener;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private double lastLat = Double.NaN;
    private double lastLon = Double.NaN;
    private long lastAt;
    private volatile boolean busy;
    /** Bumped by reset(): a lookup started before it is discarded when it finishes. */
    private volatile int generation;

    public PlaceNamer(Context ctx, Listener listener) {
        this.geocoder = Geocoder.isPresent() ? new Geocoder(ctx, Locale.UK) : null;
        this.listener = listener;
    }

    /** Forget the last position and any lookup in flight, so the next onPosition always runs (FAKE_PLACE). */
    public void reset() {
        generation++;
        busy = false;
        lastLat = Double.NaN;
        lastLon = Double.NaN;
    }

    public void onPosition(final double lat, final double lon) {
        final int gen = generation;
        long now = System.currentTimeMillis();
        boolean first = Double.isNaN(lastLat);
        if (busy) {
            return;
        }
        if (!first && (MapMath.distanceMeters(lat, lon, lastLat, lastLon) < MIN_MOVE_M || now - lastAt < MIN_INTERVAL_MS)) {
            return;
        }
        lastLat = lat;
        lastLon = lon;
        lastAt = now;
        if (geocoder == null) {
            post(String.format(Locale.ROOT, "%.4f, %.4f", lat, lon), "", gen);
            return;
        }
        busy = true;
        bg.execute(new Runnable() {
            public void run() {
                String street = null;
                String area = "";
                try {
                    List<Address> list = geocoder.getFromLocation(lat, lon, 1);
                    if (list != null && !list.isEmpty()) {
                        Address a = list.get(0);
                        street = first(a.getThoroughfare(), a.getSubLocality(), a.getFeatureName());
                        String city = first(a.getLocality(), a.getSubAdminArea(), a.getAdminArea());
                        area = join(city, a.getCountryName());
                    }
                } catch (Exception ignored) {
                    // offline or no backend: fall through to coordinates
                }
                if (street == null) {
                    street = String.format(Locale.ROOT, "%.4f, %.4f", lat, lon);
                }
                if (gen == generation) {
                    busy = false;
                }
                post(street, area, gen);
            }
        });
    }

    private void post(final String street, final String area, final int gen) {
        main.post(new Runnable() {
            public void run() {
                if (gen == generation) {
                    listener.onPlace(street, area);
                }
            }
        });
    }

    private static String first(String... s) {
        for (String x : s) {
            if (x != null && !x.trim().isEmpty() && !x.contains("+")) { // skip plus codes like "8J9C+XX"
                return x.trim();
            }
        }
        return null;
    }

    private static String join(String a, String b) {
        if (a == null || a.isEmpty()) {
            return b == null ? "" : b;
        }
        return b == null || b.isEmpty() ? a : a + ", " + b;
    }

    public void release() {
        bg.shutdownNow();
    }
}
