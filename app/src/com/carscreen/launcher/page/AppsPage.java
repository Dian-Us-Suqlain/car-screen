package com.carscreen.launcher.page;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.carscreen.launcher.AppLauncher;
import com.carscreen.launcher.SystemControls;
import com.carscreen.launcher.core.AppPicker;
import com.carscreen.launcher.core.JsonObj;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.RemoteSections;
import com.carscreen.launcher.data.Connectivity;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.Icons;
import com.carscreen.launcher.ui.SliderView;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.Views;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.carscreen.launcher.ui.Views.at;
import static com.carscreen.launcher.ui.Views.text;
import static com.carscreen.launcher.ui.Views.textClock;

/**
 * The Apps page: 4 favourite cards and a 12-tile grid of real installed apps (theme.json picks them),
 * a "More" tile for every app, and the quick controls card (brightness, volume, Wi-Fi, Bluetooth,
 * night mode, screen off). Along the bottom: the phone remote's address and any permission it still
 * needs. All sizes are design pixels (DesignFrame scales them).
 */
public final class AppsPage extends FrameLayout implements ThemeHost.Listener, SystemControls.Listener {

    /** What the page asks the activity to do. */
    public interface Host {
        void open(String key, AppLauncher.App app);

        void showAllApps();

        /** "http://ip:port", or null when the unit has no network. */
        String remoteAddress();

        boolean remoteCanOpenApps();

        void allowRemoteToOpenApps();

        /** How many phones are paired with the remote. */
        int phonesPaired();

        /** The phone remote sheet: QR code, address, paired phones. */
        void showRemote();

        boolean hasNowPlayingAccess();

        void allowNowPlaying();

        void showAbout();
    }

    private static final int PAD = 28;
    private static final int LEFT_W = 1280 - 2 * PAD - 24 - 372; // 828
    private static final int FAV_SLOTS = 4;
    private static final int GRID_SLOTS = 11; // + the "More" tile = 12
    private static final int FAV_W = (LEFT_W - 3 * 16) / 4;
    private static final int TILE_W = (LEFT_W - 5 * 12) / 6;
    private static final int FAV_Y = PAD + 50 + 20 + 14 + 12;
    private static final int GRID_Y = FAV_Y + 150 + 24 + 14 + 12;
    private static final int CARD_X = 1280 - PAD - 372;
    private static final int STATUS_Y = 720 - 46 - 52; // level with the page pill

    /** Second line on the favourite cards, by tile id. */
    private static final Map<String, String> SUBTITLES = new HashMap<>();

    static {
        SUBTITLES.put("maps", "Navigation");
        SUBTITLES.put("youtube", "Videos");
        SUBTITLES.put("spotify", "Music");
        SUBTITLES.put("carplay", "Phone mirroring");
        SUBTITLES.put("btmusic", "Phone audio");
        SUBTITLES.put("radio", "FM / AM");
        SUBTITLES.put("phone", "Calls");
        SUBTITLES.put("music", "USB and SD");
        SUBTITLES.put("settings", "System");
    }

    private final ThemeHost theme;
    private final AppLauncher apps;
    private final SystemControls controls;
    private final Host host;
    private final AudioManager audio;
    private final Connectivity connectivity;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();

    private final TextView heading;
    private final TextClock clock;
    private final TextView favLabel;
    private final TextView gridLabel;
    private final FrameLayout favRow = new FrameLayout(getContext());
    private final FrameLayout gridArea = new FrameLayout(getContext());
    private final List<Tile> tiles = new ArrayList<>();

    private final LinearLayout card;
    private final TextView cardLabel;
    private final TextView brightLabel;
    private final TextView brightValue;
    private final SliderView bright;
    private final TextView volLabel;
    private final TextView volValue;
    private final SliderView volume;
    private final ToggleTile wifi;
    private final ToggleTile bt;
    private final ToggleTile night;
    private final ToggleTile off;

    private final TextView remoteLine;
    private final TextView allowRemote;
    private final TextView allowNowPlaying;
    private final TextView about;
    private boolean resumed;

