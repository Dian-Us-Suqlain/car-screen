package com.carscreen.launcher.page;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.carscreen.launcher.NowPlaying;
import com.carscreen.launcher.core.JsonObj;
import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.RemoteSections;
import com.carscreen.launcher.core.Spectrum;
import com.carscreen.launcher.core.TripStats;
import com.carscreen.launcher.core.VizGeometry;
import com.carscreen.launcher.data.AudioViz;
import com.carscreen.launcher.ui.DiscView;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.Icons;
import com.carscreen.launcher.ui.NeonPager;
import com.carscreen.launcher.ui.SliderView;
import com.carscreen.launcher.ui.ThemeHost;
import com.carscreen.launcher.ui.TransportButton;
import com.carscreen.launcher.ui.VisualizerView;

import java.util.ArrayList;
import java.util.List;

import static com.carscreen.launcher.ui.Views.at;
import static com.carscreen.launcher.ui.Views.card;
import static com.carscreen.launcher.ui.Views.margins;
import static com.carscreen.launcher.ui.Views.round;
import static com.carscreen.launcher.ui.Views.sized;
import static com.carscreen.launcher.ui.Views.text;
import static com.carscreen.launcher.ui.Views.textClock;

/**
 * The Media page from the approved design (1280×720): source switcher, spinning disc, track info
 * with seek and transport, a volume column, the 64-bar visualiser, sound presets and "up next".
 * The bars follow the real audio when the unit lets us capture it, otherwise a simulation.
 */
