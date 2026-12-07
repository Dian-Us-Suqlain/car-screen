package com.carscreen.launcher.core;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.Enumeration;

/** Finds the head unit's own Wi-Fi address so the screen can show the remote's URL. */
public final class NetUtil {
    private NetUtil() {
    }

    /** First private IPv4 address, preferring Wi-Fi (wlan*); null when offline. */
    public static String localIpv4() {
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            if (all == null) {
                return null;
            }
            String fallback = null;
            for (NetworkInterface ni : Collections.list(all)) {
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        String ip = a.getHostAddress();
                        if (ni.getName().startsWith("wlan")) {
                            return ip;
                        }
                        if (fallback == null) {
                            fallback = ip;
                        }
                    }
                }
            }
            return fallback;
        } catch (SocketException e) {
            return null;
        }
    }
}
