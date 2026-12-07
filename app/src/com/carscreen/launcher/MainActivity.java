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
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import com.carscreen.launcher.core.MapMath;
import com.carscreen.launcher.core.NetUtil;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.core.ThemeSpec;
import com.carscreen.launcher.page.DrivePage;
import com.carscreen.launcher.page.MediaPage;
import com.carscreen.launcher.ui.DesignFrame;
import com.carscreen.launcher.ui.NeonPager;
import com.carscreen.launcher.ui.PagePill;
import com.carscreen.launcher.ui.ThemeHost;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** The CarPlay-style home screen: map card, clock, app tiles and a now-playing bar, day or night. */
public class MainActivity extends Activity {
    static final String EXTRA_DRAWER = "com.carscreen.launcher.DRAWER";
    /** "dawn", "day", "dusk" or "night" previews that theme; "auto" follows the sun again. */
    static final String EXTRA_THEME = "com.carscreen.launcher.THEME";

    /** Colour scheme that flips between day (light) and night (dark). */
    private static final class Palette {
        final int bg, card, text, label, subtext, mapOnText;
        final boolean darkMap;

        Palette(int bg, int card, int text, int label, int subtext, int mapOnText, boolean darkMap) {
            this.bg = bg;
            this.card = card;
            this.text = text;
            this.label = label;
            this.subtext = subtext;
            this.mapOnText = mapOnText;
            this.darkMap = darkMap;
        }
    }

    private static final Palette NIGHT = new Palette(
            0xFF000000, 0xFF1C1C1E, 0xFFFFFFFF, 0xFFEBEBF5, 0x99EBEBF5, 0xFFFFFFFF, true);
    private static final Palette DAY = new Palette(
            0xFFF2F2F7, 0xFFFFFFFF, 0xFF1C1C1E, 0xFF1C1C1E, 0x993C3C43, 0xFF1C1C1E, false);

    private static final int ACCENT = 0xFF0A84FF;
    private static final int WARN = 0xFFFF9F0A;
    private static final int MAP_ZOOM = 16;
    private static final int TILE_PX = 256;
    private static final int REQ_LOCATION = 1;
    private static final int REQ_AUDIO = 2;
    private static final String TILE_URL = "https://tile.openstreetmap.org/%d/%d/%d.png";

    /** id, label, colour, fallback glyph (used until the real app icon is found). */
    private static final String[][] TILES = {
            {"maps", "Maps", "#30B0C7", "➤"},
            {"youtube", "YouTube", "#FF0000", "▶"},
            {"spotify", "Spotify", "#1DB954", "♫"},
            {"btmusic", "BT Music", "#0A84FF", "♪"},
            {"carplay", "CarPlay", "#2C2C2E", "CP"},
            {"radio", "Radio", "#FF9F0A", "FM"},
            {"phone", "Phone", "#30D158", "✆"},
            {"music", "Music", "#FF375F", "♬"},
            {"apps", "Apps", "#5E5CE6", "⋯"},
            {"settings", "Settings", "#8E8E93", "⚙"},
    };

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final ExecutorService mapExec = Executors.newSingleThreadExecutor();
    private final AtomicInteger mapToken = new AtomicInteger();
    private final LruCache<String, Bitmap> tileCache = new LruCache<>(24);
    private final Map<String, ImageView> tileIcons = new HashMap<>();
    private final Map<String, TextView> tileGlyphs = new HashMap<>();
    private final Map<String, GradientDrawable> tileBackgrounds = new HashMap<>();
    private final List<TextView> labelViews = new ArrayList<>();