public final class MediaPage extends FrameLayout implements ThemeHost.Listener, NeonPager.PageAware,
        Choreographer.FrameCallback {

    private static final String TAG = "CarScreen";
    private static final int PAD = 28;
    private static final long FRAME_MS = 33;
    private static final long DISC_REV_MS = 6000;

    /** An audio source: shown only if one of its apps is installed. */
    private static final class Source {
        final String name;
        final String icon;
        final String device;
        final String[] packages;     // first installed one is launched
        final String[] sessions;     // media-session packages that mean "this source is playing"
        String launch;
        TextView chip;

        Source(String name, String icon, String device, String[] packages, String[] sessions) {
            this.name = name;
            this.icon = icon;
            this.device = device;
            this.packages = packages;
            this.sessions = sessions;
        }
    }

    private final ThemeHost theme;
    private final NowPlaying nowPlaying;
    private final Runnable requestAudioPermission;
    private final AudioManager audio;
    private final SharedPreferences prefs;
    private final AudioViz viz;
    private final Spectrum.FallbackDetector fallback = new Spectrum.FallbackDetector();
    private final List<Source> sources = new ArrayList<>();

    private final TextView heading;
    private final LinearLayout sourceGroup;
    private final TextClock clock;
    private final FrameLayout discCard;
    private final DiscView disc;
    private final TextView from;
    private final TextView title;
    private final TextView artist;
    private final SliderView seek;
    private final TextView pos;
    private final TextView dur;
    private final ImageView shuffle;
    private final ImageView repeat;
    private final TransportButton prev;
    private final TransportButton play;
    private final TransportButton next;
    private final LinearLayout volCard;
    private final TextView volLabel;
    private final TextView volText;
    private final SliderView volume;
    private final ImageView mute;
    private final VisualizerView bars;
    /** The style's name, shown for a second after a tap on the visualiser. */
    private final TextView vizStyleLabel;
    private final TextView vizHint;
    private final TextView soundLabel;
    private final List<TextView> presetChips = new ArrayList<>();
    private final TextView tune;
    private final LinearLayout upNextCard;
    private final ImageView upNextIcon;
    private final TextView upNextLabel;
    private final TextView upNextText;

    private final float[] levels = new float[Spectrum.BARS];
    private final float[] target = new float[Spectrum.BARS];
    private final float[] real = new float[Spectrum.BARS];
    private final float[] agc = new float[Spectrum.BARS];
    private int[] edges;
    private int edgesFor;
    private String preset;
    private boolean visible;
    private boolean resumed;
    private boolean looping;
    private boolean moving;
    private long lastFrame;
    private long lastSlow;
    private float discAngle;
    private boolean showingSim = true;
    private int volBeforeMute;
    private PlaybackState.CustomAction shuffleAction;
    private PlaybackState.CustomAction repeatAction;

    private final BroadcastReceiver volumeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            showVolume(); // the car's knob or another app changed it
        }
    };

    public MediaPage(Context ctx, ThemeHost theme, NowPlaying nowPlaying, Runnable requestAudioPermission) {
        super(ctx);
        this.theme = theme;
        this.nowPlaying = nowPlaying;
        this.requestAudioPermission = requestAudioPermission;
        this.audio = ctx.getSystemService(AudioManager.class);
        this.prefs = ctx.getSharedPreferences("media", Context.MODE_PRIVATE);
        this.preset = prefs.getString("preset", "Flat");
        this.viz = new AudioViz(ctx, new AudioViz.Listener() {
            public void onFft(byte[] fft) {
                if (edges == null || edgesFor != fft.length) {
                    edges = Spectrum.edges(fft.length);
                    edgesFor = fft.length;
                }
                float peak = Spectrum.fromFft(fft, edges, preset, agc, real);
                fallback.update(MediaPage.this.nowPlaying.isPlaying(), peak, SystemClock.elapsedRealtime());
            }
        });
        java.util.Arrays.fill(levels, Spectrum.FLOOR);

        // ---------------------------------------------------------------- header
        LinearLayout header = new LinearLayout(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        heading = text(ctx, 30, Fonts.grotesk(ctx.getAssets(), 600));
        heading.setText("Media");
        header.addView(heading);
        sourceGroup = new LinearLayout(ctx);
        sourceGroup.setPadding(4, 4, 4, 4);
        addSources(ctx);
        LinearLayout.LayoutParams sgl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 50);
        sgl.leftMargin = 24;
        header.addView(sourceGroup, sgl);
        header.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
        clock = textClock(ctx, "h:mm a", "H:mm", 24, Fonts.grotesk(ctx.getAssets(), 500));
        header.addView(clock);
        addView(header, at(PAD, PAD, 1280 - 2 * PAD, 50));

        // ---------------------------------------------------------------- disc
        int rowY = PAD + 50 + 20;
        discCard = new FrameLayout(ctx);
        disc = new DiscView(ctx);
        discCard.addView(disc, new LayoutParams(DiscView.SIZE, DiscView.SIZE, Gravity.CENTER));
        addView(discCard, at(PAD, rowY, 320, 320));

        // ---------------------------------------------------------------- info + controls
        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        from = text(ctx, 14, Fonts.inter(ctx.getAssets(), 400));
        from.setSingleLine(true);
        info.addView(from);
        title = text(ctx, 48, Fonts.grotesk(ctx.getAssets(), 600));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title, margins(0, 10));
        artist = text(ctx, 20, Fonts.inter(ctx.getAssets(), 400));
        artist.setSingleLine(true);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(artist, margins(0, 6));
        seek = new SliderView(ctx, false);
        seek.setContentDescription("Seek");
        LinearLayout.LayoutParams skl = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 24);
        skl.topMargin = 28;
        info.addView(seek, skl);
        LinearLayout times = new LinearLayout(ctx);
        pos = text(ctx, 13, Fonts.grotesk(ctx.getAssets(), 500));
        times.addView(pos, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        dur = text(ctx, 13, Fonts.grotesk(ctx.getAssets(), 500));
        times.addView(dur);
        LinearLayout.LayoutParams tml = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tml.topMargin = 6;
        info.addView(times, tml);
        LinearLayout controls = new LinearLayout(ctx);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        shuffle = iconButton(ctx, "Shuffle");
        repeat = iconButton(ctx, "Repeat");
        prev = new TransportButton(ctx, TransportButton.PREV);
        play = new TransportButton(ctx, TransportButton.PLAY);
        next = new TransportButton(ctx, TransportButton.NEXT);
        prev.setStyle(false, 26);
        next.setStyle(false, 26);
        play.setStyle(true, 34);
        controls.addView(shuffle, gap(new LinearLayout.LayoutParams(52, 52), 0));
        controls.addView(prev, gap(new LinearLayout.LayoutParams(64, 64), 18));
        controls.addView(play, gap(new LinearLayout.LayoutParams(84, 84), 18));
        controls.addView(next, gap(new LinearLayout.LayoutParams(64, 64), 18));
        controls.addView(repeat, gap(new LinearLayout.LayoutParams(52, 52), 18));
        info.addView(controls, margins(0, 16));
        int infoX = PAD + 320 + 28;
        int volX = 1280 - PAD - 120;
        addView(info, at(infoX, rowY, volX - 28 - infoX, 320));

        // ---------------------------------------------------------------- volume
        volCard = new LinearLayout(ctx);
        volCard.setOrientation(LinearLayout.VERTICAL);
        volCard.setGravity(Gravity.CENTER_HORIZONTAL);
        volCard.setPadding(0, 16, 0, 16);
        volLabel = text(ctx, 11, Fonts.inter(ctx.getAssets(), 400));
        volLabel.setLetterSpacing(0.14f);
        volLabel.setText("VOLUME");
        volCard.addView(volLabel, margins(0, 0)); // wrap width, so the card's centring applies
        volText = text(ctx, 28, Fonts.grotesk(ctx.getAssets(), 600));
        volCard.addView(volText, margins(0, 10));
        volume = new SliderView(ctx, true);
        volume.setContentDescription("Volume");
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(52, 0, 1f);
        vl.topMargin = 10;
        volCard.addView(volume, vl);
        mute = iconButton(ctx, "Mute");
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(44, 44);
        ml.topMargin = 10;
        volCard.addView(mute, ml);
        addView(volCard, at(volX, rowY, 120, 320));

        // ---------------------------------------------------------------- visualiser
        int vizY = rowY + 320 + 20;
        bars = new VisualizerView(ctx);
        bars.setStyle(VizGeometry.Style.parse(prefs.getString("vizStyle", null)));
        bars.setContentDescription("Visualiser: tap to change the style");
        addView(bars, at(PAD, vizY, 1280 - 2 * PAD, 150));
        vizStyleLabel = text(ctx, 13, Fonts.inter(ctx.getAssets(), 600));
        vizStyleLabel.setPadding(14, 8, 14, 8);
        vizStyleLabel.setAlpha(0f);
        addView(vizStyleLabel, at(PAD + 12, vizY + 10, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        bars.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                VizGeometry.Style next = bars.style().next();
                bars.setStyle(next);
                prefs.edit().putString("vizStyle", next.name()).apply();
                vizStyleLabel.setText(next.label);
                vizStyleLabel.animate().cancel();
                vizStyleLabel.setAlpha(1f);
                vizStyleLabel.animate().alpha(0f).setStartDelay(1000).setDuration(400).start();
            }
        });
        vizHint = text(ctx, 13, Fonts.inter(ctx.getAssets(), 400));
        vizHint.setText("Bars are simulated · tap to follow the music");
        vizHint.setPadding(14, 8, 14, 8);
        vizHint.setVisibility(GONE);
        LayoutParams hl = at(0, vizY + 150 - 36, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        hl.gravity = Gravity.END | Gravity.TOP;
        hl.leftMargin = 0;
        hl.rightMargin = PAD;
        addView(vizHint, hl);

        // ---------------------------------------------------------------- presets + up next
        int rowY2 = vizY + 150 + 20;
        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        soundLabel = text(ctx, 11, Fonts.inter(ctx.getAssets(), 400));
        soundLabel.setLetterSpacing(0.14f);
        soundLabel.setText("SOUND");
        bottom.addView(soundLabel, gap(new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT), 0));
        for (final String p : Spectrum.PRESETS) {
            TextView chip = chip(ctx, p);
            chip.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    preset = p;
                    prefs.edit().putString("preset", p).apply();
                    paintChips();
                }
            });
            presetChips.add(chip);
            bottom.addView(chip, gap(new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 40), presetChips.size() == 1 ? 12 : 8));
        }
        tune = chip(ctx, "Tune");
        tune.setCompoundDrawablePadding(6);
        tune.setContentDescription("Open the unit's equaliser (the presets only shape the bars)");
        tune.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                openEqualiser();
            }
        });
        bottom.addView(tune, gap(new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 40), 8));

        upNextCard = new LinearLayout(ctx);
        upNextCard.setGravity(Gravity.CENTER_VERTICAL);
        upNextCard.setPadding(8, 8, 14, 8);
        upNextIcon = new ImageView(ctx);
        upNextIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        upNextIcon.setPadding(12, 12, 12, 12);
        upNextCard.addView(upNextIcon, new LinearLayout.LayoutParams(44, 44));
        LinearLayout ut = new LinearLayout(ctx);
        ut.setOrientation(LinearLayout.VERTICAL);
        upNextLabel = text(ctx, 11, Fonts.inter(ctx.getAssets(), 400));
        upNextLabel.setLetterSpacing(0.14f);
        upNextLabel.setText("UP NEXT");
        ut.addView(upNextLabel);
        upNextText = text(ctx, 15, Fonts.inter(ctx.getAssets(), 600));
        upNextText.setSingleLine(true);
        upNextText.setEllipsize(TextUtils.TruncateAt.END);
        ut.addView(upNextText, margins(0, 2));
        upNextCard.addView(ut, gap(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f), 12));
        bottom.addView(upNextCard, gap(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f), 24));
        addView(bottom, at(PAD, rowY2, 930, 64));

        // ---------------------------------------------------------------- actions
        seek.setListener(new SliderView.Listener() {
            public void onValue(SliderView s, float v, boolean done) {
                long d = MediaPage.this.nowPlaying.durationMs();
                pos.setText(TripStats.clock((long) (v * d)));
                if (done) {
                    MediaPage.this.nowPlaying.seekTo((long) (v * d));
                }
            }
        });
        volume.setListener(new SliderView.Listener() {
            public void onValue(SliderView s, float v, boolean done) {
                setVolume(Math.round(v * maxVolume()));
            }
        });
        mute.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                int cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                if (cur > 0) {
                    volBeforeMute = cur;
                    setVolume(0);
                } else {
                    setVolume(volBeforeMute > 0 ? volBeforeMute : maxVolume() / 3);
                }
            }
        });
        prev.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                MediaPage.this.nowPlaying.prev();
            }
        });
        play.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                MediaPage.this.nowPlaying.playPause();
            }
        });
        next.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                MediaPage.this.nowPlaying.next();
            }
        });
        shuffle.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                MediaPage.this.nowPlaying.sendCustomAction(shuffleAction);
            }
        });
        repeat.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                MediaPage.this.nowPlaying.sendCustomAction(repeatAction);
            }
        });
        vizHint.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (MediaPage.this.requestAudioPermission != null) {
                    MediaPage.this.requestAudioPermission.run();
                }
            }
        });

        // Static groups are copied from GPU layers each frame (this ROM repaints the whole screen).
        for (View v : new View[]{header, discCard, info, volCard, bottom}) {
            v.setLayerType(LAYER_TYPE_HARDWARE, null);
        }
        showVolume();
        onNowPlaying();
    }

    // ================================================================ sources

    private void addSources(Context ctx) {
        sources.add(new Source("Bluetooth", "bluetooth", "phone",
                new String[]{"com.imotor.btmusic"}, new String[]{"com.android.bluetooth", "com.imotor.btmusic"}));
        sources.add(new Source("Spotify", "music", "this screen",
                new String[]{"com.spotify.music"}, new String[]{"com.spotify.music"}));
        sources.add(new Source("YouTube", "clapperboard", "this screen",
                new String[]{"com.google.android.youtube", "com.google.android.apps.youtube.music"},
                new String[]{"com.google.android.youtube", "com.google.android.apps.youtube.music"}));
        sources.add(new Source("USB", "usb", "USB drive",
                new String[]{"com.imotor.music"}, new String[]{"com.imotor.music"}));
        PackageManager pm = ctx.getPackageManager();
        for (int i = sources.size() - 1; i >= 0; i--) {
            final Source s = sources.get(i);
            for (String p : s.packages) {
                if (pm.getLaunchIntentForPackage(p) != null) {
                    s.launch = p;
                    break;
                }
            }
            if (s.launch == null) {
                sources.remove(i);
            }
        }
        for (final Source s : sources) {
            TextView chip = text(ctx, 14, Fonts.inter(ctx.getAssets(), 600));
            chip.setText(s.name);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(16, 0, 16, 0);
            chip.setCompoundDrawablePadding(8);
            chip.setContentDescription("Open " + s.name);
            chip.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    Intent i = getContext().getPackageManager().getLaunchIntentForPackage(s.launch);
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        getContext().startActivity(i);
                    }
                }
            });
            s.chip = chip;
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 40);
            if (sourceGroup.getChildCount() > 0) {
                l.leftMargin = 4;
            }
            sourceGroup.addView(chip, l);
        }
    }

    private Source activeSource() {
        String pkg = nowPlaying.sourcePackage();
        for (Source s : sources) {
            for (String p : s.sessions) {
                if (p.equals(pkg)) {
                    return s;
                }
            }
        }
        return null;
    }

    private void openEqualiser() {
        Intent i = new Intent("com.imotor.settings.SOUND_SETTINGS");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(i);
        } catch (RuntimeException e) {
            Intent app = getContext().getPackageManager().getLaunchIntentForPackage("com.imotor.soundequalizer");
            if (app != null) {
                app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(app);
            }
        }
    }

    // ================================================================ volume

    private int maxVolume() {
        return Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    private void setVolume(int v) {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(maxVolume(), v)), 0);
        showVolume();
    }

    private void showVolume() {
        int v = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        volText.setText(v == 0 ? "Mute" : String.valueOf(v));
        volText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, v == 0 ? 22 : 28);
        volume.setValue(v / (float) maxVolume());
        mute.setContentDescription(v == 0 ? "Unmute" : "Mute");
        mute.setImageDrawable(Icons.get(getContext(), v == 0 ? "volume_x" : "volume_2",
                v == 0 ? theme.accent2() : theme.color(Palette.MUTED)));
    }

    // ================================================================ lifecycle

    public void onResume() {
        resumed = true;
        getContext().registerReceiver(volumeReceiver, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"));
        showVolume();
        updateLoop();
    }

    public void onPause() {
        resumed = false;
        try {
            getContext().unregisterReceiver(volumeReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        updateLoop();
    }

    public void release() {
        onPause();
        viz.stop();
    }

    /** Called after the RECORD_AUDIO prompt. */
    public void onAudioPermission() {
        updateLoop();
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
        if (on) {
            viz.start(); // capture only while the page is on screen
            vizHint.setVisibility(viz.hasPermission() ? GONE : VISIBLE);
        } else {
            viz.stop();
        }
        if (on && !looping) {
            looping = true;
            lastFrame = 0;
            Choreographer.getInstance().postFrameCallback(this);
        } else if (!on && looping) {
            looping = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    // ================================================================ frame loop

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!looping) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (lastFrame != 0 && now - lastFrame < FRAME_MS - 4) { // steady 30 fps, as on Drive
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        if (moving) { // sliding between pages: keep the cached layer, catch up when it settles
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        long dt = lastFrame == 0 ? FRAME_MS : Math.min(100, now - lastFrame);
        lastFrame = now;
        boolean playing = nowPlaying.isPlaying();
        int vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC);

        boolean sim = !viz.running() || fallback.update(playing, 0f, now);
        if (sim != showingSim) {
            showingSim = sim;
            Log.i(TAG, sim ? "viz=sim" : "viz=real");
        }
        if (!playing || vol == 0) {
            java.util.Arrays.fill(target, 0f);
        } else if (sim) {
            Spectrum.simulate(now / 1000.0, preset, 0.35f + 0.65f * vol / maxVolume(), target);
        } else {
            System.arraycopy(real, 0, target, 0, Spectrum.BARS);
        }
        for (int i = 0; i < Spectrum.BARS; i++) {
            levels[i] = Spectrum.smooth(levels[i], target[i]);
        }
        bars.setLevels(levels); // redraws only when something moved: idle once paused bars settle

        if (playing) {
            discAngle = (discAngle + dt * 360f / DISC_REV_MS) % 360f;
            disc.setRotation(discAngle);
        }
        if (now - lastSlow >= 500) {
            lastSlow = now;
            showProgress();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void showProgress() {
        long d = nowPlaying.durationMs();
        long p = nowPlaying.positionMs();
        seek.setValue(d > 0 ? p / (float) d : 0f);
        String ps = TripStats.clock(p);
        if (!ps.contentEquals(pos.getText())) {
            pos.setText(ps);
        }
        dur.setText(d > 0 ? TripStats.clock(d) : "--:--");
    }

    // ================================================================ phone remote

    /** The source's id for the phone: its name in lower case ("bluetooth", "spotify"…). */
    private static String sourceId(Source s) {
        return s.name.toLowerCase(java.util.Locale.ROOT);
    }

    /** The art last sent to the phone, by identity: a new picture (or none) bumps the revision. */
    private android.graphics.Bitmap remoteArt;
    private long remoteArtRev;

    /** The playing track for the phone, or null when nothing is playing. Main thread. */
    public RemoteSections.Track remoteTrack() {
        if (nowPlaying.title().isEmpty()) {
            return null;
        }
        Source src = activeSource();
        RemoteSections.Track t = new RemoteSections.Track();
        t.title = nowPlaying.title();
        t.artist = nowPlaying.artist();
        t.source = (src != null ? src.name : appName(nowPlaying.sourcePackage())) + " · "
                + (src != null ? src.device : "this screen");
        t.pkg = nowPlaying.sourcePackage();
        t.positionMs = nowPlaying.positionMs();
        t.positionAt = System.currentTimeMillis();
        t.durationMs = nowPlaying.durationMs();
        t.playing = nowPlaying.isPlaying();
        t.canSeek = nowPlaying.canSeek();
        android.graphics.Bitmap art = nowPlaying.art();
        if (art != remoteArt) {
            remoteArt = art;
            remoteArtRev++; // the phone fetches /api/art again (also when the art comes after the title)
        }
        t.artRev = remoteArtRev;
        // Apps offer shuffle and repeat as buttons without saying whether they're on: "toggle".
        t.shuffle = nowPlaying.customAction("shuffle") != null ? "toggle" : null;
        t.repeat = nowPlaying.customAction("repeat") != null ? "toggle" : null;
        String[] up = nowPlaying.upNext();
        if (up != null) {
            t.upNext.add(up[1].isEmpty() ? up[0] : up[0] + " · " + up[1]);
        }
        return t;
    }

    /** The installed sources as {id, name}, for the phone. */
    public List<JsonObj> remoteSources() {
        List<JsonObj> out = new ArrayList<>();
        for (Source s : sources) {
            out.add(RemoteSections.item(sourceId(s), s.name));
        }
        return out;
    }

    /** The playing source's id, or null. */
    public String remoteActiveSource() {
        Source s = activeSource();
        return s == null ? null : sourceId(s);
    }

    /** Opens a source's app, as tapping its chip does. False when there's no such source. */
    public boolean openSource(String id) {
        for (Source s : sources) {
            if (sourceId(s).equals(id)) {
                Intent i = getContext().getPackageManager().getLaunchIntentForPackage(s.launch);
                if (i == null) {
                    return false;
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i);
                return true;
            }
        }
        return false;
    }

    public void openEqualiserFromRemote() {
        openEqualiser();
    }

    /** Presses the app's own shuffle or repeat button. False when the app doesn't offer it. */
    public boolean remoteCustomAction(String word) {
        PlaybackState.CustomAction a = nowPlaying.customAction(word);
        if (a == null) {
            return false;
        }
        nowPlaying.sendCustomAction(a);
        return true;
    }

    // ================================================================ now playing

    /** Called by MainActivity whenever the media session changes. */
    public void onNowPlaying() {
        boolean has = !nowPlaying.title().isEmpty();
        Source src = activeSource();
        title.setText(has ? nowPlaying.title() : "Nothing playing");
        artist.setText(has ? nowPlaying.artist() : "Pick a source above, or play from your phone");
        if (has) {
            String name = src != null ? src.name : appName(nowPlaying.sourcePackage());
            String device = src != null ? src.device : "this screen";
            from.setText(android.text.Html.fromHtml("Playing from <b><font color='#" + hex(theme.accent()) + "'>"
                    + TextUtils.htmlEncode(name) + "</font></b> · " + TextUtils.htmlEncode(device), 0));
        } else {
            from.setText("Not playing");
        }
        play.setPlaying(nowPlaying.isPlaying());
        disc.setArt(nowPlaying.art());
        seek.setEnabled(nowPlaying.canSeek());
        shuffleAction = nowPlaying.customAction("shuffle");
        repeatAction = nowPlaying.customAction("repeat");
        shuffle.setVisibility(shuffleAction != null ? VISIBLE : INVISIBLE);
        repeat.setVisibility(repeatAction != null ? VISIBLE : INVISIBLE);
        actionLook(shuffle, shuffleAction, "shuffle");
        actionLook(repeat, repeatAction, "repeat");
        String[] up = nowPlaying.upNext();
        upNextCard.setVisibility(up != null ? VISIBLE : INVISIBLE);
        if (up != null) {
            upNextText.setText(up[1].isEmpty() ? up[0] : up[0] + " · " + up[1]);
        }
        paintSources(src);
        showProgress();
    }

    /** Shows the app's own icon for a custom action when it has one, else our line icon. */
    private void actionLook(ImageView v, PlaybackState.CustomAction a, String icon) {
        if (a == null) {
            return;
        }
        v.setContentDescription(a.getName());
        v.setImageDrawable(Icons.get(getContext(), icon, theme.color(Palette.MUTED)));
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = getContext().getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static String hex(int c) {
        return String.format("%06X", c & 0xFFFFFF);
    }

    // ================================================================ theme

    @Override
    public void onTheme(ThemeHost t) {
        int surface = t.color(Palette.SURFACE);
        int surface2 = t.color(Palette.SURFACE2);
        int line = t.color(Palette.LINE);
        int text = t.color(Palette.TEXT);
        int muted = t.color(Palette.MUTED);
        int accent = t.accent();
        int accent2 = t.accent2();

        heading.setTextColor(text);
        sourceGroup.setBackground(card(surface, line, 25));
        clock.setTextColor(muted);
        discCard.setBackground(card(surface, line, 28));
        disc.setColors(accent, accent2);
        from.setTextColor(muted);
        title.setTextColor(text);
        artist.setTextColor(muted);
        seek.setColors(line, accent, accent2, text);
        pos.setTextColor(muted);
        dur.setTextColor(muted);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(surface);
        ring.setStroke(1, line);
        prev.setBackground(ring);
        next.setBackground(ring.getConstantState().newDrawable().mutate());
        prev.setColors(text, 0);
        next.setColors(text, 0);
        play.setColors(t.color(Palette.ON_ACCENT), accent);
        volCard.setBackground(card(surface, line, 28));
        volLabel.setTextColor(muted);
        volText.setTextColor(text);
        volume.setColors(surface2, accent, accent2, text);
        bars.setColors(accent, accent2, line);
        vizHint.setTextColor(t.color(Palette.SOFT));
        vizHint.setBackground(card(t.color(Palette.CHIP), line, 18));
        vizStyleLabel.setTextColor(t.color(Palette.TEXT));
        vizStyleLabel.setBackground(card(t.color(Palette.CHIP), line, 18));
        soundLabel.setTextColor(muted);
        upNextCard.setBackground(card(surface, line, 18));
        upNextIcon.setBackground(round(surface2, 12));
        upNextIcon.setImageDrawable(Icons.get(getContext(), "list_music", accent));
        upNextLabel.setTextColor(muted);
        upNextText.setTextColor(text);
        paintChips();
        paintSources(activeSource());
        showVolume();
        onNowPlaying();
    }

    private void paintChips() {
        for (TextView c : presetChips) {
            chipLook(c, c.getText().toString().equals(preset));
        }
        chipLook(tune, false);
        tune.setCompoundDrawablesRelative(sized(Icons.get(getContext(), "sliders_vertical", theme.color(Palette.SOFT)), 16), null, null, null);
    }

    private void chipLook(TextView c, boolean on) {
        int accent = theme.accent();
        GradientDrawable d = card(on ? accent : theme.color(Palette.SURFACE), on ? accent : theme.color(Palette.LINE), 20);
        c.setBackground(d);
        c.setTextColor(on ? theme.color(Palette.ON_ACCENT) : theme.color(Palette.SOFT));
        c.setSelected(on);
    }

    private void paintSources(Source active) {
        for (Source s : sources) {
            boolean on = s == active;
            int fg = on ? theme.color(Palette.ON_ACCENT) : theme.color(Palette.SOFT);
            s.chip.setBackground(on ? round(theme.accent(), 20) : null);
            s.chip.setTextColor(fg);
            s.chip.setCompoundDrawablesRelative(sized(Icons.get(getContext(), s.icon, fg), 16), null, null, null);
            s.chip.setSelected(on);
        }
    }

    // ================================================================ view helpers

    private static ImageView iconButton(Context c, String desc) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(14, 14, 14, 14);
        v.setContentDescription(desc);
        v.setClickable(true);
        v.setFocusable(true);
        return v;
    }

    private static TextView chip(Context c, String s) {
        TextView t = text(c, 14, Fonts.inter(c.getAssets(), 600));
        t.setText(s);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(14, 0, 14, 0);
        t.setClickable(true);
        return t;
    }

    private static LinearLayout.LayoutParams gap(LinearLayout.LayoutParams p, int left) {
        p.leftMargin = left;
        return p;
    }
}
