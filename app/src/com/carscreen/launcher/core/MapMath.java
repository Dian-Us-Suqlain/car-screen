package com.carscreen.launcher.core;

/** Web-Mercator tile maths for the map card (pure Java, tested on the Mac). */
public final class MapMath {
    public static final double EARTH_RADIUS_M = 6371000.0;
    /** Web Mercator cannot show the poles; this is its latitude limit. */
    public static final double MAX_LAT = 85.05112878;

    private MapMath() {
    }

    /** Fractional tile X for a longitude at a zoom level. */
    public static double lonToTileX(double lon, int zoom) {
        return (lon + 180.0) / 360.0 * (1 << zoom);
    }

    /** Fractional tile Y for a latitude at a zoom level. */
    public static double latToTileY(double lat, int zoom) {
        double clamped = Math.max(-MAX_LAT, Math.min(MAX_LAT, lat));
        double r = Math.toRadians(clamped);
        return (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0 * (1 << zoom);
    }

    /** Great-circle distance in metres (haversine). */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
