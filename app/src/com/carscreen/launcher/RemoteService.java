package com.carscreen.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import com.carscreen.launcher.core.HttpServer;
import com.carscreen.launcher.core.NetUtil;
import com.carscreen.launcher.core.RemoteApi;
import com.carscreen.launcher.core.StaticFiles;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Keeps the phone remote ("Car Remote") running while other apps are on screen: the web server, the
 * app it serves, pairing and signed commands. The state and the actions come from {@link RemoteHub}.
 */
public class RemoteService extends Service {
    static final int PORT = 8080;
    private static final String TAG = "CarRemote";
    private static final String CHANNEL = "remote";
    /** What the phone calls the car until there's a setting for it. */
    static final String CAR_NAME = "Car screen";

    private HttpServer server;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Phone remote", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, notification());
        logBluetoothLeSupport();
    }

    /** Feasibility probe for the parked Bluetooth remote: can this unit advertise as a BLE peripheral? */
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
                RemoteHub hub = RemoteHub.get(this);
                RemoteApi api = new RemoteApi(hub.events(), hub.phones(), hub.images, hub.commands, CAR_NAME,
                        versionName(), new StaticFiles(new StaticFiles.Assets() {
                            public byte[] read(String path) {
                                return readAsset(path);
                            }
                        }, true));
                api.setRefresher(hub.refresher);
                server = new HttpServer(PORT, api);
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
        String text = ip == null ? "Waiting for Wi-Fi" : "Open http://" + ip + ":" + PORT + " on your phone";
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Phone remote is on")
                .setContentText(text)
                .setOngoing(true)
                .build();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private byte[] readAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }
}
