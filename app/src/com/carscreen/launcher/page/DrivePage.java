package com.carscreen.launcher.page;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.carscreen.launcher.NowPlaying;
import com.carscreen.launcher.core.AirQuality;
import com.carscreen.launcher.core.GearEstimator;
import com.carscreen.launcher.core.RemoteSections;
import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.SpeedFilter;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.core.ThemeSpec;
import com.carscreen.launcher.core.TripStats;
import com.carscreen.launcher.core.Weather;
import com.carscreen.launcher.data.Connectivity;
import com.carscreen.launcher.data.PlaceNamer;
import com.carscreen.launcher.data.SpeedSource;
import com.carscreen.launcher.data.WeatherClient;
import com.carscreen.launcher.ui.EqBarsView;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.GaugeView;
import com.carscreen.launcher.ui.GearStripView;
import com.carscreen.launcher.ui.Icons;
import com.carscreen.launcher.ui.MapView;
import com.carscreen.launcher.ui.NeonPager;
import com.carscreen.launcher.ui.PuckView;
import com.carscreen.launcher.ui.RingView;
import com.carscreen.launcher.ui.StreakView;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.TransportButton;

import static com.carscreen.launcher.ui.Views.at;
import static com.carscreen.launcher.ui.Views.card;
import static com.carscreen.launcher.ui.Views.label;
import static com.carscreen.launcher.ui.Views.margins;
import static com.carscreen.launcher.ui.Views.round;
import static com.carscreen.launcher.ui.Views.sized;
import static com.carscreen.launcher.ui.Views.text;
import static com.carscreen.launcher.ui.Views.textClock;

import java.util.HashMap;
import java.util.Map;

/**
 * The home page: map card, speed gauge with light streaks and gear strip, trip stats, clock, weather,
 * connectivity and a mini player, laid out in the design's exact pixel positions (1280×720).
 * One Choreographer loop drives everything that moves, and only while this page is on screen.
 */
