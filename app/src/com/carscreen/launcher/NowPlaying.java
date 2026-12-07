package com.carscreen.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;

import com.carscreen.launcher.core.NowPlayingFormat;

import java.util.List;

/**
 * Watches whatever app is currently playing audio (BT Music, Spotify, YouTube, ...) and exposes
 * its title/artist, art and play state, plus transport controls. Needs notification access.
 */
public final class NowPlaying {

    public interface Listener {
        void onNowPlaying(String line, boolean playing, Bitmap art, boolean available);
    }

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ComponentName component;
    private MediaSessionManager manager;
    private MediaController controller;
    // Details of the active session for the new pages (the old screen only uses the one-line text).
    private String title = "";
    private String artist = "";
    private String sourcePackage = "";
    private boolean playing;
    private long durationMs;
    private long positionMs;
    private long positionAt;
    private float playbackSpeed;
    private Bitmap art;
    private long actions;

    private final MediaController.Callback controllerCb = new MediaController.Callback() {
        public void onMetadataChanged(MediaMetadata metadata) {
            publish();
        }

        public void onPlaybackStateChanged(PlaybackState state) {
            publish();
        }

        public void onQueueChanged(List<android.media.session.MediaSession.QueueItem> queue) {
            publish(); // keeps "up next" current
        }

        public void onSessionDestroyed() {
            bindToActive();
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsCb =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    bindToActive();
                }
            };

    NowPlaying(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
        this.component = new ComponentName(ctx, NotificationListener.class);
    }

    public boolean hasAccess() {
        String flat = android.provider.Settings.Secure.getString(
                ctx.getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(ctx.getPackageName());
    }

    /** Begin watching. Safe to call from onResume; returns false if access isn't granted yet. */
    boolean start() {
        if (!hasAccess()) {
            listener.onNowPlaying(NowPlayingFormat.NOTHING, false, null, false);
            return false;
        }
        try {
            manager = ctx.getSystemService(MediaSessionManager.class);
            manager.addOnActiveSessionsChangedListener(sessionsCb, component, main);
            bindToActive();
            return true;
        } catch (SecurityException e) {
            listener.onNowPlaying(NowPlayingFormat.NOTHING, false, null, false);
            return false;
        }
    }

    public void stop() {
        if (manager != null) {
            try {
                manager.removeOnActiveSessionsChangedListener(sessionsCb);
            } catch (RuntimeException ignored) {
            }
        }
        detach();
        manager = null;
    }

    public void playPause() {
        if (controller == null) {
            return;
        }
        PlaybackState s = controller.getPlaybackState();
        if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
            controller.getTransportControls().pause();
        } else {
            controller.getTransportControls().play();
        }
    }

    public void next() {
        if (controller != null) {
            controller.getTransportControls().skipToNext();
        }
    }

    public void prev() {
        if (controller != null) {
            controller.getTransportControls().skipToPrevious();
        }
    }

