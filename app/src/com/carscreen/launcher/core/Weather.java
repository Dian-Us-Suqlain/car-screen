package com.carscreen.launcher.core;

import java.util.List;
import java.util.Map;

/**
 * Current weather from an Open-Meteo forecast response (data CC BY 4.0, open-meteo.com), plus the
 * WMO weather-code → icon and words mapping. Pure so the parsing is tested on the Mac.
 */
public final class Weather {

    public final double temperature;
    public final int code;
    public final double windKmh;
    public final int humidity;
    public final boolean isDay;
    public final double high;
    public final double low;

    public Weather(double temperature, int code, double windKmh, int humidity, boolean isDay, double high, double low) {
        this.temperature = temperature;
        this.code = code;
        this.windKmh = windKmh;
        this.humidity = humidity;
        this.isDay = isDay;
        this.high = high;
        this.low = low;
    }

    /** The request path+query for a position (wind in km/h, local time zone). */
    public static String query(double lat, double lon) {
        return String.format(java.util.Locale.US,
                "/v1/forecast?latitude=%.3f&longitude=%.3f"
                        + "&current=temperature_2m,weather_code,wind_speed_10m,relative_humidity_2m,is_day"
                        + "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto",
                lat, lon);
    }

    /** Parses the response; null if anything required is missing. */
    public static Weather parse(String json) {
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
        Object daily = ((Map<?, ?>) root).get("daily");
        if (!(cur instanceof Map)) {
            return null;
        }
        Map<?, ?> c = (Map<?, ?>) cur;
        Double temp = num(c.get("temperature_2m"));
        Double code = num(c.get("weather_code"));
        if (temp == null || code == null) {
            return null;
        }
        Double wind = num(c.get("wind_speed_10m"));
        Double hum = num(c.get("relative_humidity_2m"));
        Double day = num(c.get("is_day"));
        double hi = Double.NaN;
        double lo = Double.NaN;
        if (daily instanceof Map) {
            hi = first(((Map<?, ?>) daily).get("temperature_2m_max"));
            lo = first(((Map<?, ?>) daily).get("temperature_2m_min"));
        }
        return new Weather(temp, (int) Math.round(code), wind == null ? Double.NaN : wind,
                hum == null ? -1 : (int) Math.round(hum), day == null || day >= 0.5, hi, lo);
    }

    private static Double num(Object o) {
        return o instanceof Double ? (Double) o : null;
    }

    private static double first(Object o) {
        if (o instanceof List && !((List<?>) o).isEmpty() && ((List<?>) o).get(0) instanceof Double) {
            return (Double) ((List<?>) o).get(0);
        }
        return Double.NaN;
    }

    /** Icon key (matches drawable ic_l_<key>) for a WMO code. */
    public static String icon(int code, boolean isDay) {
        if (code == 0 || code == 1) {
            return isDay ? "sun" : "moon_star";
        }
        if (code == 2) {
            return isDay ? "cloud_sun" : "cloud_moon";
        }
        if (code == 3) {
            return "cloud";
        }
        if (code == 45 || code == 48) {
            return "cloud_fog";
        }
        if (code >= 51 && code <= 57) {
            return "cloud_drizzle";
        }
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) {
            return "cloud_rain";
        }
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) {
            return "cloud_snow";
        }
        if (code >= 95 && code <= 99) {
            return "cloud_lightning";
        }
        return "cloud";
    }

    /** Short words for a WMO code. */
    public static String describe(int code, boolean isDay) {
        if (code == 0) {
            return isDay ? "Sunny" : "Clear night";
        }
        if (code == 1) {
            return isDay ? "Mostly sunny" : "Mostly clear";
        }
        if (code == 2) {
            return "Partly cloudy";
        }
        if (code == 3) {
            return "Overcast";
        }
        if (code == 45 || code == 48) {
            return "Fog";
        }
        if (code >= 51 && code <= 57) {
            return "Drizzle";
        }
        if (code >= 61 && code <= 65) {
            return code == 65 ? "Heavy rain" : "Rain";
        }
        if (code == 66 || code == 67) {
            return "Freezing rain";
        }
        if (code >= 71 && code <= 77) {
            return "Snow";
        }
        if (code >= 80 && code <= 82) {
            return "Showers";
        }
        if (code == 85 || code == 86) {
            return "Snow showers";
        }
        if (code >= 95) {
            return "Thunderstorm";
        }
        return "—";
    }
}
