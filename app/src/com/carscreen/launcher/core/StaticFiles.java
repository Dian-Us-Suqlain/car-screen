package com.carscreen.launcher.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serves the phone remote's web app: a fixed list of files, each with its content type, read from
 * the APK's assets (or the repo's app/assets on the Mac dev server). No directory listing and no
 * path from the request ever reaches the file system, so nothing else can be fetched.
 *
 * <p>The app's code (HTML, JS, CSS, manifest, palette) is never cached, so a launcher update reaches
 * the phone on its next open. Fonts and icons don't change between versions and are cached, which
 * matters for the 860 KB Inter font on a hotspot.
 */
public final class StaticFiles implements Http.Handler {

    /** Reads an asset by its path under assets/ ("remote/app.js"); null when it's missing. */
    public interface Assets {
        byte[] read(String path);
    }

    private static final int NEVER = 0;
    private static final int WEEK = 7 * 24 * 3600;

    /** Served path → {asset path, content type, cache seconds}. */
    static final Map<String, Object[]> FILES;

    static {
        Map<String, Object[]> m = new LinkedHashMap<>();
        m.put("/", file("remote/index.html", "text/html; charset=utf-8", NEVER));
        m.put("/index.html", file("remote/index.html", "text/html; charset=utf-8", NEVER));
        m.put("/app.css", file("remote/app.css", "text/css; charset=utf-8", NEVER));
        m.put("/app.js", file("remote/app.js", "text/javascript; charset=utf-8", NEVER));
        m.put("/store.js", file("remote/store.js", "text/javascript; charset=utf-8", NEVER));
        m.put("/crypto.js", file("remote/crypto.js", "text/javascript; charset=utf-8", NEVER));
        m.put("/manifest.json", file("remote/manifest.json", "application/manifest+json; charset=utf-8", NEVER));
        m.put("/theme.json", file("theme.json", "application/json; charset=utf-8", NEVER));
        m.put("/icon.svg", file("remote/icon.svg", "image/svg+xml", WEEK));
        m.put("/icon-180.png", file("remote/icon-180.png", "image/png", WEEK));
        m.put("/icon-512.png", file("remote/icon-512.png", "image/png", WEEK));
        m.put("/fonts/Inter.ttf", file("fonts/Inter.ttf", "font/ttf", WEEK));
        m.put("/fonts/SpaceGrotesk.ttf", file("fonts/SpaceGrotesk.ttf", "font/ttf", WEEK));
        FILES = Collections.unmodifiableMap(m);
    }

    private static Object[] file(String asset, String type, int maxAge) {
        return new Object[] {asset, type, maxAge};
    }

    private final Assets assets;
    private final boolean keep;
    private final Map<String, byte[]> kept = new ConcurrentHashMap<>();

    /**
     * @param keep hold files in memory after the first read (the APK's assets never change while it
     *             runs); the dev server passes false so edits show on reload
     */
    public StaticFiles(Assets assets, boolean keep) {
        this.assets = assets;
        this.keep = keep;
    }

    public Router.Response handle(Http.Request r) {
        Object[] f = FILES.get(r.path);
        if (f == null) {
            return Router.json(404, "{\"ok\":false,\"error\":\"not_found\"}");
        }
        if (!r.method.equals("GET") && !r.method.equals("HEAD")) {
            return Router.json(405, "{\"ok\":false,\"error\":\"method\"}");
        }
        String asset = (String) f[0];
        byte[] body = keep ? kept.get(asset) : null;
        if (body == null) {
            body = assets.read(asset);
            if (body == null) {
                return Router.json(404, "{\"ok\":false,\"error\":\"not_found\"}");
            }
            if (keep) {
                kept.put(asset, body);
            }
        }
        return new Router.Response(200, (String) f[1], body, (Integer) f[2]);
    }
}
