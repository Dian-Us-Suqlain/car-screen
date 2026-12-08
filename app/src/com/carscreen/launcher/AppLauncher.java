package com.carscreen.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import com.carscreen.launcher.core.DriveSession;
import com.carscreen.launcher.core.RadioTune;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds the apps behind each tile. Head-unit vendors use their own package names for
 * BT Music, Radio and Phone, so tiles match by known package first, then by app label.
 */
public final class AppLauncher {

    public static final class App {
        public final String label;
        final String labelLower;
        public final String pkg;
        public final String cls;
        final ResolveInfo info;

        App(String label, String pkg, String cls, ResolveInfo info) {
            this.label = label;
            this.labelLower = label.toLowerCase(Locale.ROOT);
            this.pkg = pkg;
            this.cls = cls;
            this.info = info;
        }
    }

    /** Exact screens (package/full class) — needed where one app has several entries, like phoneconnect. */
    private static final Map<String, String[]> COMPONENTS = new HashMap<>();
    private static final Map<String, String[]> PACKAGES = new HashMap<>();
    private static final Map<String, String[]> LABELS = new HashMap<>();

    static {
        // This unit runs the iMotor platform (auto_rk_t10); its own apps come first.
        COMPONENTS.put("carplay", new String[]{"com.imotor.phoneconnect/com.imotor.phoneconnect.Carplay"});
        PACKAGES.put("maps", new String[]{"com.google.android.apps.maps", "com.waze"});
        PACKAGES.put("youtube", new String[]{"com.google.android.youtube"});
        PACKAGES.put("spotify", new String[]{"com.spotify.music"});
        PACKAGES.put("btmusic", new String[]{"com.imotor.btmusic"});
        PACKAGES.put("radio", new String[]{"com.imotor.fmam"});
        PACKAGES.put("phone", new String[]{"com.imotor.contacts"});
        PACKAGES.put("music", new String[]{"com.imotor.music"});
        PACKAGES.put("settings", new String[]{"com.android.settings"});
        LABELS.put("carplay", new String[]{"carplay"});
        LABELS.put("music", new String[]{"music"});
        LABELS.put("maps", new String[]{"maps", "google maps", "waze", "navigation", "navi"});
        LABELS.put("youtube", new String[]{"youtube"});
        LABELS.put("spotify", new String[]{"spotify"});
        LABELS.put("btmusic", new String[]{"bt music", "bluetooth music", "btmusic", "bt audio", "bluetooth audio", "a2dp"});
        LABELS.put("radio", new String[]{"radio", "fm radio", "fm"});
        LABELS.put("phone", new String[]{"bt phone", "bluetooth phone", "phone", "dialer"});
    }

    private static AppLauncher instance;

    public static synchronized AppLauncher get(Context context) {
        if (instance == null) {
            instance = new AppLauncher(context.getApplicationContext());
        }
        return instance;
    }

    private final Context ctx;
    private final PackageManager pm;
    private volatile List<App> apps = Collections.emptyList();
    private volatile long loadedAt;

    private AppLauncher(Context ctx) {
        this.ctx = ctx;
        this.pm = ctx.getPackageManager();
    }