public final class DrivePage extends FrameLayout implements ThemeHost.Listener, NeonPager.PageAware,
        SpeedSource.Listener, Choreographer.FrameCallback {

    // Layout (design px), from the approved canvas.
    private static final int PAD = 28;
    private static final int TOP_H = 556;
    private static final int MAP_W = 440;
    private static final int COL_X = PAD + MAP_W + 20;   // 488
    private static final int COL_W = 414;
    private static final int RIGHT_X = 922;
    private static final int RIGHT_W = 330;
    private static final int BAR_Y = PAD + TOP_H + 20;  // 604
    private static final float PUCK_X = 230;
    private static final float PUCK_Y = 400;
    private static final long FRAME_MS = 33;

    private final ThemeHost theme;
    private final ThemeSpec spec;
    private final NowPlaying nowPlaying;
    private final Runnable openMedia;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SpeedFilter filter = new SpeedFilter();
    private final GearEstimator gears;
    private final TripStats trip = new TripStats();
    private final SpeedSource speedSource;
    private final PlaceNamer placeNamer;
    private final WeatherClient weatherClient;
    private final Connectivity connectivity;
    private final Map<String, String> appNames = new HashMap<>();

    // Views
    private final FrameLayout mapCard;
    private final MapView map;
    private final PuckView puck;
    private final GradientDrawable mapTopFade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0, 0});
    private final TextView locLabel;
    private final TextView street;
    private final TextView area;
    private final TextView gpsPill;
    private final TextView headingPill;
    private final TextView attribution;
    private final StreakView streaks;
    private final View fadeLeft;
    private final View fadeRight;
    private final RingView ring;
    private final GaugeView gauge;
    private final GearStripView gearStrip;
    private final LinearLayout stats;
    private final TextView avgValue;
    private final TextView maxValue;
    private final TextView driveValue;
    private final TextClock clock;
    private final TextClock ampm;
    private final TextClock date;
    private final ImageView phaseIcon;
    private final TextView phaseText;
    private final LinearLayout weatherCard;
    private final TextView weatherTitle;
    private final TextView weatherSource;
    private final ImageView weatherIcon;
    private final TextView weatherTemp;
    private final TextView weatherDesc;
    private final TextView weatherMore;
    /** "● AQI 166 · Unhealthy" under the description; hidden with no reading or one over 3 h old. */
    private final TextView weatherAqi;
    private static final long AIR_STALE_MS = 3 * 60 * 60 * 1000L;
    private AirQuality air;
    private long airAt;
    private String airShown = "";
    private final LinearLayout connCard;
    private final TextView connTitle;
    private final Row wifiRow;
    private final Row btRow;
    private final LinearLayout bar;
    private final EqBarsView eq;
    private final TextView npTitle;
    private final TextView npSub;
    private final TextView npPos;
    private final TextView npDur;
    private final View npTrack;
    private final View npFill;
    private final TransportButton prev;
    private final TransportButton play;
    private final TransportButton next;

    // State
    private boolean visible = true;
    private boolean resumed;
    private boolean looping;
    private boolean moving;
    private long lastFrame;
    private long lastSecond;
    private float ringAngle;
    private float streakOffset;
    private float streakLevel;
    private int sats = -1;
    private Weather weather;
    private long weatherAt;
    private boolean fakeDrive;
    private boolean fakePlace;
    private double fakeSpeed;
    private double fakeTarget;
    private double fakeLat = Double.NaN;
    private double fakeLon;
    private int fakeTick;
    private int shownColor;

    public DrivePage(Context ctx, ThemeHost theme, NowPlaying nowPlaying, String version, Runnable openMedia) {
        super(ctx);
        this.theme = theme;
        this.spec = theme.spec();
        this.nowPlaying = nowPlaying;
        this.openMedia = openMedia;
        this.gears = new GearEstimator(spec.gearBands, spec.gearHysteresis);
        setClipChildren(false);

        // ---------------------------------------------------------------- map card
        mapCard = new FrameLayout(ctx);
        mapCard.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 24);
            }
        });
        mapCard.setClipToOutline(true);
        map = new MapView(ctx, spec.tileUrl, version, PUCK_X, PUCK_Y);
        mapCard.addView(map, new LayoutParams(MAP_W, TOP_H));
        puck = new PuckView(ctx);
        LayoutParams pl = new LayoutParams(PuckView.SIZE, PuckView.SIZE);
        pl.leftMargin = (int) PUCK_X - PuckView.SIZE / 2;
        pl.topMargin = (int) PUCK_Y - PuckView.SIZE / 2;
        mapCard.addView(puck, pl);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(22, 20, 22, 40);
        top.setBackground(mapTopFade);
        locLabel = label(ctx, "LOCATION");
        locLabel.setCompoundDrawablePadding(8);
        top.addView(locLabel);
        street = text(ctx, 22, Fonts.inter(ctx.getAssets(), 600));
        street.setText("Waiting for GPS…");
        street.setSingleLine(true);
        street.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(street, margins(0, 8));
        area = text(ctx, 14, Fonts.inter(ctx.getAssets(), 400));
        area.setSingleLine(true);
        top.addView(area, margins(0, 4));
        mapCard.addView(top, new LayoutParams(MAP_W, LayoutParams.WRAP_CONTENT));

        gpsPill = pill(ctx, "GPS · searching");
        LayoutParams gp = new LayoutParams(LayoutParams.WRAP_CONTENT, 36, Gravity.BOTTOM | Gravity.START);
        gp.leftMargin = 16;
        gp.bottomMargin = 16;
        mapCard.addView(gpsPill, gp);
        headingPill = pill(ctx, "—");
        LayoutParams hp = new LayoutParams(LayoutParams.WRAP_CONTENT, 36, Gravity.BOTTOM | Gravity.END);
        hp.rightMargin = 16;
        hp.bottomMargin = 16;
        mapCard.addView(headingPill, hp);
        attribution = text(ctx, 10, Fonts.inter(ctx.getAssets(), 400));
        attribution.setText(spec.tileAttribution);
        LayoutParams ap = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        ap.rightMargin = 18;
        ap.bottomMargin = 60;
        mapCard.addView(attribution, ap);
        addView(mapCard, at(PAD, PAD, MAP_W, TOP_H));

        // ---------------------------------------------------------------- speed column
        // Streaks: a double-width strip slid inside a clipped box, with faded edges painted over it.
        FrameLayout streakBox = new FrameLayout(ctx);
        // clipChildren only clips each child to its *own* bounds; the strip is wider than the box
        // and slides, so the box clips everything inside it to its outline (a cheap rectangle).
        streakBox.setOutlineProvider(ViewOutlineProvider.BOUNDS);
        streakBox.setClipToOutline(true);
        int boxW = COL_W + 20;
        streaks = new StreakView(ctx, boxW);
        streakBox.addView(streaks, new LayoutParams(boxW * 2, TOP_H - 80));
        fadeLeft = new View(ctx);
        fadeRight = new View(ctx);
        streakBox.addView(fadeLeft, new LayoutParams(Math.round(boxW * 0.22f), LayoutParams.MATCH_PARENT, Gravity.START));
        streakBox.addView(fadeRight, new LayoutParams(Math.round(boxW * 0.22f), LayoutParams.MATCH_PARENT, Gravity.END));
        addView(streakBox, at(COL_X - 10, PAD + 40, boxW, TOP_H - 80));
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        col.setClipChildren(false);
        FrameLayout gaugeBox = new FrameLayout(ctx);
        ring = new RingView(ctx);
        gaugeBox.addView(ring, new LayoutParams(GaugeView.SIZE, GaugeView.SIZE));
        gauge = new GaugeView(ctx);
        gaugeBox.addView(gauge, new LayoutParams(GaugeView.SIZE, GaugeView.SIZE));
        col.addView(gaugeBox, new LinearLayout.LayoutParams(GaugeView.SIZE, GaugeView.SIZE));
        gearStrip = new GearStripView(ctx);
        gearStrip.setGearCount(gears.topGear());
        LinearLayout.LayoutParams gsl = new LinearLayout.LayoutParams(GearStripView.W, GearStripView.H);
        gsl.topMargin = 16;
        col.addView(gearStrip, gsl);
        stats = new LinearLayout(ctx);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(6, 10, 6, 10);
        avgValue = statCell(ctx, stats, "AVG", true);
        maxValue = statCell(ctx, stats, "MAX", true);
        driveValue = statCell(ctx, stats, "DRIVE", false);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        sl.topMargin = 16;
        col.addView(stats, sl);
        addView(col, at(COL_X, PAD, COL_W, TOP_H));

        // ---------------------------------------------------------------- right column
        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout clockBlock = new LinearLayout(ctx);
        clockBlock.setOrientation(LinearLayout.VERTICAL);
        clockBlock.setPadding(4, 2, 4, 0);
        LinearLayout clockRow = new LinearLayout(ctx);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.BOTTOM);
        clock = textClock(ctx, "h:mm", "H:mm", 80, Fonts.grotesk(ctx.getAssets(), 600));
        clock.setLetterSpacing(-0.03f);
        clockRow.addView(clock);
        ampm = textClock(ctx, "a", "", 22, Fonts.grotesk(ctx.getAssets(), 500));
        ampm.setMinWidth(44);
        LinearLayout.LayoutParams apl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        apl.leftMargin = 8;
        apl.bottomMargin = 6;
        clockRow.addView(ampm, apl);
        clockBlock.addView(clockRow);
        date = textClock(ctx, "EEEE d MMMM", "EEEE d MMMM", 16, Fonts.inter(ctx.getAssets(), 400));
        clockBlock.addView(date, margins(0, 12));
        LinearLayout phaseRow = new LinearLayout(ctx);
        phaseRow.setGravity(Gravity.CENTER_VERTICAL);
        phaseIcon = new ImageView(ctx);
        phaseRow.addView(phaseIcon, new LinearLayout.LayoutParams(16, 16));
        phaseText = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
        phaseText.setSingleLine(true);
        LinearLayout.LayoutParams ptl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        ptl.leftMargin = 8;
        phaseRow.addView(phaseText, ptl);
        clockBlock.addView(phaseRow, margins(0, 10));
        right.addView(clockBlock);
        right.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));

        weatherCard = new LinearLayout(ctx);
        weatherCard.setOrientation(LinearLayout.VERTICAL);
        weatherCard.setPadding(22, 18, 22, 18);
        LinearLayout wh = new LinearLayout(ctx);
        wh.setGravity(Gravity.CENTER_VERTICAL);
        weatherTitle = label(ctx, "WEATHER");
        wh.addView(weatherTitle, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        weatherSource = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
        weatherSource.setText("Outside · Open-Meteo");
        wh.addView(weatherSource);
        weatherCard.addView(wh);
        LinearLayout wr = new LinearLayout(ctx);
        wr.setGravity(Gravity.CENTER_VERTICAL);
        weatherIcon = new ImageView(ctx);
        wr.addView(weatherIcon, new LinearLayout.LayoutParams(44, 44));
        LinearLayout wt = new LinearLayout(ctx);
        wt.setOrientation(LinearLayout.VERTICAL);
        weatherTemp = text(ctx, 52, Fonts.grotesk(ctx.getAssets(), 600));
        weatherTemp.setText("--°");
        weatherTemp.setIncludeFontPadding(false); // the big digits' font padding left a gap above the description
        weatherTemp.setSingleLine(true);
        // Its own width: as the column's width it wrapped "°" out of sight whenever the description was narrower.
        wt.addView(weatherTemp, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        weatherDesc = text(ctx, 14, Fonts.inter(ctx.getAssets(), 400));
        weatherDesc.setText("Waiting for weather");
        weatherDesc.setSingleLine(true);
        wt.addView(weatherDesc, margins(0, 4));
        weatherAqi = text(ctx, 13, Fonts.inter(ctx.getAssets(), 600));
        weatherAqi.setSingleLine(true);
        weatherAqi.setCompoundDrawablePadding(8);
        weatherAqi.setVisibility(GONE);
        wt.addView(weatherAqi, margins(0, 6));
        LinearLayout.LayoutParams wtl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        wtl.leftMargin = 16;
        wr.addView(wt, wtl);
        weatherMore = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
        weatherMore.setGravity(Gravity.END);
        weatherMore.setLineSpacing(0, 1.35f);
        wr.addView(weatherMore, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        // Full card width, so the details sit on the right edge instead of crowding the description.
        LinearLayout.LayoutParams wrl = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        wrl.topMargin = 12;
        weatherCard.addView(wr, wrl);
        right.addView(weatherCard, new LinearLayout.LayoutParams(RIGHT_W, LayoutParams.WRAP_CONTENT));
        right.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));

        connCard = new LinearLayout(ctx);
        connCard.setOrientation(LinearLayout.VERTICAL);
        connCard.setPadding(10, 14, 10, 14);
        connTitle = label(ctx, "CONNECTIVITY");
        connTitle.setPadding(12, 4, 12, 8);
        connCard.addView(connTitle);
        wifiRow = new Row(ctx, "wifi", "Wi-Fi");
        btRow = new Row(ctx, "bluetooth", "Bluetooth");
        connCard.addView(wifiRow.root, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 56));
        connCard.addView(btRow.root, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 56));
        right.addView(connCard, new LinearLayout.LayoutParams(RIGHT_W, LayoutParams.WRAP_CONTENT));
        addView(right, at(RIGHT_X, PAD, RIGHT_W, TOP_H));

        // ---------------------------------------------------------------- mini player
        bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(12, 0, 14, 0);
        eq = new EqBarsView(ctx);
        bar.addView(eq, new LinearLayout.LayoutParams(64, 64));
        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        npTitle = text(ctx, 16, Fonts.inter(ctx.getAssets(), 600));
        npTitle.setSingleLine(true);
        npTitle.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(npTitle);
        npSub = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
        npSub.setSingleLine(true);
        npSub.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(npSub, margins(0, 3));
        info.setClickable(true);
        info.setContentDescription("Open the media page");
        info.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (DrivePage.this.openMedia != null) {
                    DrivePage.this.openMedia.run();
                }
            }
        });
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(220, LayoutParams.WRAP_CONTENT);
        il.leftMargin = 16;
        bar.addView(info, il);
        LinearLayout prog = new LinearLayout(ctx);
        prog.setGravity(Gravity.CENTER_VERTICAL);
        npPos = text(ctx, 13, Fonts.grotesk(ctx.getAssets(), 500));
        prog.addView(npPos);
        FrameLayout track = new FrameLayout(ctx);
        npTrack = new View(ctx);
        track.addView(npTrack, new LayoutParams(LayoutParams.MATCH_PARENT, 4, Gravity.CENTER_VERTICAL));
        npFill = new View(ctx);
        npFill.setPivotX(0);
        npFill.setScaleX(0);
        track.addView(npFill, new LayoutParams(LayoutParams.MATCH_PARENT, 4, Gravity.CENTER_VERTICAL));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, 8, 1f);
        tl.leftMargin = 12;
        tl.rightMargin = 12;
        prog.addView(track, tl);
        npDur = text(ctx, 13, Fonts.grotesk(ctx.getAssets(), 500));
        prog.addView(npDur);
        LinearLayout.LayoutParams pgl = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        pgl.leftMargin = 16;
        pgl.rightMargin = 16;
        bar.addView(prog, pgl);
        prev = new TransportButton(ctx, TransportButton.PREV);
        play = new TransportButton(ctx, TransportButton.PLAY);
        next = new TransportButton(ctx, TransportButton.NEXT);
        play.setStyle(true, 24);
        bar.addView(prev, new LinearLayout.LayoutParams(48, 48));
        LinearLayout.LayoutParams pbl = new LinearLayout.LayoutParams(56, 56);
        pbl.leftMargin = 8;
        pbl.rightMargin = 8;
        bar.addView(play, pbl);
        bar.addView(next, new LinearLayout.LayoutParams(48, 48));
        prev.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                DrivePage.this.nowPlaying.prev();
            }
        });
        play.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                DrivePage.this.nowPlaying.playPause();
            }
        });
        next.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                DrivePage.this.nowPlaying.next();
            }
        });
        addView(bar, at(PAD, BAR_Y, 874, 88));

        // Static groups are drawn once into GPU layers and just copied each frame. This ROM has
        // partial screen updates off, so every frame repaints the whole screen; without layers the
        // cards and text alone cost ~12 ms of GPU per frame on the Mali-G31.
        for (View v : new View[]{right, stats, gearStrip, top, gpsPill, headingPill, attribution, info, prog, prev, play, next}) {
            v.setLayerType(LAYER_TYPE_HARDWARE, null);
        }

        // ---------------------------------------------------------------- data
        speedSource = new SpeedSource(ctx, this);
        placeNamer = new PlaceNamer(ctx, new PlaceNamer.Listener() {
            public void onPlace(String s, String a) {
                street.setText(s);
                area.setText(a);
                placeLine = a == null || a.isEmpty() ? s : s + ", " + a;
            }
        });
        weatherClient = new WeatherClient(ctx, version, new WeatherClient.Listener() {
            public void onWeather(Weather w, long at) {
                weather = w;
                weatherAt = at;
                showWeather();
                showWeatherAge();
            }

            public void onAirQuality(AirQuality a, long at) {
                air = a;
                airAt = at;
                showAir();
            }
        });
        connectivity = new Connectivity(ctx, new Connectivity.Listener() {
            public void onConnectivity(Connectivity c) {
                showConnectivity();
            }
        });
        wifiRow.root.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                connectivity.openWifi();
            }
        });
        btRow.root.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                connectivity.toggleBluetooth();
            }
        });
        // Until the first fix, weather and the theme use the fallback city.
        weatherClient.onPosition(spec.cityLat, spec.cityLon);
        updateStats(SystemClock.elapsedRealtime());
        onNowPlaying();
    }

    // ================================================================ phone remote

    private boolean remoteListening;
    private String placeLine;
    private long remoteSampleAt;

    /**
     * While a phone is watching, GPS keeps running even with another app in front, so the phone's
     * Drive tab and its "no typing while moving" lock see the real speed. Main thread.
     */
    public void setRemoteListening(boolean on) {
        if (on == remoteListening) {
            return;
        }
        remoteListening = on;
        if (!resumed) {
            if (on) {
                speedSource.start();
            } else {
                speedSource.stop();
            }
        }
    }

    /** What the phone's Drive tab shows; speed is null without a recent GPS fix. Main thread. */
    public RemoteSections.Drive remoteDrive() {
        long now = SystemClock.elapsedRealtime();
        RemoteSections.Drive d = new RemoteSections.Drive();
        if (!filter.isStale(now)) {
            double kmh = filter.target(now);
            if (!looping) { // the frame loop isn't running (another page, or in the background): keep gear and trip going here
                gears.update(kmh);
                if (now - remoteSampleAt >= 1000) {
                    trip.sample(kmh, now);
                    remoteSampleAt = now;
                }
            }
            d.speedKmh = kmh;
            String mode = GearEstimator.mode(kmh, spec.modeThresholds);
            d.gear = mode.equals("PARKED") ? "P" : GearEstimator.label(gears.gear());
            d.mode = mode.charAt(0) + mode.substring(1).toLowerCase(java.util.Locale.ROOT);
        }
        d.avgKmh = (double) trip.average();
        d.maxKmh = (double) trip.max();
        d.tripSeconds = trip.elapsedMs(now) / 1000;
        d.place = placeLine;
        if (weather != null) {
            d.tempC = weather.temperature;
            d.weatherCode = weather.code;
            d.isDay = weather.isDay;
        }
        return d;
    }

    // ================================================================ lifecycle

    public void onResume() {
        resumed = true;
        if (!speedSource.start()) {
            gpsPill.setText("GPS · off or no permission");
        }
        connectivity.start();
        updateLoop();
    }

    public void onPause() {
        resumed = false;
        if (!remoteListening) {
            speedSource.stop();
        }
        connectivity.stop();
        updateLoop();
    }

    public void release() {
        onPause();
        map.release();
        placeNamer.release();
        weatherClient.release();
        main.removeCallbacksAndMessages(null);
    }

    @Override
    public void onPageVisible(boolean v) {
        visible = v;
        updateLoop();
    }

    @Override
    public void onPagesMoving(boolean m) {
        moving = m;
    }

    private void updateLoop() {
        boolean on = visible && resumed;
        if (on && !looping) {
            looping = true;
            lastFrame = 0;
            Choreographer.getInstance().postFrameCallback(this);
        } else if (!on && looping) {
            looping = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    /** Debug: simulate a drive (speed changes every few seconds, position creeping north-east). */
    public void setFakeDrive(boolean on) {
        if (on == fakeDrive) {
            return;
        }
        fakeDrive = on;
        if (on) {
            fakeSpeed = 0;
            fakeTarget = 45;
            fakeTick = 0;
            main.post(fakeStep);
        } else {
            main.removeCallbacks(fakeStep);
        }
    }

    private final Runnable fakeStep = new Runnable() {
        public void run() {
            if (!fakeDrive) {
                return;
            }
            if (++fakeTick % 8 == 0) {
                double[] choices = {0, 20, 35, 50, 65, 80, 100, 120};
                fakeTarget = choices[(int) (Math.random() * choices.length)];
            }
            double diff = fakeTarget - fakeSpeed;
            fakeSpeed += Math.signum(diff) * Math.min(Math.abs(diff), 4 + Math.random() * 6);
            if (Double.isNaN(fakeLat)) {
                fakeLat = spec.cityLat;
                fakeLon = spec.cityLon;
            }
            double m = fakeSpeed / 3.6;
            fakeLat += m * Math.cos(Math.toRadians(20)) / 111_320.0;
            fakeLon += m * Math.sin(Math.toRadians(20)) / (111_320.0 * Math.cos(Math.toRadians(fakeLat)));
            Location l = new Location("fake");
            l.setLatitude(fakeLat);
            l.setLongitude(fakeLon);
            l.setSpeed((float) m);
            l.setBearing(20);
            l.setAccuracy(4);
            handleFix(l);
            onSatellites(11, 18);
            main.postDelayed(this, 1000);
        }
    };

    // ================================================================ data in

    /**
     * Debug, for screenshots that mustn't show where the unit really is: pins the map, place name,
     * weather and sun times to this spot and ignores real GPS until the launcher restarts.
     */
    public void setFakePlace(double lat, double lon) {
        fakePlace = true;
        placeNamer.reset(); // their throttles would otherwise keep the name and weather of the real position
        weatherClient.reset();
        air = null; // the real position's AQI; the pinned spot's arrives with its weather
        showAir();
        Location l = new Location("fake");
        l.setLatitude(lat);
        l.setLongitude(lon);
        l.setAccuracy(4);
        onSatellites(11, 18);
        handleFix(l);
    }

    @Override
    public void onFix(Location l) {
        if (!fakeDrive && !fakePlace) {
            handleFix(l);
        }
    }

    private void handleFix(Location l) {
        long now = SystemClock.elapsedRealtime();
        filter.onFix(l.hasSpeed() ? l.getSpeed() : 0, l.hasSpeed(), l.hasAccuracy() ? l.getAccuracy() : 999, now);
        map.moveTo(l.getLatitude(), l.getLongitude(), 1000);
        if (l.hasBearing() && l.hasSpeed() && l.getSpeed() > 1.4f) { // bearing is noise when nearly stopped
            puck.setBearing(l.getBearing());
            headingPill.setText(compass(l.getBearing()));
        }
        theme.setLocation(l.getLatitude(), l.getLongitude());
        placeNamer.onPosition(l.getLatitude(), l.getLongitude());
        weatherClient.onPosition(l.getLatitude(), l.getLongitude());
        showGps(l);
    }

    @Override
    public void onSatellites(int used, int visibleCount) {
        sats = used;
    }

    private void showGps(Location l) {
        StringBuilder b = new StringBuilder("GPS");
        if (sats >= 0) {
            b.append(" · ").append(sats).append(" sats");
        }
        if (l.hasAccuracy()) {
            b.append(" · ±").append(Math.round(l.getAccuracy())).append(" m");
        }
        gpsPill.setText(b.toString());
    }

    static String compass(float bearing) {
        String[] pts = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
        int i = (int) Math.round(((bearing % 360) + 360) % 360 / 22.5) % 16;
        return pts[i] + " " + Math.round(((bearing % 360) + 360) % 360) + "°";
    }

    /** Called by MainActivity whenever the media session changes. */
    public void onNowPlaying() {
        boolean has = !nowPlaying.title().isEmpty();
        npTitle.setText(has ? nowPlaying.title() : "Nothing playing");
        String src = sourceName(nowPlaying.sourcePackage());
        String artist = nowPlaying.artist();
        npSub.setText(has ? (artist.isEmpty() ? src : src.isEmpty() ? artist : artist + " · " + src) : "Swipe to Media to pick a source");
        play.setPlaying(nowPlaying.isPlaying());
        eq.setPlaying(nowPlaying.isPlaying());
        updateProgress();
    }

    private String sourceName(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return "";
        }
        if (pkg.equals("com.android.bluetooth")) {
            return "Bluetooth";
        }
        String n = appNames.get(pkg);
        if (n == null) {
            try {
                PackageManager pm = getContext().getPackageManager();
                n = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            } catch (PackageManager.NameNotFoundException e) {
                n = "";
            }
            appNames.put(pkg, n);
        }
        return n;
    }

    // ================================================================ frame loop

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!looping) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        // Pace at 30 fps: on this ROM every frame repaints the whole screen (partial updates are
        // off) and the Mali-G31 needs ~13–16 ms for this page, so 60 fps can't be held. A steady
        // 30 fps (33 ms budget, 2× headroom) looks smooth; an uneven 40–60 stutters.
        if (lastFrame != 0 && now - lastFrame < FRAME_MS - 4) {
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        if (moving) { // sliding between pages: keep the cached layer, catch up when it settles
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        long dt = lastFrame == 0 ? FRAME_MS : Math.min(100, now - lastFrame);
        lastFrame = now;
        boolean gliding = map.tick(now);
        if (eq.isPlaying()) {
            eq.tick();
        }

        double kmh = filter.displayAt(now);
        // The marker pulses while moving; parked with no music, nothing redraws (cool, idle GPU).
        if (gliding || kmh > 0.05) {
            puck.tick();
        }
        int color = theme.speedColor(kmh);
        gears.update(kmh);
        gauge.setSpeed(kmh, color, GearEstimator.mode(kmh, spec.modeThresholds));
        gearStrip.setState(gears.gear(), gears.shiftHint(kmh, filter.accelerating(now)), color);

        if (kmh > 0.05) {
            ringAngle = (ringAngle + dt / 9000f * 360f * (float) (kmh / 25)) % 360f;
            ring.setRotation(ringAngle);
            streakOffset += dt / 1800f * (float) (kmh / 55);
            streaks.setOffset(streakOffset);
        }
        float targetLevel = kmh < 0.5 ? 0f : (float) Math.min(1, 0.2 + kmh / 90);
        streakLevel += (targetLevel - streakLevel) * Math.min(1f, dt / 400f);
        if (Math.abs(targetLevel - streakLevel) < 0.004f) {
            streakLevel = targetLevel; // settle exactly, or the fade keeps the screen redrawing forever
        }
        streaks.setLevel(streakLevel, color);
        if (color != shownColor) {
            shownColor = color;
            ring.setColor(color);
            map.setSpeedColor(color);
            puck.setColors(color, theme.color(Palette.TEXT), theme.color(Palette.BG));
        }

        if (now - lastSecond >= 1000) {
            lastSecond = now;
            trip.sample(filter.target(now), now);
            updateStats(now);
            updateProgress();
            if (filter.isStale(now) && map.hasPosition() && !fakeDrive && !fakePlace) {
                gpsPill.setText(sats > 0 ? "GPS · " + sats + " sats · no fix" : "GPS · searching");
            }
            showWeatherAge();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void updateStats(long now) {
        avgValue.setText(String.valueOf(trip.average()));
        maxValue.setText(String.valueOf(trip.max()));
        driveValue.setText(TripStats.clock(trip.elapsedMs(now)));
    }

    private void updateProgress() {
        long dur = nowPlaying.durationMs();
        long pos = nowPlaying.positionMs();
        npPos.setText(TripStats.clock(pos));
        npDur.setText(dur > 0 ? TripStats.clock(dur) : "--:--");
        npFill.setScaleX(dur > 0 ? Math.min(1f, pos / (float) dur) : 0f);
    }

    // ================================================================ theme

    @Override
    public void onTheme(ThemeHost t) {
        int surface = t.color(Palette.SURFACE);
        int surface2 = t.color(Palette.SURFACE2);
        int line = t.color(Palette.LINE);
        int text = t.color(Palette.TEXT);
        int muted = t.color(Palette.MUTED);
        int soft = t.color(Palette.SOFT);
        int accent = t.accent();
        int accent2 = t.accent2();
        int mapBg = t.color(Palette.MAP);

        // No fill under the map (the tiles cover it); the border is drawn on top as a foreground.
        mapCard.setBackground(null);
        mapCard.setForeground(card(0x00000000, line, 24));
        mapTopFade.setColors(new int[]{mapBg, NeonColor.withAlpha(mapBg, 230), NeonColor.withAlpha(mapBg, 0)});
        map.setTheme(t, t.speedColor(filter.displayAt(SystemClock.elapsedRealtime())));
        shownColor = 0;
        locLabel.setTextColor(accent);
        locLabel.setCompoundDrawablesRelative(sized(Icons.get(getContext(), "map_pin", accent), 16), null, null, null);
        street.setTextColor(text);
        area.setTextColor(muted);
        for (TextView p : new TextView[]{gpsPill, headingPill}) {
            p.setBackground(card(t.color(Palette.CHIP), line, 18));
            p.setTextColor(soft);
        }
        gpsPill.setCompoundDrawablesRelative(sized(Icons.get(getContext(), "locate_fixed", accent), 16), null, null, null);
        headingPill.setCompoundDrawablesRelative(sized(Icons.get(getContext(), "navigation", accent), 16), null, null, null);
        attribution.setTextColor(NeonColor.withAlpha(muted, 200));

        int bg = t.color(Palette.BG);
        fadeLeft.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{bg, NeonColor.withAlpha(bg, 0)}));
        fadeRight.setBackground(new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[]{bg, NeonColor.withAlpha(bg, 0)}));
        gauge.setTheme(t);
        gearStrip.setTheme(t);
        stats.setBackground(card(surface, line, 18));
        for (int i = 0; i < stats.getChildCount(); i++) {
            View c = stats.getChildAt(i);
            if (c instanceof LinearLayout) {
                LinearLayout cell = (LinearLayout) c;
                ((TextView) cell.getChildAt(0)).setTextColor(muted);
                ((TextView) cell.getChildAt(1)).setTextColor(text);
            } else {
                c.setBackgroundColor(line);
            }
        }

        clock.setTextColor(text);
        ampm.setTextColor(muted);
        date.setTextColor(muted);
        boolean up = t.phase() == ThemePhase.DAY || t.phase() == ThemePhase.DAWN;
        phaseIcon.setImageDrawable(Icons.get(getContext(), up ? "sun" : "moon", accent2));
        phaseText.setText(t.label());
        phaseText.setTextColor(muted);

        weatherCard.setBackground(card(surface, line, 24));
        weatherTitle.setTextColor(accent);
        weatherSource.setTextColor(muted);
        weatherTemp.setTextColor(text);
        weatherDesc.setTextColor(muted);
        weatherMore.setTextColor(muted);
        showWeather();
        showAir();

        connCard.setBackground(card(surface, line, 24));
        connTitle.setTextColor(accent);
        showConnectivity();

        bar.setBackground(card(surface, line, 24));
        eq.setColors(accent, accent2, surface2);
        npTitle.setTextColor(text);
        npSub.setTextColor(muted);
        npPos.setTextColor(muted);
        npDur.setTextColor(muted);
        npTrack.setBackground(round(line, 2));
        npFill.setBackground(round(accent, 2));
        prev.setColors(text, 0);
        next.setColors(text, 0);
        play.setColors(t.color(Palette.ON_ACCENT), accent);
    }

    /** Weather older than this means the unit has been offline (it refreshes well within it). */
    private static final long WEATHER_STALE_MS = 90 * 60_000L;

    /** "Outside · Open-Meteo", or how old the shown weather is once the unit has been offline a while. */
    private void showWeatherAge() {
        long age = weatherAt == 0 ? 0 : System.currentTimeMillis() - weatherAt;
        String s;
        if (age < WEATHER_STALE_MS) {
            s = "Outside · Open-Meteo";
        } else {
            long min = age / 60_000L;
            s = "Offline · updated " + (min < 120 ? min + " min" : (min / 60) + " h") + " ago";
        }
        if (!s.contentEquals(weatherSource.getText())) {
            weatherSource.setText(s);
        }
        showAir();
    }

    /** Called every second and on theme changes; only touches the view when what it shows changes. */
    private void showAir() {
        boolean fresh = air != null && System.currentTimeMillis() - airAt < AIR_STALE_MS;
        String key = fresh ? air.usAqi + "/" + theme.light() + "/" + theme.color(Palette.SOFT) : "";
        if (key.equals(airShown)) {
            return;
        }
        airShown = key;
        if (!fresh) {
            weatherAqi.setVisibility(GONE);
            return;
        }
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(AirQuality.color(air.usAqi));
        if (theme.light()) {
            dot.setStroke(1, theme.color(Palette.TEXT)); // yellow and green vanish on the day palette's white
        }
        dot.setBounds(0, 0, 12, 12);
        weatherAqi.setCompoundDrawables(dot, null, null, null);
        weatherAqi.setText(air.text());
        weatherAqi.setTextColor(theme.color(Palette.SOFT));
        weatherAqi.setVisibility(VISIBLE);
    }

    private void showWeather() {
        int accent2 = theme.accent2();
        if (weather == null) {
            weatherIcon.setImageDrawable(Icons.get(getContext(), "cloud", accent2));
            return;
        }
        weatherIcon.setImageDrawable(Icons.get(getContext(), Weather.icon(weather.code, weather.isDay), accent2));
        weatherTemp.setText(Math.round(weather.temperature) + "°");
        weatherDesc.setText(Weather.describe(weather.code, weather.isDay));
        StringBuilder b = new StringBuilder();
        if (!Double.isNaN(weather.high) && !Double.isNaN(weather.low)) {
            b.append("H ").append(Math.round(weather.high)).append("° · L ").append(Math.round(weather.low)).append("°");
        }
        if (!Double.isNaN(weather.windKmh)) {
            b.append(b.length() > 0 ? "\n" : "").append("Wind ").append(Math.round(weather.windKmh)).append(" km/h");
        }
        if (weather.humidity >= 0) {
            b.append(b.length() > 0 ? "\n" : "").append("Humidity ").append(weather.humidity).append("%");
        }
        weatherMore.setText(b.toString());
    }

    private void showConnectivity() {
        wifiRow.show(connectivity.wifiOn, connectivity.wifiText);
        btRow.show(connectivity.btOn, connectivity.btText);
    }

    // ================================================================ view helpers

    /** One row of the connectivity card: icon chip, name, status, status dot. */
    private final class Row {
        final LinearLayout root;
        final String icon;
        final ImageView chip;
        final TextView name;
        final TextView sub;
        final View dot;

        Row(Context ctx, String icon, String title) {
            this.icon = icon;
            root = new LinearLayout(ctx);
            root.setGravity(Gravity.CENTER_VERTICAL);
            root.setPadding(12, 0, 12, 0);
            root.setClickable(true);
            root.setFocusable(true);
            chip = new ImageView(ctx);
            chip.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            chip.setPadding(10, 10, 10, 10);
            root.addView(chip, new LinearLayout.LayoutParams(40, 40));
            LinearLayout t = new LinearLayout(ctx);
            t.setOrientation(LinearLayout.VERTICAL);
            name = text(ctx, 15, Fonts.inter(ctx.getAssets(), 600));
            name.setText(title);
            t.addView(name);
            sub = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(sub, margins(0, 2));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            tl.leftMargin = 14;
            tl.rightMargin = 10;
            root.addView(t, tl);
            dot = new View(ctx);
            root.addView(dot, new LinearLayout.LayoutParams(8, 8));
        }

        void show(boolean on, String status) {
            int accent = theme.accent();
            root.setContentDescription(name.getText() + ", " + status);
            chip.setImageDrawable(Icons.get(getContext(), icon, on ? accent : theme.color(Palette.FAINT)));
            chip.setBackground(round(on ? NeonColor.withAlpha(accent, 0x22) : theme.color(Palette.SURFACE2), 12));
            name.setTextColor(theme.color(Palette.TEXT));
            sub.setText(status);
            sub.setTextColor(theme.color(Palette.MUTED));
            dot.setBackground(round(on ? theme.color(Palette.OK) : theme.color(Palette.DOT_OFF), 4));
        }
    }





    private static TextView pill(Context c, String s) {
        TextView t = text(c, 13, Fonts.inter(c.getAssets(), 400));
        t.setText(s);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(14, 0, 14, 0);
        t.setCompoundDrawablePadding(8);
        t.setSingleLine(true);
        return t;
    }


    private static TextView statCell(Context c, LinearLayout parent, String name, boolean divider) {
        LinearLayout cell = new LinearLayout(c);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(20, 0, 20, 0);
        TextView l = text(c, 11, Fonts.inter(c.getAssets(), 400));
        l.setLetterSpacing(0.14f);
        l.setText(name);
        cell.addView(l);
        TextView v = text(c, 22, Fonts.grotesk(c.getAssets(), 600));
        v.setText("0");
        v.setMinWidth(48);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.addView(v, margins(0, 2));
        parent.addView(cell);
        if (divider) {
            parent.addView(new View(c), new LinearLayout.LayoutParams(1, 32));
        }
        return v;
    }



}