    private final BroadcastReceiver volumeReceiver = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            showVolume();
        }
    };

    public AppsPage(Context ctx, ThemeHost theme, SystemControls controls, Host host) {
        super(ctx);
        this.theme = theme;
        this.apps = AppLauncher.get(ctx);
        this.controls = controls;
        this.host = host;
        this.audio = ctx.getSystemService(AudioManager.class);
        this.connectivity = new Connectivity(ctx, new Connectivity.Listener() {
            public void onConnectivity(Connectivity c) {
                showConnectivity();
            }
        });

        // ---------------------------------------------------------------- header
        LinearLayout header = new LinearLayout(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        heading = text(ctx, 30, Fonts.grotesk(ctx.getAssets(), 600));
        heading.setText("Apps");
        header.addView(heading);
        header.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
        clock = textClock(ctx, "h:mm a", "H:mm", 24, Fonts.grotesk(ctx.getAssets(), 500));
        header.addView(clock);
        addView(header, at(PAD, PAD, 1280 - 2 * PAD, 50));

        // ---------------------------------------------------------------- apps
        favLabel = Views.label(ctx, "FAVOURITES");
        addView(favLabel, at(PAD, FAV_Y - 26, LEFT_W, 14));
        addView(favRow, at(PAD, FAV_Y, LEFT_W, 150));
        gridLabel = Views.label(ctx, "ALL APPS");
        addView(gridLabel, at(PAD, GRID_Y - 26, LEFT_W, 14));
        addView(gridArea, at(PAD, GRID_Y, LEFT_W, 2 * 108 + 12));

        // ---------------------------------------------------------------- quick controls
        card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(20, 20, 20, 20);
        cardLabel = Views.label(ctx, "QUICK CONTROLS");
        card.addView(cardLabel, new LinearLayout.LayoutParams(-1, 14));

        brightLabel = rowLabel(ctx, "Brightness");
        brightValue = rowValue(ctx);
        bright = new SliderView(ctx, false);
        bright.setBar(true);
        bright.setContentDescription("Brightness");
        card.addView(sliderRow(ctx, brightLabel, brightValue, bright), rowParams(18));

        volLabel = rowLabel(ctx, "Volume");
        volValue = rowValue(ctx);
        volume = new SliderView(ctx, false);
        volume.setBar(true);
        volume.setContentDescription("Volume");
        card.addView(sliderRow(ctx, volLabel, volValue, volume), rowParams(18));

        wifi = new ToggleTile(ctx, "wifi", "Wi-Fi");
        bt = new ToggleTile(ctx, "bluetooth", "Bluetooth");
        night = new ToggleTile(ctx, "moon", "Night mode");
        off = new ToggleTile(ctx, "power", "Screen off");
        LinearLayout r1 = pair(ctx, wifi, bt);
        LinearLayout r2 = pair(ctx, night, off);
        card.addView(r1, rowParams(18));
        card.addView(r2, rowParams(12));
        addView(card, at(CARD_X, PAD + 50 + 20, 372, LayoutParams.WRAP_CONTENT));

        // ---------------------------------------------------------------- status row
        LinearLayout status = new LinearLayout(ctx);
        status.setGravity(Gravity.CENTER_VERTICAL);
        remoteLine = text(ctx, 14, Fonts.inter(ctx.getAssets(), 500));
        remoteLine.setSingleLine(true);
        remoteLine.setEllipsize(TextUtils.TruncateAt.END);
        remoteLine.setMinHeight(44);
        remoteLine.setGravity(Gravity.CENTER_VERTICAL);
        remoteLine.setClickable(true);
        remoteLine.setContentDescription("Phone remote: show the QR code and paired phones");
        status.addView(remoteLine, new LinearLayout.LayoutParams(0, -2, 1f));
        allowRemote = pill(ctx, "Let the remote open apps");
        allowNowPlaying = pill(ctx, "Allow now playing");
        status.addView(allowRemote, Views.margins(12, 0));
        status.addView(allowNowPlaying, Views.margins(12, 0));
        about = pill(ctx, "About");
        status.addView(about, Views.margins(12, 0));
        addView(status, at(PAD, STATUS_Y, 985 - 24 - PAD, 52));

        wire();
    }

    private void wire() {
        bright.setListener(new SliderView.Listener() {
            public void onValue(SliderView s, float v, boolean done) {
                controls.setBrightness(0.10f + 0.90f * v);
            }
        });
        volume.setListener(new SliderView.Listener() {
            public void onValue(SliderView s, float v, boolean done) {
                int max = maxVolume();
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max), 0);
                showVolume();
            }
        });
        wifi.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                connectivity.openWifi(); // apps can't switch Wi-Fi on Android 10+: open the system panel
            }
        });
        bt.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                connectivity.toggleBluetooth(); // the state broadcast updates the tile
            }
        });
        night.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                controls.toggleNight();
            }
        });
        off.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                controls.turnScreenOff();
            }
        });
        remoteLine.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                host.showRemote();
            }
        });
        allowRemote.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                host.allowRemoteToOpenApps();
            }
        });
        allowNowPlaying.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                host.allowNowPlaying();
            }
        });
        about.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                host.showAbout();
            }
        });
    }

    // ================================================================ apps

    /** Reloads installed apps off the main thread, then lays out the favourites and the grid. */
    private void loadApps() {
        final ThemeHost t = theme;
        loader.execute(new Runnable() {
            public void run() {
                apps.refresh();
                final Map<String, AppLauncher.App> byKey = new HashMap<>();
                List<String> others = new ArrayList<>();
                for (AppLauncher.App a : apps.apps()) {
                    others.add(a.pkg + "/" + a.cls); // each screen, so every phoneconnect entry can fill a slot
                }
                AppPicker.Picked picked = AppPicker.pick(t.spec().favourites, t.spec().appGrid, others,
                        new AppPicker.Resolver() {
                            public String resolve(String key) {
                                AppLauncher.App a = apps.findKey(key);
                                if (a == null) {
                                    return null;
                                }
                                byKey.put(key, a);
                                return a.pkg + "/" + a.cls;
                            }
                        }, FAV_SLOTS, GRID_SLOTS);
                final List<Entry> favs = entries(picked.favourites, byKey);
                final List<Entry> grid = entries(picked.grid, byKey);
                post(new Runnable() {
                    public void run() {
                        showApps(favs, grid);
                    }
                });
            }
        });
    }

    private List<Entry> entries(List<String> keys, Map<String, AppLauncher.App> byKey) {
        List<Entry> out = new ArrayList<>();
        for (String k : keys) {
            AppLauncher.App a = byKey.get(k);
            if (a != null) {
                out.add(new Entry(k, a, apps.icon(a)));
            }
        }
        return out;
    }

    private List<Entry> shownFavourites = new ArrayList<>();

    /** The favourites as shown here and every other app, for the phone remote. Main thread. */
    public JsonObj remoteApps() {
        List<JsonObj> favs = new ArrayList<>();
        java.util.Set<String> inFavs = new java.util.HashSet<>();
        for (Entry e : shownFavourites) {
            favs.add(RemoteSections.item(e.key, e.app.label));
            inFavs.add(e.app.pkg + "/" + e.app.cls);
        }
        List<JsonObj> all = new ArrayList<>();
        for (AppLauncher.App a : apps.apps()) {
            String id = a.pkg + "/" + a.cls;
            if (!inFavs.contains(id)) {
                all.add(RemoteSections.item(id, a.label));
            }
        }
        return RemoteSections.apps(favs, all);
    }

    private void showApps(List<Entry> favs, List<Entry> grid) {
        shownFavourites = favs;
        favRow.removeAllViews();
        gridArea.removeAllViews();
        tiles.clear();
        for (int i = 0; i < favs.size(); i++) {
            Tile tile = new Tile(getContext(), favs.get(i), true);
            favRow.addView(tile, at(i * (FAV_W + 16), 0, FAV_W, 150));
        }
        int i = 0;
        for (; i < grid.size(); i++) {
            Tile tile = new Tile(getContext(), grid.get(i), false);
            gridArea.addView(tile, at((i % 6) * (TILE_W + 12), (i / 6) * 120, TILE_W, 108));
        }
        Tile more = new Tile(getContext(), null, false);
        gridArea.addView(more, at((i % 6) * (TILE_W + 12), (i / 6) * 120, TILE_W, 108));
        onTheme(theme);
    }

    private static final class Entry {
        final String key;
        final AppLauncher.App app;
        final Drawable icon;

        Entry(String key, AppLauncher.App app, Drawable icon) {
            this.key = key;
            this.app = app;
            this.icon = icon;
        }
    }

    /** One app card (favourite) or grid tile; entry null = the "More" tile that opens every app. */
    private final class Tile extends LinearLayout {
        final boolean big;
        final boolean more;
        final GradientDrawable bg = new GradientDrawable();
        final GradientDrawable iconBg = new GradientDrawable();
        final ImageView icon;
        final TextView name;
        final TextView sub;

        Tile(Context ctx, final Entry e, boolean big) {
            super(ctx);
            this.big = big;
            this.more = e == null;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER); // icon and labels centred in every card and tile
            setPadding(big ? 18 : 8, big ? 18 : 0, big ? 18 : 8, big ? 18 : 0);
            bg.setCornerRadius(big ? 24 : 20);
            setBackground(bg);
            setClickable(true);

            int box = big ? 52 : 48;
            FrameLayout iconBox = new FrameLayout(ctx);
            iconBg.setCornerRadius(big ? 16 : 14);
            iconBox.setBackground(iconBg);
            icon = new ImageView(ctx);
            int iconPx = more ? 24 : big ? 36 : 34;
            iconBox.addView(icon, new FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER));
            addView(iconBox, new LayoutParams(box, box));
            if (!more) {
                icon.setImageDrawable(e.icon);
            }

            name = text(ctx, big ? 18 : 14, Fonts.inter(ctx.getAssets(), big ? 600 : 500));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setText(more ? "More" : e.app.label);
            name.setGravity(Gravity.CENTER);
            if (big) {
                LayoutParams np = new LayoutParams(-1, -2);
                np.topMargin = 12;
                addView(name, np);
                sub = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
                sub.setGravity(Gravity.CENTER);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                String s = SUBTITLES.get(e.key);
                sub.setText(s != null ? s : "");
                LayoutParams sp = new LayoutParams(-1, -2);
                sp.topMargin = 4;
                addView(sub, sp);
            } else {
                LayoutParams np = new LayoutParams(-1, -2);
                np.topMargin = 10;
                addView(name, np);
                sub = null;
            }
            setContentDescription(more ? "All apps" : e.app.label);
            setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    if (more) {
                        host.showAllApps();
                    } else {
                        host.open(e.key, e.app);
                    }
                }
            });
            tiles.add(this);
        }

        void paint(ThemeHost t) {
            bg.setColor(t.color(Palette.SURFACE));
            bg.setStroke(1, t.color(Palette.LINE));
            iconBg.setColor(t.color(Palette.SURFACE2));
            name.setTextColor(t.color(Palette.TEXT));
            if (sub != null) {
                sub.setTextColor(t.color(Palette.MUTED));
            }
            if (more) {
                icon.setImageDrawable(Icons.get(getContext(), "layout_grid", t.accent()));
            }
        }

        @Override
        public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            setScaleX(pressed ? 0.97f : 1f);
            setScaleY(pressed ? 0.97f : 1f);
        }
    }

    // ================================================================ quick controls

    /** An 84 px control tile: icon over a label; "on" fills it with the accent. */
    private final class ToggleTile extends LinearLayout {
        final String iconName;
        final GradientDrawable bg = new GradientDrawable();
        final ImageView icon;
        final TextView label;
        boolean on;

        ToggleTile(Context ctx, String iconName, String text) {
            super(ctx);
            this.iconName = iconName;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(16, 0, 16, 0);
            bg.setCornerRadius(18);
            setBackground(bg);
            setClickable(true);
            icon = new ImageView(ctx);
            addView(icon, new LayoutParams(20, 20));
            label = text(ctx, 14, Fonts.inter(ctx.getAssets(), 600));
            label.setText(text);
            LayoutParams lp = new LayoutParams(-2, -2);
            lp.topMargin = 8;
            addView(label, lp);
            setContentDescription(text);
        }

        void paint(ThemeHost t, boolean active) {
            on = active;
            int fg = active ? t.color(Palette.ON_ACCENT) : t.color(Palette.SOFT);
            bg.setColor(active ? t.accent() : t.color(Palette.SURFACE2));
            label.setTextColor(fg);
            icon.setImageDrawable(Icons.get(getContext(), iconName, fg));
            setSelected(active);
        }

        @Override
        public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            setScaleX(pressed ? 0.96f : 1f);
            setScaleY(pressed ? 0.96f : 1f);
        }
    }

    private static TextView rowLabel(Context ctx, String s) {
        TextView t = text(ctx, 14, Fonts.inter(ctx.getAssets(), 500));
        t.setText(s);
        t.setCompoundDrawablePadding(10);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private static TextView rowValue(Context ctx) {
        return text(ctx, 14, Fonts.grotesk(ctx.getAssets(), 500));
    }

    private static LinearLayout sliderRow(Context ctx, TextView label, TextView value, SliderView slider) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(label, new LinearLayout.LayoutParams(0, 18, 1f));
        top.addView(value);
        col.addView(top, new LinearLayout.LayoutParams(-1, 18));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 36);
        sp.topMargin = 10;
        col.addView(slider, sp);
        return col;
    }

    private static LinearLayout pair(Context ctx, View a, View b) {
        LinearLayout row = new LinearLayout(ctx);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, 84, 1f);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, 84, 1f);
        bp.leftMargin = 12;
        row.addView(a, ap);
        row.addView(b, bp);
        return row;
    }

    private static LinearLayout.LayoutParams rowParams(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = top;
        return p;
    }

    private static TextView pill(Context ctx, String s) {
        TextView p = text(ctx, 14, Fonts.inter(ctx.getAssets(), 600));
        p.setText(s);
        p.setGravity(Gravity.CENTER);
        p.setPadding(18, 0, 18, 0);
        p.setMinHeight(44);
        p.setClickable(true);
        return p;
    }

    private int maxVolume() {
        return Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    private void showVolume() {
        int v = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        volValue.setText(v == 0 ? "Mute" : String.valueOf(v));
        volume.setValue(v / (float) maxVolume());
    }

    private void showBrightness() {
        float b = controls.brightness();
        brightValue.setText(Math.round(b * 100) + "%");
        bright.setValue((b - 0.10f) / 0.90f);
    }

    private void showConnectivity() {
        wifi.paint(theme, connectivity.wifiOn);
        bt.paint(theme, connectivity.btOn);
    }

    /** Re-reads the remote's address and paired phones (after pairing or forgetting). */
    public void refreshStatus() {
        showStatus();
    }

    private void showStatus() {
        String addr = host.remoteAddress();
        int n = host.phonesPaired();
        String phones = n == 0 ? "" : n == 1 ? " · 1 phone paired" : " · " + n + " phones paired";
        remoteLine.setText(addr == null ? "Phone remote: connect the screen to Wi-Fi" + phones
                : "Phone remote: " + addr + phones + "  ›");
        allowRemote.setVisibility(host.remoteCanOpenApps() ? GONE : VISIBLE);
        allowNowPlaying.setVisibility(host.hasNowPlayingAccess() ? GONE : VISIBLE);
    }

    // ================================================================ theme, lifecycle

    @Override
    public void onTheme(ThemeHost t) {
        int text = t.color(Palette.TEXT);
        int muted = t.color(Palette.MUTED);
        int accent = t.accent();
        heading.setTextColor(text);
        clock.setTextColor(muted);
        favLabel.setTextColor(accent);
        gridLabel.setTextColor(accent);
        cardLabel.setTextColor(accent);
        card.setBackground(Views.card(t.color(Palette.SURFACE), t.color(Palette.LINE), 24));
        brightLabel.setTextColor(text);
        volLabel.setTextColor(text);
        brightLabel.setCompoundDrawablesRelative(Views.sized(Icons.get(getContext(), "sun", accent), 18), null, null, null);
        volLabel.setCompoundDrawablesRelative(Views.sized(Icons.get(getContext(), "volume_2", accent), 18), null, null, null);
        brightValue.setTextColor(muted);
        volValue.setTextColor(muted);
        bright.setColors(t.color(Palette.SURFACE2), accent, t.accent2(), 0);
        volume.setColors(t.color(Palette.SURFACE2), accent, t.accent2(), 0);
        remoteLine.setTextColor(muted);
        for (TextView p : new TextView[]{allowRemote, allowNowPlaying}) {
            p.setTextColor(t.color(Palette.ON_ACCENT));
            p.setBackground(Views.round(t.accent2(), 22));
        }
        about.setTextColor(t.color(Palette.SOFT));
        about.setBackground(Views.card(t.color(Palette.SURFACE), t.color(Palette.LINE), 22));
        for (Tile tile : tiles) {
            tile.paint(t);
        }
        showConnectivity();
        night.paint(t, controls.night());
        off.paint(t, false);
    }

    @Override
    public void onControls(SystemControls c) {
        showBrightness();
        night.paint(theme, c.night());
    }

    public void onResume() {
        resumed = true;
        getContext().registerReceiver(volumeReceiver, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"));
        connectivity.start();
        showVolume();
        showBrightness();
        showStatus();
        loadApps();
    }

    public void onPause() {
        if (!resumed) {
            return;
        }
        resumed = false;
        try {
            getContext().unregisterReceiver(volumeReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        connectivity.stop();
    }

    public void release() {
        onPause();
        loader.shutdownNow();
    }
}