    /** Reloads the list of launchable apps. Call off the main thread. */
    public synchronized void refresh() {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(main, 0);
        List<App> out = new ArrayList<>();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null) {
                continue;
            }
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName())) {
                continue;
            }
            CharSequence l = ri.loadLabel(pm);
            out.add(new App(l == null ? pkg : l.toString(), pkg, ri.activityInfo.name, ri));
        }
        Collections.sort(out, new Comparator<App>() {
            public int compare(App a, App b) {
                return a.labelLower.compareTo(b.labelLower);
            }
        });
        apps = out;
        loadedAt = SystemClock.elapsedRealtime();
    }

    void refreshIfStale(long maxAgeMs) {
        if (loadedAt == 0 || SystemClock.elapsedRealtime() - loadedAt > maxAgeMs) {
            refresh();
        }
    }

    public List<App> apps() {
        return apps;
    }

    /** The installed app for a tile id, or null. */
    public App find(String id) {
        List<App> list = apps;
        String[] comps = COMPONENTS.get(id);
        if (comps != null) {
            for (String c : comps) {
                for (App a : list) {
                    if ((a.pkg + "/" + a.cls).equals(c)) {
                        return a;
                    }
                }
            }
        }
        String[] pkgs = PACKAGES.get(id);
        if (pkgs != null) {
            for (String p : pkgs) {
                for (App a : list) {
                    if (a.pkg.equals(p)) {
                        return a;
                    }
                }
            }
        }
        String[] labels = LABELS.get(id);
        if (labels == null) {
            return null;
        }
        for (String l : labels) {
            for (App a : list) {
                if (a.labelLower.equals(l)) {
                    return a;
                }
            }
        }
        // Looser match only for longer words, so "fm" does not match unrelated apps.
        for (String l : labels) {
            if (l.length() < 4) {
                continue;
            }
            for (App a : list) {
                if (a.labelLower.contains(l)) {
                    return a;
                }
            }
        }
        return null;
    }

    /**
     * A theme.json key: a tile id ("radio"), a package name (has a dot) or one screen of a package
     * ("package/class", for apps with several, like phoneconnect). The installed app, or null.
     */
    public App findKey(String key) {
        if (key.indexOf('.') < 0) {
            return find(key);
        }
        boolean screen = key.indexOf('/') >= 0;
        for (App a : apps) {
            if (screen ? (a.pkg + "/" + a.cls).equals(key) : a.pkg.equals(key)) {
                return a;
            }
        }
        return null;
    }

    /** Opens a theme.json key: tile ids keep their special cases (exact screens, Settings), packages open directly. */
    public Intent intentForKey(String key, App app) {
        if (key.indexOf('.') < 0) {
            return intentFor(key);
        }
        return app == null ? null : launchIntent(app);
    }

    public Drawable icon(App a) {
        try {
            return a.info.loadIcon(pm);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public Intent launchIntent(App a) {
        return new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(a.pkg, a.cls))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    /** The intent for a tile or remote target, or null when nothing on the unit can handle it. */
    public Intent intentFor(String id) {
        switch (id) {
            case "home":
                return new Intent(ctx, MainActivity.class);
            case "apps":
                return new Intent(ctx, MainActivity.class).putExtra(MainActivity.EXTRA_DRAWER, true);
            case "settings":
                return new Intent(Settings.ACTION_SETTINGS);
            case "stock":
                return stockHomeIntent();
            default:
                break;
        }
        if (apps.isEmpty()) {
            refresh();
        }
        App a = find(id);
        if (a != null) {
            return launchIntent(a);
        }
        Intent fallback = null;
        if ("maps".equals(id)) {
            fallback = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="));
        } else if ("youtube".equals(id)) {
            fallback = new Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com"));
        } else if ("spotify".equals(id)) {
            fallback = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.spotify.music"));
        }
        if (fallback != null && fallback.resolveActivity(pm) != null) {
            return fallback;
        }
        return null;
    }

    // ---------------------------------------------------------------- radio on its default station

    private static final long RADIO_FALLBACK_MS = 1500;
    private DriveSession drive; // created on first use, from the saved state
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile RadioTune radioDefault;
    private volatile int launcherPauses;
    private volatile boolean launcherInFront;

    /** From theme.json's "radioDefault"; null turns the retune off. */
    public void setRadioDefault(RadioTune tune) {
        radioDefault = tune;
    }

    /** The launcher calls this from onResume and onPause, so a pending fallback can tell what happened. */
    public void noteLauncherInFront(boolean inFront) {
        launcherInFront = inFront;
        if (!inFront) {
            launcherPauses++;
        }
    }

    /**
     * True on the first radio open of each drive. The state is kept in prefs, so a launcher restart in
     * the middle of a drive (Android reclaiming memory) isn't taken for a new drive.
     */
    private synchronized boolean firstRadioOpen() {
        SharedPreferences prefs = ctx.getSharedPreferences("radio", Context.MODE_PRIVATE);
        if (drive == null) {
            drive = new DriveSession(prefs.getLong("lastSleepMs", -1));
        }
        boolean first = drive.takeFirstOpen(SystemClock.elapsedRealtime(), SystemClock.uptimeMillis());
        prefs.edit().putLong("lastSleepMs", drive.lastSleepMs()).apply();
        return first;
    }

    private synchronized void giveBackFirstOpen() {
        drive.giveBack();
        ctx.getSharedPreferences("radio", Context.MODE_PRIVATE).edit().putLong("lastSleepMs", drive.lastSleepMs()).apply();
    }

    /**
     * On the first radio open of each drive, opens the radio through its tune command (it starts playing
     * the default station and shows its screen) and returns true; the caller then skips its own launch.
     * Otherwise returns false. If the launcher was in front, the plain launch intent follows 1.5 s later
     * unless the launcher has gone to the background meanwhile (the radio came up), so a broken vendor
     * command still opens the radio (just not retuned). From the phone remote with the launcher in the
     * background there's no such signal, so there's no fallback: it could cover an app you've switched to.
     */
    public boolean openRadioTuned(final App app) {
        final RadioTune tune = radioDefault;
        if (app == null || tune == null || !RadioTune.PACKAGE.equals(app.pkg) || !firstRadioOpen()) {
            return false;
        }
        Intent cmd = new Intent(RadioTune.ACTION)
                .setPackage(RadioTune.PACKAGE)
                .putExtra(RadioTune.EXTRA_ACTION, RadioTune.PLAY)
                .putExtra(RadioTune.EXTRA_TYPE, tune.band)
                .putExtra(RadioTune.EXTRA_FREQUENCY, tune.khz);
        try {
            ctx.sendBroadcast(cmd);
        } catch (RuntimeException e) {
            giveBackFirstOpen(); // the next open tries again
            return false;
        }
        android.util.Log.i("CarScreen", "radio: first open this drive, tuning to " + tune);
        if (!launcherInFront) {
            return true;
        }
        final int pausesAtSend = launcherPauses;
        main.postDelayed(new Runnable() {
            public void run() {
                if (launcherPauses != pausesAtSend) {
                    return; // the radio came to the front (and maybe you've already left it)
                }
                try {
                    ctx.startActivity(launchIntent(app));
                } catch (RuntimeException e) {
                    android.util.Log.w("CarScreen", "radio: fallback launch failed", e);
                }
            }
        }, RADIO_FALLBACK_MS);
        return true;
    }

    /** The unit's original home screen, so the owner can always get back to it. */
    public Intent stockHomeIntent() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : pm.queryIntentActivities(home, 0)) {
            if (ri.activityInfo == null) {
                continue;
            }
            String pkg = ri.activityInfo.packageName;
            // com.android.settings only offers a "FallbackHome" placeholder.
            if (pkg.equals(ctx.getPackageName()) || pkg.equals("com.android.settings")) {
                continue;
            }
            return new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .setComponent(new ComponentName(pkg, ri.activityInfo.name));
        }
        return new Intent(Settings.ACTION_HOME_SETTINGS);
    }
}
