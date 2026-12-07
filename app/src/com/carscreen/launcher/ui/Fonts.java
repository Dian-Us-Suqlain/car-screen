package com.carscreen.launcher.ui;

import android.content.res.AssetManager;
import android.graphics.Typeface;

import java.util.HashMap;
import java.util.Map;

/**
 * The design's two typefaces, bundled as variable fonts (SIL OFL, licences in assets/fonts):
 * Inter for text and Space Grotesk for numbers. Each weight is built once and cached.
 */
public final class Fonts {

    private static final Map<String, Typeface> CACHE = new HashMap<>();

    private Fonts() {
    }

    public static Typeface inter(AssetManager assets, int weight) {
        return load(assets, "fonts/Inter.ttf", weight);
    }

    public static Typeface grotesk(AssetManager assets, int weight) {
        return load(assets, "fonts/SpaceGrotesk.ttf", weight);
    }

    private static synchronized Typeface load(AssetManager assets, String path, int weight) {
        String key = path + "@" + weight;
        Typeface t = CACHE.get(key);
        if (t == null) {
            try {
                t = new Typeface.Builder(assets, path)
                        .setFontVariationSettings("'wght' " + weight)
                        .setWeight(weight)
                        .setFallback("sans-serif") // borrow glyphs the font lacks (°, ↑) instead of drawing nothing
                        .build();
            } catch (RuntimeException e) {
                t = null;
            }
            if (t == null) {
                t = Typeface.create(Typeface.SANS_SERIF, weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
            }
            CACHE.put(key, t);
        }
        return t;
    }
}
