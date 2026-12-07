package com.carscreen.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;

import com.carscreen.launcher.core.HttpServer;
import com.carscreen.launcher.core.NetUtil;
import com.carscreen.launcher.core.Router;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Keeps the iPhone remote's web server running while other apps are on screen. */
public class RemoteService extends Service implements Router.Actions {
    static final int PORT = 8080;
    private static final String TAG = "CarRemote";
    private static final String CHANNEL = "remote";

    private HttpServer server;
    private Handler main;

    @Override
    public void onCreate() {
        super.onCreate();
        main = new Handler(Looper.getMainLooper());
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "iPhone remote", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, notification());
        logBluetoothLeSupport();
    }

    /** Feasibility probe: can this unit's Bluetooth chip advertise as a BLE peripheral for an iPhone app? */
    private void logBluetoothLeSupport() {
        try {
            android.bluetooth.BluetoothAdapter adapter =
                    getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
            if (adapter == null) {
                Log.i(TAG, "BLE probe: no Bluetooth adapter");
                return;
            }
            Log.i(TAG, "BLE probe: enabled=" + adapter.isEnabled()
                    + " multiAdvertisement=" + adapter.isMultipleAdvertisementSupported()
                    + " advertiser=" + (adapter.getBluetoothLeAdvertiser() != null)
                    + " extendedAdv=" + adapter.isLeExtendedAdvertisingSupported()
                    + " maxAdvLen=" + adapter.getLeMaximumAdvertisingDataLength());
        } catch (RuntimeException e) {
            Log.i(TAG, "BLE probe failed: " + e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (server == null) {
            try {
                server = new HttpServer(PORT, this, readAsset("remote.html"));
                server.start();
                Log.i(TAG, "remote listening on " + NetUtil.localIpv4() + ":" + PORT);
            } catch (IOException e) {
                Log.e(TAG, "could not start remote server", e);
                server = null;
            }
            getSystemService(NotificationManager.class).notify(1, notification());
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (server != null) {
            server.stop();
            server = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification notification() {
        String ip = NetUtil.localIpv4();
        String text = ip == null ? "Waiting for Wi-Fi" : "Open http://" + ip + ":" + PORT + " on your iPhone";
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("iPhone remote is on")
                .setContentText(text)
                .setOngoing(true)
                .build();
    }

    private String readAsset(String name) throws IOException {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    // ---- Router.Actions (called on server threads) ----

    @Override
    public boolean launch(String target) {
        AppLauncher apps = AppLauncher.get(this);
        apps.refreshIfStale(60_000);
        final Intent i = apps.intentFor(target);
        if (i == null) {
            return false;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return onMain(new Runnable() {
            public void run() {
                startActivity(i);
            }
        });
    }

    @Override
    public boolean mediaKey(String key) {
        int code;
        switch (key) {
            case "next": code = KeyEvent.KEYCODE_MEDIA_NEXT; break;
            case "prev": code = KeyEvent.KEYCODE_MEDIA_PREVIOUS; break;
            default: code = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE; break;
        }
        AudioManager am = getSystemService(AudioManager.class);
        long now = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        return true;
    }

    @Override
    public boolean volume(String direction) {
        AudioManager am = getSystemService(AudioManager.class);
        int dir = "up".equals(direction) ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
        return true;
    }

    @Override
    public String statusJson() {
        String version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            version = "?";
        }
        return "{\"ok\":true,\"version\":" + Router.jsonString(version)
                + ",\"overlay\":" + Settings.canDrawOverlays(this)
                + ",\"ip\":" + Router.jsonString(NetUtil.localIpv4()) + "}";
    }

    /** Runs on the main thread and waits briefly for it; Android starts activities from there. */
    private boolean onMain(final Runnable r) {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean ok = new AtomicBoolean(false);
        main.post(new Runnable() {
            public void run() {
                try {
                    r.run();
                    ok.set(true);
                } catch (RuntimeException e) {
                    Log.w(TAG, "remote action failed", e);
                } finally {
                    done.countDown();
                }
            }
        });
        try {
            done.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return ok.get();
    }
}
