package com.carscreen.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.carscreen.launcher.core.NetUtil;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.core.ThemeSpec;
import com.carscreen.launcher.page.AllAppsSheet;
import com.carscreen.launcher.page.AppsPage;
import com.carscreen.launcher.page.DrivePage;
import com.carscreen.launcher.page.MediaPage;
import com.carscreen.launcher.ui.DesignFrame;
import com.carscreen.launcher.ui.NeonPager;
import com.carscreen.launcher.ui.PagePill;
import com.carscreen.launcher.ui.ThemeHost;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The home screen: three swipeable pages (Drive, Media, Apps) on a 1280×720 design canvas. */
public class MainActivity extends Activity {
    /** Opens the Apps page with every app showing (the phone remote's "apps"). */
    static final String EXTRA_DRAWER = "com.carscreen.launcher.DRAWER";
    /** "dawn", "day", "dusk" or "night" previews that theme; "auto" follows the sun again. */
    static final String EXTRA_THEME = "com.carscreen.launcher.THEME";
    /** Debug: `am start ... --ez com.carscreen.launcher.FAKE_DRIVE true` simulates a drive. */
    static final String EXTRA_FAKE_DRIVE = "com.carscreen.launcher.FAKE_DRIVE";
    /** Debug: `--es com.carscreen.launcher.FAKE_PLACE "31.5880,74.3100"` pins the Drive page there (screenshots). */
    static final String EXTRA_FAKE_PLACE = "com.carscreen.launcher.FAKE_PLACE";

    private static final int REQ_LOCATION = 1;
    private static final int REQ_AUDIO = 2;
    private static final int PAGE_DRIVE = 0;
    private static final int PAGE_APPS = 2;

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private AppLauncher apps;
    private NowPlaying nowPlaying;
    private ThemeHost themeHost;
    private SystemControls controls;
    private NeonPager pager;
    private DrivePage drivePage;
    private MediaPage mediaPage;
    private AppsPage appsPage;
    private AllAppsSheet allApps;
    private boolean askedLocation;

