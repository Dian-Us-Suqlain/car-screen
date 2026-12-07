package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;

import com.carscreen.launcher.core.MapMath;
import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Live map for the Drive card: raster tiles around the car, north-up, the car fixed at (anchorX,
 * anchorY). Tiles come from the theme's tile URL with a proper User-Agent (OSM tile policy), are
 * kept in memory and in a 50 MB disk cache for 7 days, and are re-coloured for the dark palettes.
 * The view slides smoothly between GPS fixes and draws the recent trail in the speed colour.
 */
public final class MapView extends View {

    public static final int ZOOM = 16;
    private static final int TILE = 256;
    private static final long DISK_MAX_BYTES = 50L * 1024 * 1024;
    private static final long DISK_MAX_AGE_MS = 7L * 24 * 3600 * 1000;
    private static final int TRAIL_MAX = 90;

    private final String tileUrl;
    private final String userAgent;
    private final File diskDir;
    private final LruCache<String, Bitmap> memory = new LruCache<>(40);
    private final Set<String> pending = new HashSet<>();
    private final ExecutorService net = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint tilePaint = new Paint();
    private final Paint trail = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trailPath = new Path();
    private final ArrayDeque<double[]> points = new ArrayDeque<>();
    private final float anchorX;
    private final float anchorY;

    private boolean hasPos;
    private double wx;
    private double wy;
    private double fromX;
    private double fromY;
    private double toX;
    private double toY;
    private boolean gliding;
    private long glideStart;
    private long glideMs;
    private int bg;
    private int speedColor;
    private boolean dark = true;
    private boolean offline;
    private boolean styled;
    /** Bumped on a style change so tiles loaded in the old style are thrown away. */
    private volatile int generation;

    public MapView(Context context, String tileUrl, String version, float anchorX, float anchorY) {
        super(context);
        this.tileUrl = tileUrl;
        this.userAgent = "CarScreenLauncher/" + version + " (open-source Android head-unit launcher)";
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        diskDir = new File(context.getCacheDir(), "tiles");
        diskDir.mkdirs();
        trail.setStyle(Paint.Style.STROKE);
        trail.setStrokeCap(Paint.Cap.ROUND);
        trail.setStrokeJoin(Paint.Join.ROUND);
        net.execute(new Runnable() {
            public void run() {
                trimDisk();
            }
        });
    }

    public void setTheme(ThemeHost t, int speedColor) {
        bg = t.color(Palette.MAP);
        boolean d = !t.light();
        if (d != dark || !styled) {
            // Tiles are re-coloured once when they load (see recolour), so a style change drops the cache.
            dark = d;
            styled = true;
            memory.evictAll();
            generation++;
        }
        setSpeedColor(speedColor);
        invalidate();
    }

    public void setSpeedColor(int c) {
        if (c != speedColor) {
            speedColor = c;
            invalidate();
        }
    }

    public boolean hasPosition() {
        return hasPos;
    }

    /** True when the last tile requests all failed (no network). */
    public boolean isOffline() {
        return offline;
    }

    /** A new fix: glide there over `glideMs` (about the time between fixes). */
    public void moveTo(double lat, double lon, long glideMillis) {
        double x = MapMath.lonToTileX(lon, ZOOM) * TILE;
        double y = MapMath.latToTileY(lat, ZOOM) * TILE;
        if (!hasPos || Math.hypot(x - wx, y - wy) > 600) { // first fix or a jump: no glide
            hasPos = true;
            wx = x;
            wy = y;
            points.clear();
            points.add(new double[]{x, y});
            invalidate();
            return;
        }
        if (Math.hypot(x - wx, y - wy) < 3 && !gliding) {
            return; // parked GPS jitter (a few metres): not worth a glide and a redraw
        }
        double[] last = points.peekLast();
        if (last == null || Math.hypot(x - last[0], y - last[1]) > 3) {
            points.add(new double[]{x, y});
            while (points.size() > TRAIL_MAX) {
                points.removeFirst();
            }
        }
        fromX = wx;
        fromY = wy;
        toX = x;
        toY = y;
        glideStart = android.os.SystemClock.elapsedRealtime();
        glideMs = Math.max(100, glideMillis);
        gliding = true;
    }

    /** Called by the page's frame loop: moves along the current glide. Returns true while moving. */
    public boolean tick(long nowMs) {
        if (!gliding) {
            return false;
        }
        float f = Math.min(1f, (nowMs - glideStart) / (float) glideMs);
        wx = fromX + (toX - fromX) * f;
        wy = fromY + (toY - fromY) * f;
        gliding = f < 1f;
        invalidate();
        return true;
    }