    private void bindToActive() {
        if (manager == null) {
            return;
        }
        MediaController best = null;
        try {
            for (MediaController c : manager.getActiveSessions(component)) {
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
                    best = c;
                    break;
                }
                if (best == null) {
                    best = c;
                }
            }
        } catch (SecurityException e) {
            return;
        }
        if (best != controller) {
            detach();
            controller = best;
            if (controller != null) {
                controller.registerCallback(controllerCb, main);
            }
        }
        publish();
    }

    private void detach() {
        if (controller != null) {
            try {
                controller.unregisterCallback(controllerCb);
            } catch (RuntimeException ignored) {
            }
            controller = null;
        }
    }

    /** Album art of the current item, or null. */
    public Bitmap art() {
        return art;
    }

    public boolean canSeek() {
        return controller != null && (actions & PlaybackState.ACTION_SEEK_TO) != 0;
    }

    public void seekTo(long ms) {
        if (canSeek()) {
            controller.getTransportControls().seekTo(Math.max(0, ms));
            positionMs = Math.max(0, ms);
            positionAt = android.os.SystemClock.elapsedRealtime();
        }
    }

    /**
     * A custom action the app publishes whose id or name mentions `word` (e.g. "shuffle",
     * "repeat"); the framework MediaController has no shuffle/repeat API, but apps such as
     * Spotify publish them as custom actions. Null if the app has none.
     */
    public PlaybackState.CustomAction customAction(String word) {
        if (controller == null || controller.getPlaybackState() == null) {
            return null;
        }
        for (PlaybackState.CustomAction a : controller.getPlaybackState().getCustomActions()) {
            String id = a.getAction() == null ? "" : a.getAction().toLowerCase(java.util.Locale.ROOT);
            String name = a.getName() == null ? "" : a.getName().toString().toLowerCase(java.util.Locale.ROOT);
            if (id.contains(word) || name.contains(word)) {
                return a;
            }
        }
        return null;
    }

    public void sendCustomAction(PlaybackState.CustomAction a) {
        if (controller != null && a != null) {
            controller.getTransportControls().sendCustomAction(a, a.getExtras());
        }
    }

    /** The queue item after the playing one: {title, subtitle}, or null if the app shares no queue. */
    public String[] upNext() {
        if (controller == null) {
            return null;
        }
        List<android.media.session.MediaSession.QueueItem> q = controller.getQueue();
        PlaybackState st = controller.getPlaybackState();
        if (q == null || q.isEmpty() || st == null) {
            return null;
        }
        long active = st.getActiveQueueItemId();
        for (int i = 0; i + 1 < q.size(); i++) {
            if (q.get(i).getQueueId() == active) {
                android.media.MediaDescription d = q.get(i + 1).getDescription();
                String t = d.getTitle() == null ? "" : d.getTitle().toString();
                String sub = d.getSubtitle() == null ? "" : d.getSubtitle().toString();
                return t.isEmpty() ? null : new String[]{t, sub};
            }
        }
        return null;
    }

    public String title() {
        return title;
    }

    public String artist() {
        return artist;
    }

    /** Package of the app that owns the session (e.g. com.spotify.music), "" if none. */
    public String sourcePackage() {
        return sourcePackage;
    }

    public boolean isPlaying() {
        return playing;
    }

    /** 0 when the source doesn't report a length. */
    public long durationMs() {
        return durationMs;
    }

    /** Current position, extrapolated from the last report while playing. */
    public long positionMs() {
        long p = positionMs;
        if (playing && positionAt > 0) {
            p += (long) ((android.os.SystemClock.elapsedRealtime() - positionAt) * playbackSpeed);
        }
        if (durationMs > 0) {
            p = Math.min(p, durationMs);
        }
        return Math.max(0, p);
    }

    private void publish() {
        title = "";
        artist = "";
        sourcePackage = "";
        playing = false;
        durationMs = 0;
        positionMs = 0;
        positionAt = 0;
        art = null;
        actions = 0;
        if (controller == null) {
            listener.onNowPlaying(NowPlayingFormat.NOTHING, false, null, true);
            return;
        }
        MediaMetadata md = controller.getMetadata();
        String title = null;
        String artist = null;
        Bitmap art = null;
        if (md != null) {
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null) {
                artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            }
            art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) {
                art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            }
        }
        PlaybackState s = controller.getPlaybackState();
        playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        actions = s == null ? 0 : s.getActions();
        this.art = art;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        sourcePackage = controller.getPackageName() == null ? "" : controller.getPackageName();
        if (md != null) {
            durationMs = Math.max(0, md.getLong(MediaMetadata.METADATA_KEY_DURATION));
        }
        if (s != null) {
            positionMs = s.getPosition();
            positionAt = s.getLastPositionUpdateTime();
            playbackSpeed = s.getPlaybackSpeed() == 0 ? 1f : s.getPlaybackSpeed();
        }
        listener.onNowPlaying(NowPlayingFormat.line(title, artist), playing, art, true);
    }
}