    private Palette palette = NIGHT;
    private AppLauncher apps;
    private NowPlaying nowPlaying;
    private View rootView;
    private FrameLayout drawer;
    private AppsAdapter drawerAdapter;
    private FrameLayout mapCard;
    private GradientDrawable mapCardBg;
    private TextView mapTitle;
    private ImageView mapImage;
    private TextView mapStatus;
    private TextView dateView;
    private TextView remoteHint;
    private TextClock timeView;
    private TextView overlayPill;
    private TextView notifPill;
    private LinearLayout nowBar;
    private GradientDrawable nowBarBg;
    private ImageView nowArt;
    private TextView nowText;
    private TextView nowPlayPause;
    private LocationManager locationManager;
    private boolean locationActive;
    private boolean askedLocation;
    private double renderedLat = Double.NaN;
    private double renderedLon = Double.NaN;
    private boolean lastNight;
    private ThemeHost themeHost;
    private NeonPager pager;
    private DesignFrame frame;
    private DrivePage drivePage;
    private MediaPage mediaPage;
    /** Debug: `am start ... --ez com.carscreen.launcher.FAKE_DRIVE true` simulates a drive. */
    static final String EXTRA_FAKE_DRIVE = "com.carscreen.launcher.FAKE_DRIVE";
    /** Pages: 0 Drive, 1 Media, 2 the previous home screen (until the Apps page replaces it in phase 4). */
    private static final int PAGE_DRIVE = 0;
    private static final int PAGE_APPS = 2;

    private final LocationListener locationListener = new LocationListener() {
        public void onLocationChanged(Location location) {
            onLocation(location);
        }

        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        public void onProviderEnabled(String provider) {
        }

        public void onProviderDisabled(String provider) {
        }
    };