    public void release() {
        net.shutdownNow();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!hasPos) {
            c.drawColor(bg);
            return;
        }
        tilePaint.setColor(bg);
        double left = wx - anchorX;
        double top = wy - anchorY;
        int n = 1 << ZOOM;
        int tx0 = (int) Math.floor(left / TILE);
        int ty0 = (int) Math.floor(top / TILE);
        int tx1 = (int) Math.floor((left + getWidth()) / TILE);
        int ty1 = (int) Math.floor((top + getHeight()) / TILE);
        for (int ty = ty0; ty <= ty1; ty++) {
            if (ty < 0 || ty >= n) {
                continue;
            }
            for (int tx = tx0; tx <= tx1; tx++) {
                Bitmap b = tile(((tx % n) + n) % n, ty);
                float x = (float) (tx * TILE - left);
                float y = (float) (ty * TILE - top);
                if (b != null) {
                    c.drawBitmap(b, x, y, null); // already re-coloured: a plain copy, no per-pixel filter
                } else {
                    c.drawRect(x, y, x + TILE, y + TILE, tilePaint); // gap until the tile arrives
                }
            }
        }
        if (points.size() > 1) {
            trailPath.reset();
            boolean first = true;
            for (double[] p : points) {
                float x = (float) (p[0] - left);
                float y = (float) (p[1] - top);
                if (first) {
                    trailPath.moveTo(x, y);
                    first = false;
                } else {
                    trailPath.lineTo(x, y);
                }
            }
            trailPath.lineTo(anchorX, anchorY);
            trail.setColor(NeonColor.withAlpha(speedColor, 60));
            trail.setStrokeWidth(12);
            c.drawPath(trailPath, trail);
            trail.setColor(speedColor);
            trail.setStrokeWidth(5);
            c.drawPath(trailPath, trail);
        }
    }

    private Bitmap tile(final int x, final int y) {
        final String key = ZOOM + "_" + x + "_" + y;
        Bitmap b = memory.get(key);
        if (b != null || pending.contains(key)) {
            return b;
        }
        pending.add(key);
        final int gen = generation;
        final boolean darkNow = dark;
        net.execute(new Runnable() {
            public void run() {
                Bitmap raw = load(key, x, y);
                final Bitmap loaded = raw == null ? null : recolour(raw, darkNow);
                main.post(new Runnable() {
                    public void run() {
                        pending.remove(key);
                        if (gen != generation) {
                            return; // loaded for the previous style
                        }
                        if (loaded != null) {
                            memory.put(key, loaded);
                            offline = false;
                            invalidate();
                        } else {
                            offline = true;
                        }
                    }
                });
            }
        });
        return null;
    }

    /** Applies the style's colour matrix once, off the main thread, into an opaque RGB_565 tile (half the memory). */
    private static Bitmap recolour(Bitmap src, boolean darkStyle) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.RGB_565);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(darkStyle ? darkMatrix() : dayMatrix()));
        new Canvas(out).drawBitmap(src, 0, 0, p);
        src.recycle();
        return out;
    }

    /** Disk first (if fresh), then the network; writes what it downloads. Background thread. */
    private Bitmap load(String key, int x, int y) {
        File f = new File(diskDir, key + ".png");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < DISK_MAX_AGE_MS) {
            Bitmap b = BitmapFactory.decodeFile(f.getPath());
            if (b != null) {
                return b;
            }
        }
        HttpURLConnection con = null;
        try {
            String url = tileUrl.replace("{z}", String.valueOf(ZOOM))
                    .replace("{x}", String.valueOf(x)).replace("{y}", String.valueOf(y));
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(6000);
            con.setReadTimeout(8000);
            con.setRequestProperty("User-Agent", userAgent);
            if (con.getResponseCode() != 200) {
                return staleOrNull(f);
            }
            byte[] data;
            try (InputStream in = con.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int r;
                while ((r = in.read(buf)) > 0) {
                    out.write(buf, 0, r);
                }
                data = out.toByteArray();
            }
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (b != null) {
                try (OutputStream os = new FileOutputStream(f)) {
                    os.write(data);
                }
            }
            return b;
        } catch (Exception e) {
            return staleOrNull(f);
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
    }

    /** Offline: an old cached tile is better than none. */
    private static Bitmap staleOrNull(File f) {
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    private void trimDisk() {
        File[] files = diskDir.listFiles();
        if (files == null) {
            return;
        }
        long total = 0;
        for (File f : files) {
            total += f.length();
        }
        if (total <= DISK_MAX_BYTES) {
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (File f : files) {
            if (total <= DISK_MAX_BYTES * 8 / 10) {
                break;
            }
            total -= f.length();
            f.delete();
        }
    }

    /** Dark palettes: invert, rotate hue 180° so water/parks keep their colour, then dim and cool. */
    static ColorMatrix darkMatrix() {
        ColorMatrix invert = new ColorMatrix(new float[]{
                -1, 0, 0, 0, 255,
                0, -1, 0, 0, 255,
                0, 0, -1, 0, 255,
                0, 0, 0, 1, 0});
        ColorMatrix hue180 = new ColorMatrix(new float[]{
                -0.574f, 1.430f, 0.144f, 0, 0,
                0.426f, 0.430f, 0.144f, 0, 0,
                0.426f, 1.430f, -0.856f, 0, 0,
                0, 0, 0, 1, 0});
        ColorMatrix sat = new ColorMatrix();
        sat.setSaturation(0.55f);
        ColorMatrix dim = new ColorMatrix();
        dim.setScale(0.62f, 0.66f, 0.78f, 1f);
        ColorMatrix out = new ColorMatrix();
        out.setConcat(hue180, invert);
        out.postConcat(sat);
        out.postConcat(dim);
        return out;
    }

    /** Day: slightly muted so the neon accents stay the loudest thing on screen. */
    static ColorMatrix dayMatrix() {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0.6f);
        return m;
    }
}
