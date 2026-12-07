package com.carscreen.launcher.data;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * GPS for the Drive page: a fix every second (speed, position, bearing, accuracy) plus the number
 * of satellites used in the fix. Listeners run on the main thread.
 */
public final class SpeedSource {

    public interface Listener {
        void onFix(Location location);

        void onSatellites(int usedInFix, int visible);
    }

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private boolean running;

    private final LocationListener locationListener = new LocationListener() {
        public void onLocationChanged(Location l) {
            listener.onFix(l);
        }

        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        public void onProviderEnabled(String provider) {
        }

        public void onProviderDisabled(String provider) {
        }
    };

    private final GnssStatus.Callback gnss = new GnssStatus.Callback() {
        @Override
        public void onSatelliteStatusChanged(GnssStatus status) {
            int used = 0;
            for (int i = 0; i < status.getSatelliteCount(); i++) {
                if (status.usedInFix(i)) {
                    used++;
                }
            }
            listener.onSatellites(used, status.getSatelliteCount());
        }
    };

    public SpeedSource(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    /** Starts updates; false if location permission is missing or GPS is off. */
    public boolean start() {
        if (running) {
            return true;
        }
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        lm = ctx.getSystemService(LocationManager.class);
        try {
            if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                return false;
            }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, locationListener, Looper.getMainLooper());
            lm.registerGnssStatusCallback(gnss, main);
            Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last == null) {
                last = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }
            if (last != null) {
                // Old fixes only place the map; their speed is meaningless now.
                Location placed = new Location(last);
                placed.removeSpeed();
                placed.removeBearing();
                listener.onFix(placed);
            }
            running = true;
        } catch (SecurityException | IllegalArgumentException e) {
            running = false;
        }
        return running;
    }

    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        try {
            lm.removeUpdates(locationListener);
            lm.unregisterGnssStatusCallback(gnss);
        } catch (RuntimeException ignored) {
        }
    }
}
