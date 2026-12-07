package com.carscreen.launcher.data;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.provider.Settings;

/**
 * Wi-Fi and Bluetooth state for the connectivity card, refreshed from system broadcasts.
 * Wi-Fi can't be switched by apps on Android 10+, so tapping it opens the system Wi-Fi panel;
 * Bluetooth can still be toggled directly.
 */
public final class Connectivity {

    public interface Listener {
        void onConnectivity(Connectivity c);
    }

    private final Context ctx;
    private final Listener listener;
    private final WifiManager wifi;
    private final BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
    private boolean registered;

    public boolean wifiOn;
    public String wifiText = "";
    public boolean btOn;
    public String btText = "";

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            refresh();
        }
    };

    public Connectivity(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
        this.wifi = ctx.getApplicationContext().getSystemService(WifiManager.class);
    }

    public void start() {
        if (!registered) {
            IntentFilter f = new IntentFilter();
            f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            f.addAction(WifiManager.RSSI_CHANGED_ACTION);
            f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            f.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
            ctx.registerReceiver(receiver, f);
            registered = true;
        }
        refresh();
    }

    public void stop() {
        if (registered) {
            try {
                ctx.unregisterReceiver(receiver);
            } catch (IllegalArgumentException ignored) {
            }
            registered = false;
        }
    }

    /** Never throws: a missing permission or a vendor quirk shows "Unavailable" instead of crashing Home. */
    public void refresh() {
        try {
            read();
        } catch (RuntimeException e) {
            wifiText = wifiText.isEmpty() ? "Unavailable" : wifiText;
            btText = btText.isEmpty() ? "Unavailable" : btText;
        }
        listener.onConnectivity(this);
    }

    private void read() {
        wifiOn = wifi != null && wifi.isWifiEnabled();
        if (!wifiOn) {
            wifiText = "Off";
        } else {
            WifiInfo info = wifi.getConnectionInfo();
            String ssid = info == null ? null : info.getSSID();
            if (info == null || info.getNetworkId() == -1) {
                wifiText = "On · not connected";
            } else {
                if (ssid == null || ssid.contains("unknown ssid")) {
                    ssid = "Connected";
                } else {
                    ssid = ssid.replace("\"", "");
                }
                int level = WifiManager.calculateSignalLevel(info.getRssi(), 4);
                String[] words = {"weak", "fair", "good", "strong"};
                wifiText = ssid + " · " + words[Math.max(0, Math.min(3, level))];
            }
        }
        btOn = bt != null && bt.isEnabled();
        if (!btOn) {
            btText = "Off";
        } else {
            String name = connectedDevice();
            btText = name == null ? "On · no device" : name;
        }
    }

    /** First bonded device that is currently connected (isConnected is a hidden but allowed API). */
    private String connectedDevice() {
        try {
            for (BluetoothDevice d : bt.getBondedDevices()) {
                Object r = BluetoothDevice.class.getMethod("isConnected").invoke(d);
                if (Boolean.TRUE.equals(r)) {
                    return d.getName();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public void openWifi() {
        Intent i = new Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
        } catch (RuntimeException e) {
            try {
                ctx.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
            }
        }
    }

    @SuppressWarnings("deprecation")
    public void toggleBluetooth() {
        if (bt == null) {
            return;
        }
        try {
            if (bt.isEnabled()) {
                bt.disable();
            } else {
                bt.enable();
            }
        } catch (SecurityException ignored) {
        }
    }
}
