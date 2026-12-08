package com.carscreen.launcher;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import com.carscreen.launcher.core.JsonObj;
import com.carscreen.launcher.core.NavIntent;
import com.carscreen.launcher.core.RemoteActions;
import com.carscreen.launcher.core.RemoteSections;
import com.carscreen.launcher.core.RemoteState;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.page.AppsPage;
import com.carscreen.launcher.page.DrivePage;
import com.carscreen.launcher.page.MediaPage;
import com.carscreen.launcher.ui.NeonPager;
import com.carscreen.launcher.ui.ThemeHost;

import java.util.Locale;

/**
 * The launcher's side of the phone remote: what the phone sees (the state) and what it can do (the
 * actions), each through the same pages and controls the screen's own buttons use. Main thread only.
 */
final class RemoteHost implements RemoteHub.Host, RemoteActions.Car {

    /** What only the activity knows or can do. */
    interface Activity {
        /** True while the launcher is in front. */
        boolean inFront();

        /** Keep now-playing (and the Drive page's GPS) going while a phone listens. */
        void listening(boolean on);

        void pairingCode(String code, long untilMs);

        void pairingClosed(boolean paired);
    }

    private static final String[] PAGES = {"drive", "media", "apps"};
    private static final String GOOGLE_MAPS = "com.google.android.apps.maps";

    private final Context ctx;
    private final Activity activity;
    private final NowPlaying nowPlaying;
    private final ThemeHost theme;
    private final SystemControls controls;
    private final NeonPager pager;
    private final DrivePage drive;
    private final MediaPage media;
    private final AppsPage appsPage;
    private final AppLauncher apps;
    private final AudioManager audio;
    /** The level before "mute", or -1 when the remote didn't mute. */
    private int unmuteTo = -1;
    private RemoteSections.Track lastTrack;

    RemoteHost(Context ctx, Activity activity, NowPlaying nowPlaying, ThemeHost theme, SystemControls controls,
               NeonPager pager, DrivePage drive, MediaPage media, AppsPage appsPage) {
        this.ctx = ctx;
        this.activity = activity;
        this.nowPlaying = nowPlaying;
        this.theme = theme;
        this.controls = controls;
        this.pager = pager;
        this.drive = drive;
        this.media = media;
        this.appsPage = appsPage;
        this.apps = AppLauncher.get(ctx);
        this.audio = ctx.getSystemService(AudioManager.class);
    }

    // ================================================================ RemoteHub.Host

