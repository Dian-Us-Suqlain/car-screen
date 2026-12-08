package com.carscreen.launcher.core;

import java.util.Map;

/**
 * Air quality where the car is, as the US AQI number, from Open-Meteo's air quality API (no key; model
 * data from the Copernicus Atmosphere Monitoring Service, CC BY 4.0). Only the AQI is asked for and shown,
 * not PM2.5. It's model data on a 10–40 km grid, so on the worst smog days it can read below street sensors.
 */
public final class AirQuality {

    public static final String HOST = "https://air-quality-api.open-meteo.com";

    /** US EPA categories: upper bound of each band, the card's short label, and the EPA colour. */
    private static final int[] UPPER = {50, 100, 150, 200, 300, Integer.MAX_VALUE};
    private static final String[] LABELS = {
            "Good", "Moderate", "Unhealthy for some", "Unhealthy", "Very unhealthy", "Hazardous"};
    private static final int[] COLORS = {
            0xFF00E400, 0xFFFFFF00, 0xFFFF7E00, 0xFFFF0000, 0xFF8F3F97, 0xFF7E0023};

    public final int usAqi;

    public AirQuality(int usAqi) {
        this.usAqi = usAqi;
    }

    public static String query(double lat, double lon) {
        return String.format(java.util.Locale.US,
                "/v1/air-quality?latitude=%.3f&longitude=%.3f&current=us_aqi&timezone=auto", lat, lon);
    }

    /** The reading, or null when current.us_aqi is missing, not a number or negative. */
    public static AirQuality parse(String json) {
        Object root;
        try {
            root = JsonLite.parse(json);
        } catch (JsonLite.ParseException e) {
            return null;
        }
        if (!(root instanceof Map)) {
            return null;
        }
        Object cur = ((Map<?, ?>) root).get("current");
        if (!(cur instanceof Map)) {
            return null;
        }
        Object v = ((Map<?, ?>) cur).get("us_aqi");
        if (!(v instanceof Double) || ((Double) v).isNaN() || (Double) v < 0) {
            return null;
        }
        return new AirQuality((int) Math.round((Double) v));
    }

    /** 0 = Good … 5 = Hazardous. */
    public static int category(int aqi) {
        for (int i = 0; i < UPPER.length; i++) {
            if (aqi <= UPPER[i]) {
                return i;
            }
        }
        return UPPER.length - 1;
    }

    public static String label(int aqi) {
        return LABELS[category(aqi)];
    }

    /** The EPA colour for the dot (ARGB). */
    public static int color(int aqi) {
        return COLORS[category(aqi)];
    }

    /** "AQI 166 · Unhealthy". */
    public String text() {
        return "AQI " + usAqi + " · " + label(usAqi);
    }
}
