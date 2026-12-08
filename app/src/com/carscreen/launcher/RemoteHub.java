package com.carscreen.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.carscreen.launcher.core.EventHub;
import com.carscreen.launcher.core.PhoneRegistry;
import com.carscreen.launcher.core.RemoteActions;
import com.carscreen.launcher.core.RemoteApi;
import com.carscreen.launcher.core.RemoteState;

import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The phone remote's link between the web server (RemoteService, its own threads) and the launcher
 * (MainActivity, the main thread). Process-wide: the server keeps running with another app in front.
 *
 * <p>While a phone listens on the event stream, the state is built on the main thread four times a
 * second and published; {@link EventHub} sends only what changed. With no phone listening nothing is
 * built. Commands are run on the main thread by the {@link Host}; with no launcher they're refused.
 */
public final class RemoteHub {

    /** The launcher's side, implemented by MainActivity. All calls are on the main thread. */
    public interface Host {
        RemoteState buildState();

        /** True when done, false when the car can't right now, null for an unknown action. */
        Boolean run(String action, String arg);

        /** The current album art, or null. */
        Bitmap art();

        /** A phone started or stopped listening (keep now-playing and GPS going while one does). */
        void setListening(boolean listening);

        void pairingCode(String code, long untilMs);

        void pairingClosed(boolean paired);
    }

    private static final String TAG = "CarRemote";
    private static final long FAST_MS = 250;
    private static final long IDLE_MS = 1000;
    private static RemoteHub instance;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final EventHub events = new EventHub();
    private final PhoneRegistry phones;
    private final Map<String, byte[]> icons = new ConcurrentHashMap<>();
    private Host host;
    private boolean listening;

    public static synchronized RemoteHub get(Context ctx) {
        if (instance == null) {
            instance = new RemoteHub(ctx.getApplicationContext());
        }
        return instance;
    }

    private RemoteHub(Context ctx) {
        app = ctx;
        final SharedPreferences prefs = ctx.getSharedPreferences("remote", Context.MODE_PRIVATE);
        String screenId = prefs.getString("screenId", null);
        if (screenId == null) {
            byte[] b = new byte[12];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder("screen-");
            for (byte x : b) {
                s.append(String.format("%02x", x & 0xFF));
            }
            screenId = s.toString();
            prefs.edit().putString("screenId", screenId).apply();
        }
        phones = new PhoneRegistry(screenId, new PhoneRegistry.Store() {
            public String read() {
                return prefs.getString("phones", null);
            }

            public void write(String data) {
                // apply(): written in the background, so a slider's commands don't each wait for the
                // flash. A crash in that moment could only make the last counters valid once more.
                prefs.edit().putString("phones", data).apply();
            }
        });
        phones.setListener(new PhoneRegistry.Listener() {
            public void codeShown(final String code, final long until) {
                main.post(new Runnable() {
                    public void run() {
                        if (host != null) {
                            host.pairingCode(code, until);
                        }
                    }
                });
            }

            public void codeClosed(final boolean paired) {
                main.post(new Runnable() {
                    public void run() {
                        if (host != null) {
                            host.pairingClosed(paired);
                        }
                    }
                });
            }
        });
        main.post(tick);
    }

    public EventHub events() {
        return events;
    }

    public PhoneRegistry phones() {
        return phones;
    }

    /** MainActivity attaches itself in onCreate and detaches in onDestroy. Main thread. */
    public void setHost(Host h) {
        if (host != null && h == null && listening) {
            host.setListening(false);
        }
        host = h;
        listening = false;
    }

    /** Publishes now (main thread), e.g. right after a command, so the phone sees it at once. */
    public void publishNow() {
        if (host != null) {
            try {
                events.publish(host.buildState());
            } catch (RuntimeException e) {
                Log.w(TAG, "remote state failed", e);
            }
        }
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            boolean now = events.streams() > 0;
            if (host != null && now != listening) {
                listening = now;
                host.setListening(now);
            }
            if (now) {
                publishNow();
            }
            main.postDelayed(this, now ? FAST_MS : IDLE_MS);
        }
    };

    // ---- for the server threads ----

    /** Brings the state up to date before /api/state answers (no phone may be streaming yet). */
    public final Runnable refresher = new Runnable() {
        public void run() {
            onMain(new Runnable() {
                public void run() {
                    publishNow();
                }
            });
        }
    };

    public final RemoteApi.Commands commands = new RemoteApi.Commands() {
        public Boolean run(String phoneId, final String action, final String arg) {
            final AtomicReference<Boolean> result = new AtomicReference<>(Boolean.FALSE);
            boolean ran = onMain(new Runnable() {
                public void run() {
                    if (host == null) {
                        result.set(RemoteActions.isKnown(action) ? Boolean.FALSE : null);
                        return;
                    }
                    result.set(host.run(action, arg));
                    publishNow();
                }
            });
            return ran ? result.get() : Boolean.FALSE;
        }
    };

    public final RemoteApi.Images images = new RemoteApi.Images() {
        public byte[] art() {
            final AtomicReference<Bitmap> bmp = new AtomicReference<>();
            onMain(new Runnable() {
                public void run() {
                    if (host != null) {
                        bmp.set(host.art());
                    }
                }
            });
            Bitmap b = bmp.get();
            if (b == null || b.isRecycled()) {
                return null;
            }
            try {
                Bitmap small = scaled(b, 300);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                small.compress(Bitmap.CompressFormat.JPEG, 85, out);
                return out.toByteArray();
            } catch (RuntimeException e) {
                return null; // the art was swapped (and recycled) while we read it; the phone retries
            }
        }

        public byte[] icon(String id) {
            byte[] cached = icons.get(id);
            if (cached != null) {
                return cached;
            }
            byte[] png = renderIcon(id); // not cached when missing: the app list may still be loading
            if (png != null) {
                icons.put(id, png);
            }
            return png;
        }
    };

    private byte[] renderIcon(String id) {
        AppLauncher apps = AppLauncher.get(app);
        AppLauncher.App a = apps.findKey(id);
        Drawable d = a == null ? null : apps.icon(a);
        if (d == null) {
            return null;
        }
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, size, size);
        d.draw(c);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        bmp.recycle();
        return out.toByteArray();
    }

    private static Bitmap scaled(Bitmap b, int max) {
        int w = b.getWidth();
        int h = b.getHeight();
        if (w <= max && h <= max) {
            return b;
        }
        float k = max / (float) Math.max(w, h);
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
    }

    /**
     * Runs on the main thread and waits up to 3 s for it. False when the main thread was too busy:
     * the queued work is then withdrawn, so "not done" really means not done (a skip reported as
     * failed must not happen a moment later). Work that already started is waited for.
     */
    private boolean onMain(final Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
            return true;
        }
        final java.util.concurrent.atomic.AtomicInteger state = new java.util.concurrent.atomic.AtomicInteger(); // 0 queued, 1 started, 2 withdrawn
        final CountDownLatch done = new CountDownLatch(1);
        Runnable job = new Runnable() {
            public void run() {
                if (!state.compareAndSet(0, 1)) {
                    return;
                }
                try {
                    r.run();
                } catch (RuntimeException e) {
                    Log.w(TAG, "remote action failed", e);
                } finally {
                    done.countDown();
                }
            }
        };
        main.post(job);
        try {
            if (done.await(3, TimeUnit.SECONDS)) {
                return true;
            }
            if (state.compareAndSet(0, 2)) {
                main.removeCallbacks(job);
                return false;
            }
            return done.await(10, TimeUnit.SECONDS); // it started just now: let it finish
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            state.compareAndSet(0, 2);
            return false;
        }
    }
}