    @Override
    public RemoteState buildState() {
        RemoteSections.Track t = media.remoteTrack();
        RemoteSections.keepSteady(t, lastTrack);
        lastTrack = t;
        int level = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (level > 0) {
            unmuteTo = -1; // turned up somewhere else: no longer muted
        }
        ThemePhase forced = theme.forced();
        String active = media.remoteActiveSource();
        return new RemoteState()
                .put(RemoteSections.NOW_PLAYING, t == null ? RemoteSections.nothingPlaying() : RemoteSections.nowPlaying(t))
                .put(RemoteSections.VOLUME, RemoteSections.volume(level,
                        audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), level == 0 && unmuteTo > 0))
                .put(RemoteSections.SCREEN, RemoteSections.screen(PAGES[Math.max(0, Math.min(2, pager.page()))],
                        forced == null ? "auto" : forced.name().toLowerCase(Locale.ROOT), theme.phase(),
                        controls.night(), controls.manualBrightness(), controls.screenOff()))
                .put(RemoteSections.DRIVE, RemoteSections.drive(drive.remoteDrive()))
                .put(RemoteSections.SOURCES, RemoteSections.sources(media.remoteSources(), active,
                        new java.util.ArrayList<JsonObj>(), null))
                .put(RemoteSections.APPS, appsPage.remoteApps());
    }

    @Override
    public Boolean run(String action, String arg) {
        return RemoteActions.run(this, action, arg);
    }

    @Override
    public Bitmap art() {
        return nowPlaying.title().isEmpty() ? null : nowPlaying.art();
    }

    @Override
    public void setListening(boolean listening) {
        activity.listening(listening);
    }

    @Override
    public void pairingCode(String code, long untilMs) {
        activity.pairingCode(code, untilMs);
    }

    @Override
    public void pairingClosed(boolean paired) {
        activity.pairingClosed(paired);
    }

    // ================================================================ RemoteActions.Car

    private boolean hasTrack() {
        return !nowPlaying.title().isEmpty();
    }

    @Override
    public boolean play() {
        if (!hasTrack()) {
            return false;
        }
        if (!nowPlaying.isPlaying()) {
            nowPlaying.playPause();
        }
        return true;
    }

    @Override
    public boolean pause() {
        if (!hasTrack()) {
            return false;
        }
        if (nowPlaying.isPlaying()) {
            nowPlaying.playPause();
        }
        return true;
    }

    @Override
    public boolean toggle() {
        if (!hasTrack()) {
            return false;
        }
        nowPlaying.playPause();
        return true;
    }

    @Override
    public boolean next() {
        if (!hasTrack()) {
            return false;
        }
        nowPlaying.next();
        return true;
    }

    @Override
    public boolean prev() {
        if (!hasTrack()) {
            return false;
        }
        nowPlaying.prev();
        return true;
    }

    @Override
    public boolean seek(long ms) {
        if (!hasTrack() || !nowPlaying.canSeek()) {
            return false;
        }
        long d = nowPlaying.durationMs();
        nowPlaying.seekTo(d > 0 ? Math.min(ms, d) : ms);
        return true;
    }

    @Override
    public boolean shuffle() {
        return media.remoteCustomAction("shuffle");
    }

    @Override
    public boolean repeat() {
        return media.remoteCustomAction("repeat");
    }

    @Override
    public boolean volume(int level) {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, level)), 0);
        unmuteTo = -1;
        return true;
    }

    @Override
    public boolean mute(boolean on) {
        int level = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (on) {
            if (level > 0) {
                unmuteTo = level;
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            }
            return true;
        }
        if (level == 0) {
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, unmuteTo > 0 ? unmuteTo : Math.max(1, max / 3), 0);
        }
        unmuteTo = -1;
        return true;
    }

    @Override
    public boolean source(String id) {
        return canStartApps() && media.openSource(id);
    }

    @Override
    public boolean equaliser() {
        if (!canStartApps()) {
            return false;
        }
        media.openEqualiserFromRemote();
        return true;
    }

    @Override
    public boolean page(String page) {
        for (int i = 0; i < PAGES.length; i++) {
            if (PAGES[i].equals(page)) {
                pager.setPage(i, true);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean theme(ThemePhase phase) {
        theme.force(phase);
        return true;
    }

    @Override
    public boolean night(boolean on) {
        controls.setNight(on);
        return true;
    }

    @Override
    public boolean brightness(Integer percent) {
        if (percent == null) {
            controls.clearBrightness();
        } else {
            controls.setBrightness(percent / 100f);
        }
        return true;
    }

    @Override
    public boolean screenOff(boolean off) {
        if (!off) {
            controls.wake();
            return true;
        }
        if (!activity.inFront()) {
            return false; // "Screen off" dims the launcher's own window, so it needs to be in front
        }
        controls.turnScreenOff();
        return true;
    }

    @Override
    public boolean launch(String key) {
        AppLauncher.App app = apps.findKey(key);
        if (app != null && canStartApps() && apps.openRadioTuned(app)) {
            return true;
        }
        Intent i = app == null ? null : apps.intentForKey(key, app);
        return i != null && canStartApps() && start(i);
    }

    @Override
    public boolean navigate(NavIntent.Target t) {
        if (!canStartApps()) {
            return false;
        }
        Intent google = new Intent(Intent.ACTION_VIEW, Uri.parse(t.uri)).setPackage(GOOGLE_MAPS);
        if (google.resolveActivity(ctx.getPackageManager()) != null && start(google)) {
            return true;
        }
        Intent any = new Intent(Intent.ACTION_VIEW, Uri.parse(t.geoUri));
        if (any.resolveActivity(ctx.getPackageManager()) != null && start(any)) {
            return true;
        }
        Toast.makeText(ctx, "No maps app on this screen", Toast.LENGTH_LONG).show();
        return false;
    }

    @Override
    public boolean home() {
        controls.wake();
        return canStartApps() && start(new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    /**
     * Android only lets an app in the background open other apps with "Display over other apps"
     * (the Apps page's "Let the remote open apps"); in front it always can.
     */
    private boolean canStartApps() {
        return activity.inFront() || Settings.canDrawOverlays(ctx);
    }

    private boolean start(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