    /** The minute tick flips day<->night at the boundary without reopening the launcher. */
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
                showNowPlaying(line, playing, art, available);
                if (drivePage != null) {
                    drivePage.onNowPlaying();
                }
                if (mediaPage != null) {
                    mediaPage.onNowPlaying();
                }
            }
        });

        FrameLayout root = new FrameLayout(this);
        rootView = root;

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(16), dp(16), dp(16), dp(12));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.addView(buildMapCard(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.42f));
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(buildHeader(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        right.addView(buildGrid(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.58f);
        rp.leftMargin = dp(16);
        main.addView(right, rp);
        column.addView(main, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = dp(12);
        column.addView(buildNowBar(), np);

        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawer = buildDrawer();
        drawer.setVisibility(View.GONE);
        root.addView(drawer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // The previous home screen becomes page 3, lifted 108 design px so the page pill doesn't cover its now-playing bar.
        FrameLayout legacy = new FrameLayout(this);
        legacy.setPadding(0, 0, 0, 108);
        legacy.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        themeHost = new ThemeHost(loadThemeSpec());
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
        pager.addPage(drivePage);
        pager.addPage(mediaPage);
        pager.addPage(legacy);
        PagePill pill = new PagePill(this, pager);

        FrameLayout canvas = new FrameLayout(this);
        canvas.addView(pager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(PagePill.W, PagePill.H, Gravity.BOTTOM | Gravity.END);
        pp.rightMargin = 87;
        pp.bottomMargin = 46;
        canvas.addView(pill, pp);
        frame = new DesignFrame(this);
        frame.addView(canvas);
        setContentView(frame);

        readThemeOverride(getIntent());
        themeHost.addListener(drivePage);
        themeHost.addListener(mediaPage);
        themeHost.addListener(pill);
        themeHost.addListener(new ThemeHost.Listener() {
            public void onTheme(ThemeHost t) {
                applyThemeForNow();
                // The window paints the page colour once; nothing above it repaints the full screen.
                int bg = t.color(com.carscreen.launcher.core.Palette.BG);
                getWindow().setBackgroundDrawable(new ColorDrawable(bg));
            }
        });
        hideNavBar();
        startRemote();
        readFakeDrive(getIntent());
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_DRAWER, false)) {
            pager.setPage(PAGE_APPS, false);
            showDrawer();
        }
    }

    private void readFakeDrive(Intent intent) {
        if (intent != null && intent.hasExtra(EXTRA_FAKE_DRIVE)) {
            drivePage.setFakeDrive(intent.getBooleanExtra(EXTRA_FAKE_DRIVE, false));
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
        readThemeOverride(intent);
        readFakeDrive(intent);
        if (intent.getBooleanExtra(EXTRA_DRAWER, false)) {
            pager.setPage(PAGE_APPS, true);
            showDrawer();
        } else {
            hideDrawer();
            // Home pressed while the launcher is showing: back to the Drive page, like a phone launcher.
            if (intent.getStringExtra(EXTRA_THEME) == null && !intent.hasExtra(EXTRA_FAKE_DRIVE)) {
                pager.setPage(PAGE_DRIVE, true);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(timeTick, new IntentFilter(Intent.ACTION_TIME_TICK));
        themeHost.recompute(true);
        overlayPill.setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
        notifPill.setVisibility(nowPlaying.hasAccess() ? View.GONE : View.VISIBLE);
        String ip = NetUtil.localIpv4();
        remoteHint.setText(ip == null
                ? "iPhone remote: connect the screen to Wi-Fi"
                : "iPhone remote: http://" + ip + ":" + RemoteService.PORT);
        refreshTiles();
        startLocation();
        nowPlaying.start();
        drivePage.onResume();
        mediaPage.onResume();
    }

    @Override
    protected void onPause() {
        try {
            unregisterReceiver(timeTick);
        } catch (IllegalArgumentException ignored) {
        }
        nowPlaying.stop();
        stopLocation();
        drivePage.onPause();
        mediaPage.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopLocation();
        drivePage.release();
        mediaPage.release();
        bg.shutdownNow();
        mapExec.shutdownNow();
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
        if (drawer != null && drawer.getVisibility() == View.VISIBLE) {
            hideDrawer();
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
            startLocation();
            drivePage.onResume();
        }
    }

    // ---------------------------------------------------------------- theme

    private void applyThemeForNow() {
        // The old screen has only day and night looks: everything except the Day phase is night.
        boolean night = themeHost.phase() != ThemePhase.DAY;
        if (night == lastNight && rootView.getBackground() != null) {
            return;
        }
        lastNight = night;
        palette = night ? NIGHT : DAY;

        rootView.setBackground(new ColorDrawable(palette.bg));
        getWindow().setBackgroundDrawable(new ColorDrawable(palette.bg));
        mapCardBg.setColor(palette.card);
        mapTitle.setTextColor(palette.mapOnText);
        mapStatus.setTextColor(palette.subtext);
        timeView.setTextColor(palette.text);
        dateView.setTextColor(palette.label);
        remoteHint.setTextColor(palette.subtext);
        nowBarBg.setColor(palette.card);
        nowText.setTextColor(palette.text);
        nowPlayPause.setTextColor(palette.text);
        for (TextView l : labelViews) {
            l.setTextColor(palette.label);
        }
        // Re-tint tiles that show the plain glyph (icon tiles keep the card colour).
        for (String[] t : TILES) {
            ImageView iv = tileIcons.get(t[0]);
            GradientDrawable b = tileBackgrounds.get(t[0]);
            if (iv != null && iv.getVisibility() != View.VISIBLE && b != null) {
                b.setColor(Color.parseColor(t[2]));
            } else if (b != null) {
                b.setColor(palette.card);
            }
        }
        // Repaint the map in the new style.
        renderedLat = Double.NaN;
        renderedLon = Double.NaN;
        reRenderMap();
    }

    // ---------------------------------------------------------------- layout

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(8), 0, dp(8), dp(8));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        timeView = new TextClock(this);
        timeView.setFormat12Hour("h:mm");
        timeView.setFormat24Hour("HH:mm");
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 52);
        timeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        timeView.setIncludeFontPadding(false);
        row.addView(timeView);

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(dp(16), 0, 0, 0);
        dateView = new TextClock(this);
        ((TextClock) dateView).setFormat12Hour("EEEE d MMMM");
        ((TextClock) dateView).setFormat24Hour("EEEE d MMMM");
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        side.addView(dateView);
        remoteHint = new TextView(this);
        remoteHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        side.addView(remoteHint);
        row.addView(side, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(row);

        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        overlayPill = pill("Allow iPhone remote to open apps", WARN, 0xFF000000, new View.OnClickListener() {
            public void onClick(View v) {
                requestOverlayPermission();
            }
        });
        notifPill = pill("Allow now-playing", WARN, 0xFF000000, new View.OnClickListener() {
            public void onClick(View v) {
                openSafely(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"),
                        "No notification-access setting on this screen");
            }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = dp(8);
        pp.rightMargin = dp(8);
        pills.addView(overlayPill, pp);
        pills.addView(notifPill, pp);
        header.addView(pills);
        return header;
    }

    private View buildGrid() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        final int cols = 5;
        for (int r = 0; r < TILES.length / cols; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols; c++) {
                row.addView(tileView(TILES[r * cols + c]),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
            grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        return grid;
    }

    private View tileView(final String[] t) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(8), dp(8), dp(8), dp(8));

        SquareLayout square = new SquareLayout(this);
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(Color.parseColor(t[2]));
        bgd.setCornerRadius(dp(24));
        square.setBackground(bgd);
        square.setClipToOutline(true);

        TextView glyph = new TextView(this);
        glyph.setText(t[3]);
        glyph.setTextColor(Color.WHITE);
        glyph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        glyph.setTypeface(Typeface.DEFAULT_BOLD);
        glyph.setGravity(Gravity.CENTER);
        square.addView(glyph, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding(dp(6), dp(6), dp(6), dp(6));
        icon.setVisibility(View.GONE);
        square.addView(icon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        cell.addView(square, sp);

        TextView label = new TextView(this);
        label.setText(t[1]);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, dp(6), 0, 0);
        cell.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        labelViews.add(label);

        cell.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP
                        || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                }
                return false;
            }
        });
        cell.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                launch(t[0]);
            }
        });
        // Long-press opens the app's own info page, so the owner can manage or disable it.
        cell.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                openAppInfo(t[0]);
                return true;
            }
        });

        tileIcons.put(t[0], icon);
        tileGlyphs.put(t[0], glyph);
        tileBackgrounds.put(t[0], bgd);
        return cell;
    }

    private View buildMapCard() {
        mapCard = new FrameLayout(this);
        mapCardBg = new GradientDrawable();
        mapCardBg.setCornerRadius(dp(24));
        mapCard.setBackground(mapCardBg);
        mapCard.setClipToOutline(true);

        mapImage = new ImageView(this);
        mapImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mapCard.addView(mapImage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mapStatus = new TextView(this);
        mapStatus.setText("Finding your location…");
        mapStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mapStatus.setGravity(Gravity.CENTER);
        mapStatus.setPadding(dp(24), dp(24), dp(24), dp(24));
        mapCard.addView(mapStatus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mapTitle = new TextView(this);
        mapTitle.setText("Maps");
        mapTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        mapTitle.setTypeface(Typeface.DEFAULT_BOLD);
        mapTitle.setShadowLayer(dp(4), 0, 0, 0xCC000000);
        mapTitle.setPadding(dp(16), dp(14), dp(16), dp(14));
        mapCard.addView(mapTitle, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));

        TextView attribution = new TextView(this);
        attribution.setText("© OpenStreetMap contributors");
        attribution.setTextColor(0x99888888);
        attribution.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        attribution.setPadding(dp(8), dp(6), dp(10), dp(6));
        mapCard.addView(attribution, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END));

        mapCard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                launch("maps");
            }
        });
        return mapCard;
    }

    private View buildNowBar() {
        nowBar = new LinearLayout(this);
        nowBar.setOrientation(LinearLayout.HORIZONTAL);
        nowBar.setGravity(Gravity.CENTER_VERTICAL);
        nowBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        nowBarBg = new GradientDrawable();
        nowBarBg.setCornerRadius(dp(20));
        nowBar.setBackground(nowBarBg);

        nowArt = new ImageView(this);
        nowArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        nowArt.setClipToOutline(true);
        GradientDrawable artBg = new GradientDrawable();
        artBg.setColor(0x33808080);
        artBg.setCornerRadius(dp(8));
        nowArt.setBackground(artBg);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(40), dp(40));
        ap.rightMargin = dp(12);
        nowBar.addView(nowArt, ap);

        nowText = new TextView(this);
        nowText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        nowText.setSingleLine(true);
        nowText.setEllipsize(TextUtils.TruncateAt.END);
        nowBar.addView(nowText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        nowBar.addView(transport("⏮", new View.OnClickListener() {
            public void onClick(View v) {
                nowPlaying.prev();
            }
        }));
        nowPlayPause = transport("⏯", new View.OnClickListener() {
            public void onClick(View v) {
                nowPlaying.playPause();
            }
        });
        nowBar.addView(nowPlayPause);
        nowBar.addView(transport("⏭", new View.OnClickListener() {
            public void onClick(View v) {
                nowPlaying.next();
            }
        }));
        return nowBar;
    }

    private TextView transport(String glyph, View.OnClickListener onClick) {
        TextView b = new TextView(this);
        b.setText(glyph);
        b.setTextColor(ACCENT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(2), dp(14), dp(2));
        b.setOnClickListener(onClick);
        return b;
    }

    private void showNowPlaying(String line, boolean playing, Bitmap art, boolean available) {
        if (nowText == null) {
            return;
        }
        if (!available) {
            nowText.setText("Tap “Allow now-playing” to show what’s playing");
        } else {
            nowText.setText(line);
        }
        nowPlayPause.setText(playing ? "⏸" : "▶");
        if (art != null) {
            nowArt.setImageBitmap(art);
            nowArt.setVisibility(View.VISIBLE);
        } else {
            nowArt.setImageDrawable(null);
            nowArt.setVisibility(View.GONE);
        }
    }

    private FrameLayout buildDrawer() {
        FrameLayout d = new FrameLayout(this);
        d.setBackgroundColor(0xF2000000);
        d.setClickable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(20), dp(24), dp(16));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("All apps");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(pill("Stock screen", 0xFF1C1C1E, Color.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                launch("stock");
            }
        }), pillParams());
        bar.addView(pill("Default home app", 0xFF1C1C1E, Color.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                openSafely(new Intent(Settings.ACTION_HOME_SETTINGS), "No home-app setting found");
            }
        }), pillParams());
        bar.addView(pill("Close", ACCENT, Color.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                hideDrawer();
            }
        }), pillParams());
        col.addView(bar);

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(112));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(dp(16));
        grid.setSelector(new ColorDrawable(0));
        drawerAdapter = new AppsAdapter();
        grid.setAdapter(drawerAdapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                AppLauncher.App a = drawerAdapter.getItem(position);
                hideDrawer();
                startSafely(apps.launchIntent(a));
            }
        });
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        gp.topMargin = dp(16);
        col.addView(grid, gp);

        d.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return d;
    }

    private TextView pill(String text, int background, int textColor, View.OnClickListener onClick) {
        TextView p = new TextView(this);
        p.setText(text);
        p.setTextColor(textColor);
        p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setColor(background);
        g.setCornerRadius(dp(999));
        p.setBackground(g);
        p.setOnClickListener(onClick);
        return p;
    }

    private LinearLayout.LayoutParams pillParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(10);
        return lp;
    }

    // ---------------------------------------------------------------- actions

    private void launch(String id) {
        if ("apps".equals(id)) {
            showDrawer();
            return;
        }
        Intent i = apps.intentFor(id);
        if (i == null) {
            Toast.makeText(this, labelFor(id) + " isn't installed on this screen", Toast.LENGTH_SHORT).show();
            return;
        }
        startSafely(i);
    }

    private void openAppInfo(String id) {
        AppLauncher.App a = apps.find(id);
        if (a == null) {
            Toast.makeText(this, labelFor(id) + " isn't installed", Toast.LENGTH_SHORT).show();
            return;
        }
        openSafely(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + a.pkg)), "Couldn't open app info");
    }

    private void startSafely(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show();
        }
    }

    private void openSafely(Intent i, String error) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        }
    }

    private static String labelFor(String id) {
        for (String[] t : TILES) {
            if (t[0].equals(id)) {
                return t[1];
            }
        }
        return id;
    }

    private void showDrawer() {
        if (drawer != null) {
            drawer.setVisibility(View.VISIBLE);
        }
    }

    private void hideDrawer() {
        if (drawer != null) {
            drawer.setVisibility(View.GONE);
        }
    }

    private void startRemote() {
        try {
            startForegroundService(new Intent(this, RemoteService.class));
        } catch (RuntimeException e) {
            remoteHint.setText("iPhone remote could not start");
        }
    }

    private void requestOverlayPermission() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            openSafely(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                    "This screen has no “Display over other apps” setting");
        }
    }

    private void refreshTiles() {
        bg.execute(new Runnable() {
            public void run() {
                apps.refresh();
                final Map<String, Drawable> icons = new HashMap<>();
                for (String[] t : TILES) {
                    if (t[0].equals("apps") || t[0].equals("settings")) {
                        continue;
                    }
                    AppLauncher.App a = apps.find(t[0]);
                    if (a != null) {
                        Drawable d = apps.icon(a);
                        if (d != null) {
                            icons.put(t[0], d);
                        }
                    }
                }
                final List<AppLauncher.App> all = apps.apps();
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isDestroyed()) {
                            return;
                        }
                        for (String[] t : TILES) {
                            Drawable d = icons.get(t[0]);
                            ImageView iv = tileIcons.get(t[0]);
                            TextView g = tileGlyphs.get(t[0]);
                            GradientDrawable b = tileBackgrounds.get(t[0]);
                            if (d != null) {
                                iv.setImageDrawable(d);
                                iv.setVisibility(View.VISIBLE);
                                g.setVisibility(View.GONE);
                                b.setColor(palette.card);
                            } else {
                                iv.setVisibility(View.GONE);
                                g.setVisibility(View.VISIBLE);
                                b.setColor(Color.parseColor(t[2]));
                            }
                        }
                        drawerAdapter.setApps(all);
                    }
                });
            }
        });
    }

    // ---------------------------------------------------------------- map

    private void reRenderMap() {
        if (locationManager == null) {
            return;
        }
        try {
            Location last = null;
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                Location l = locationManager.getLastKnownLocation(p);
                if (l != null && (last == null || l.getTime() > last.getTime())) {
                    last = l;
                }
            }
            if (last != null) {
                onLocation(last);
            }
        } catch (SecurityException ignored) {
        }
    }

    private void startLocation() {
        if (locationActive) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            mapStatus.setText("Allow location to show the map");
            mapStatus.setVisibility(View.VISIBLE);
            if (!askedLocation) {
                askedLocation = true;
                requestPermissions(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            }
            return;
        }
        locationManager = getSystemService(LocationManager.class);
        Location best = null;
        boolean anyProvider = false;
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (!locationManager.isProviderEnabled(p)) {
                    continue;
                }
                anyProvider = true;
                locationManager.requestLocationUpdates(p, 5000, 15, locationListener, Looper.getMainLooper());
                Location last = locationManager.getLastKnownLocation(p);
                if (last != null && (best == null || last.getTime() > best.getTime())) {
                    best = last;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        locationActive = anyProvider;
        if (!anyProvider) {
            mapStatus.setText("Turn on location (GPS) to show the map");
            mapStatus.setVisibility(View.VISIBLE);
            return;
        }
        if (best != null) {
            onLocation(best);
        } else if (Double.isNaN(renderedLat)) {
            mapStatus.setText("Finding your location…");
            mapStatus.setVisibility(View.VISIBLE);
        }
    }

    private void stopLocation() {
        if (locationManager != null && locationActive) {
            locationManager.removeUpdates(locationListener);
        }
        locationActive = false;
    }

    private void onLocation(Location l) {
        final double lat = l.getLatitude();
        final double lon = l.getLongitude();
        themeHost.setLocation(lat, lon);
        if (!Double.isNaN(renderedLat) && MapMath.distanceMeters(renderedLat, renderedLon, lat, lon) < 30) {
            return;
        }
        final boolean night = palette.darkMap;
        final int token = mapToken.incrementAndGet();
        mapExec.execute(new Runnable() {
            public void run() {
                final Bitmap b = buildMapBitmap(lat, lon, night);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isDestroyed() || token != mapToken.get()) {
                            return;
                        }
                        if (b == null) {
                            mapStatus.setText("Map offline – tap to open Maps");
                            mapStatus.setVisibility(View.VISIBLE);
                            return;
                        }
                        mapImage.setImageBitmap(b);
                        mapStatus.setVisibility(View.GONE);
                        renderedLat = lat;
                        renderedLon = lon;
                    }
                });
            }
        });
    }

    private Bitmap buildMapBitmap(double lat, double lon, boolean night) {
        double x = MapMath.lonToTileX(lon, MAP_ZOOM);
        double y = MapMath.latToTileY(lat, MAP_ZOOM);
        int tx = (int) Math.floor(x);
        int ty = (int) Math.floor(y);
        int n = 1 << MAP_ZOOM;

        Bitmap mosaic = Bitmap.createBitmap(TILE_PX * 3, TILE_PX * 3, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(mosaic);
        c.drawColor(palette.card);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        if (night) {
            paint.setColorFilter(new ColorMatrixColorFilter(darkMapMatrix()));
        }
        int got = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int tileX = ((tx + dx) % n + n) % n;
                int tileY = ty + dy;
                if (tileY < 0 || tileY >= n) {
                    continue;
                }
                Bitmap tile = tile(MAP_ZOOM, tileX, tileY);
                if (tile != null) {
                    c.drawBitmap(tile, (dx + 1) * TILE_PX, (dy + 1) * TILE_PX, paint);
                    got++;
                }
            }
        }
        if (got == 0) {
            mosaic.recycle();
            return null;
        }

        int px = (int) Math.round((x - (tx - 1)) * TILE_PX);
        int py = (int) Math.round((y - (ty - 1)) * TILE_PX);
        int size = TILE_PX * 2;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas oc = new Canvas(out);
        oc.drawBitmap(mosaic, -(px - TILE_PX), -(py - TILE_PX), null);
        mosaic.recycle();

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = size / 2f;
        p.setColor(0x330A84FF);
        oc.drawCircle(cx, cx, 30, p);
        p.setColor(Color.WHITE);
        oc.drawCircle(cx, cx, 13, p);
        p.setColor(ACCENT);
        oc.drawCircle(cx, cx, 10, p);
        return out;
    }

    /** Night map: invert, rotate hue 180° so water/parks keep their colour, then dim. */
    private static ColorMatrix darkMapMatrix() {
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
        ColorMatrix dim = new ColorMatrix();
        dim.setScale(0.85f, 0.85f, 0.9f, 1f);
        ColorMatrix out = new ColorMatrix();
        out.setConcat(hue180, invert);
        out.postConcat(dim);
        return out;
    }

    private Bitmap tile(int z, int x, int y) {
        String key = z + "/" + x + "/" + y;
        Bitmap cached = tileCache.get(key);
        if (cached != null) {
            return cached;
        }
        HttpURLConnection con = null;
        try {
            URL url = new URL(String.format(java.util.Locale.ROOT, TILE_URL, z, x, y));
            con = (HttpURLConnection) url.openConnection();
            con.setConnectTimeout(6000);
            con.setReadTimeout(8000);
            con.setRequestProperty("User-Agent", "CarScreenLauncher/0.1 (personal head unit)");
            if (con.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = con.getInputStream()) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null) {
                    tileCache.put(key, b);
                }
                return b;
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    // ---------------------------------------------------------------- drawer adapter

    private final class AppsAdapter extends BaseAdapter {
        private List<AppLauncher.App> list = new ArrayList<>();
        private final Map<String, Drawable> icons = new HashMap<>();

        void setApps(List<AppLauncher.App> apps) {
            list = new ArrayList<>(apps);
            notifyDataSetChanged();
        }

        public int getCount() {
            return list.size();
        }

        public AppLauncher.App getItem(int position) {
            return list.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout cell;
            ImageView iv;
            TextView tv;
            if (convertView instanceof LinearLayout) {
                cell = (LinearLayout) convertView;
                iv = (ImageView) cell.getChildAt(0);
                tv = (TextView) cell.getChildAt(1);
            } else {
                cell = new LinearLayout(MainActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                iv = new ImageView(MainActivity.this);
                cell.addView(iv, new LinearLayout.LayoutParams(dp(64), dp(64)));
                tv = new TextView(MainActivity.this);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                tv.setGravity(Gravity.CENTER);
                tv.setMaxLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setPadding(dp(4), dp(6), dp(4), 0);
                cell.addView(tv, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            AppLauncher.App a = list.get(position);
            Drawable d = icons.get(a.pkg + "/" + a.cls);
            if (d == null) {
                d = apps.icon(a);
                if (d != null) {
                    icons.put(a.pkg + "/" + a.cls, d);
                }
            }
            iv.setImageDrawable(d);
            tv.setText(a.label);
            return cell;
        }
    }
}