    /** The minute tick moves through dawn, day, dusk and night without reopening the launcher. */
    private final BroadcastReceiver timeTick = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            themeHost.recompute(true);
        }
    };

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        apps = AppLauncher.get(this);
        nowPlaying = new NowPlaying(this, new NowPlaying.Listener() {
            public void onNowPlaying(String line, boolean playing, Bitmap art, boolean available) {
                if (drivePage != null) {
                    drivePage.onNowPlaying();
                }
                if (mediaPage != null) {
                    mediaPage.onNowPlaying();
                }
            }
        });

        themeHost = new ThemeHost(loadThemeSpec());
        controls = new SystemControls(this, themeHost);
        pager = new NeonPager(this);
        drivePage = new DrivePage(this, themeHost, nowPlaying, versionName(), new Runnable() {
            public void run() {
                pager.setPage(1, true);
            }
        });
        mediaPage = new MediaPage(this, themeHost, nowPlaying, new Runnable() {
            public void run() {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            }
        });
        appsPage = new AppsPage(this, themeHost, controls, new AppsPage.Host() {
            public void open(String key, AppLauncher.App app) {
                Intent i = apps.intentForKey(key, app);
                if (i == null) {
                    Toast.makeText(MainActivity.this, app.label + " isn't installed on this screen", Toast.LENGTH_SHORT).show();
                    return;
                }
                startSafely(i, "Couldn't open " + app.label);
            }

            public void showAllApps() {
                MainActivity.this.showAllApps();
            }

            public String remoteAddress() {
                String ip = NetUtil.localIpv4();
                return ip == null ? null : "http://" + ip + ":" + RemoteService.PORT;
            }

            public boolean remoteCanOpenApps() {
                return Settings.canDrawOverlays(MainActivity.this);
            }

            public void allowRemoteToOpenApps() {
                requestOverlayPermission();
            }

            public boolean hasNowPlayingAccess() {
                return nowPlaying.hasAccess();
            }

            public void allowNowPlaying() {
                startSafely(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"),
                        "This screen has no notification access setting");
            }
        });
        allApps = new AllAppsSheet(this, new AllAppsSheet.Host() {
            public void openApp(AppLauncher.App app) {
                allApps.hide();
                startSafely(apps.launchIntent(app), "Couldn't open " + app.label);
            }

            public void openStockScreen() {
                startSafely(apps.stockHomeIntent(), "Couldn't open the stock screen");
            }

            public void openHomeSettings() {
                startSafely(new Intent(Settings.ACTION_HOME_SETTINGS), "No home-app setting found");
            }
        });
        pager.addPage(drivePage);
        pager.addPage(mediaPage);
        pager.addPage(appsPage);
        PagePill pill = new PagePill(this, pager);

        FrameLayout canvas = new FrameLayout(this);
        canvas.addView(pager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(PagePill.W, PagePill.H, Gravity.BOTTOM | Gravity.END);
        pp.rightMargin = 87;
        pp.bottomMargin = 46;
        canvas.addView(pill, pp);
        canvas.addView(allApps, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        DesignFrame frame = new DesignFrame(this);
        frame.addView(canvas);
        // "Screen off" covers the whole window, including any margin DesignFrame leaves around the canvas.
        FrameLayout root = new FrameLayout(this);
        root.addView(frame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(controls.offOverlay(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        readThemeOverride(getIntent());
        themeHost.addListener(drivePage);
        themeHost.addListener(mediaPage);
        themeHost.addListener(appsPage);
        themeHost.addListener(allApps);
        themeHost.addListener(pill);
        themeHost.addListener(controls);
        controls.addListener(appsPage);
        themeHost.addListener(new ThemeHost.Listener() {
            public void onTheme(ThemeHost t) {
                // The window paints the page colour once; nothing above it repaints the full screen.
                getWindow().setBackgroundDrawable(new ColorDrawable(t.color(com.carscreen.launcher.core.Palette.BG)));
            }
        });
        hideNavBar();
        startRemote();
        readFakeDrive(getIntent());
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_DRAWER, false)) {
            pager.setPage(PAGE_APPS, false);
            showAllApps();
        }
    }

    private void readFakeDrive(Intent intent) {
        if (intent != null && intent.hasExtra(EXTRA_FAKE_DRIVE)) {
            drivePage.setFakeDrive(intent.getBooleanExtra(EXTRA_FAKE_DRIVE, false));
        }
        String place = intent == null ? null : intent.getStringExtra(EXTRA_FAKE_PLACE);
        if (place != null) {
            String[] p = place.split(",");
            try {
                drivePage.setFakePlace(Double.parseDouble(p[0].trim()), Double.parseDouble(p[1].trim()));
            } catch (RuntimeException e) {
                android.util.Log.w("CarScreen", "FAKE_PLACE wants \"lat,lon\", got " + place);
            }
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "0";
        }
    }

    /** assets/theme.json, or the built-in theme if it is missing or broken (never fails). */
    private ThemeSpec loadThemeSpec() {
        try (InputStream in = getAssets().open("theme.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            ThemeSpec spec = ThemeSpec.parse(out.toString("UTF-8"));
            if (spec.warning != null) {
                android.util.Log.w("CarScreen", spec.warning);
            }
            return spec;
        } catch (java.io.IOException e) {
            android.util.Log.w("CarScreen", "theme.json unreadable, using the built-in theme", e);
            return ThemeSpec.defaults();
        }
    }

    private void readThemeOverride(Intent intent) {
        if (intent == null) {
            return;
        }
        String t = intent.getStringExtra(EXTRA_THEME);
        if (t != null) {
            themeHost.force(ThemePhase.parse(t)); // "auto" (or anything unknown) parses to null = follow the sun
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        controls.wake();
        readThemeOverride(intent);
        readFakeDrive(intent);
        if (intent.getBooleanExtra(EXTRA_DRAWER, false)) {
            pager.setPage(PAGE_APPS, true);
            showAllApps();
        } else {
            allApps.hide();
            // Home pressed while the launcher is showing: back to the Drive page, like a phone launcher.
            if (intent.getStringExtra(EXTRA_THEME) == null && !intent.hasExtra(EXTRA_FAKE_DRIVE)
                    && !intent.hasExtra(EXTRA_FAKE_PLACE)) {
                pager.setPage(PAGE_DRIVE, true);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(timeTick, new IntentFilter(Intent.ACTION_TIME_TICK));
        themeHost.recompute(true);
        askForLocation();
        nowPlaying.start();
        drivePage.onResume();
        mediaPage.onResume();
        appsPage.onResume();
        if (allApps.showing()) {
            refreshAllApps();
        }
    }

    @Override
    protected void onPause() {
        try {
            unregisterReceiver(timeTick);
        } catch (IllegalArgumentException ignored) {
        }
        controls.wake(); // "Screen off" only lasts while the launcher is in front
        nowPlaying.stop();
        drivePage.onPause();
        mediaPage.onPause();
        appsPage.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        drivePage.release();
        mediaPage.release();
        appsPage.release();
        bg.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideNavBar();
        }
    }

    /**
     * Full-screen launcher: hide the top status bar and the bottom navigation bar while the home
     * screen is showing (the design draws its own clock, Wi-Fi and Bluetooth). The unit's factory
     * menu can't remove the status bar (it only picks which buttons it shows), so we ask for it per
     * window. A swipe down from the top edge brings it back briefly; other apps keep their bars.
     * FLAG_FULLSCREEN is the older switch some vendor SystemUIs still honour, so both are set.
     */
    private void hideNavBar() {
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) {
            c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    public void onBackPressed() {
        if (controls.screenOff()) {
            controls.wake();
        } else if (allApps.showing()) {
            allApps.hide();
        } else if (pager.page() != PAGE_DRIVE) {
            pager.setPage(PAGE_DRIVE, true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == REQ_AUDIO) {
            mediaPage.onAudioPermission();
        }
        if (requestCode == REQ_LOCATION) {
            drivePage.onResume(); // its speed source starts once location is allowed
        }
    }

    // ---------------------------------------------------------------- actions

    /** Location drives the speed, the weather and the sun times; ask once per launch. */
    private void askForLocation() {
        if (askedLocation || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        askedLocation = true;
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
    }

    private void showAllApps() {
        allApps.show(apps.apps());
        refreshAllApps();
    }

    /** Reloads the installed apps off the main thread, then updates the sheet. */
    private void refreshAllApps() {
        bg.execute(new Runnable() {
            public void run() {
                apps.refresh();
                final List<AppLauncher.App> all = apps.apps();
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!isDestroyed()) {
                            allApps.setApps(all);
                        }
                    }
                });
            }
        });
    }

    private void startSafely(Intent i, String error) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
        }
    }

    private void startRemote() {
        try {
            startForegroundService(new Intent(this, RemoteService.class));
        } catch (RuntimeException e) {
            android.util.Log.w("CarScreen", "phone remote could not start", e);
        }
    }

    private void requestOverlayPermission() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            startSafely(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                    "This screen has no “Display over other apps” setting");
        }
    }
}
