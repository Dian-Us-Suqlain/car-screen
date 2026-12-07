package com.carscreen.launcher.data;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.audiofx.Visualizer;
import android.util.Log;

/**
 * Real-audio spectrum from Android's Visualizer on the output mix (session 0). Bluetooth audio on
 * this unit goes through Android's mixer, so the bars can follow the actual song. Needs
 * RECORD_AUDIO (asked once, from the Media page). Started only while the Media page is on screen.
 * Any failure (no permission, a ROM that refuses session 0) just leaves it unavailable, and the
 * page shows the simulated bars instead.
 */
public final class AudioViz {

    public interface Listener {
        /** Raw FFT bytes, on the main thread. The array is reused: copy what you keep. */
        void onFft(byte[] fft);
    }

    private static final String TAG = "CarScreen";
    private final Context ctx;
    private final Listener listener;
    private Visualizer viz;
    private boolean failed;

    public AudioViz(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
    }

    public boolean hasPermission() {
        return ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    /** True if capturing. False (and the simulation should be used) otherwise. */
    public boolean start() {
        if (viz != null) {
            return true;
        }
        if (failed || !hasPermission()) {
            return false;
        }
        try {
            Visualizer v = new Visualizer(0);
            v.setEnabled(false);
            int[] range = Visualizer.getCaptureSizeRange();
            v.setCaptureSize(Math.max(range[0], Math.min(range[1], 1024))); // ~43 Hz per bin
            v.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                public void onWaveFormDataCapture(Visualizer vis, byte[] wave, int rate) {
                }

                public void onFftDataCapture(Visualizer vis, byte[] fft, int rate) {
                    listener.onFft(fft);
                }
            }, Visualizer.getMaxCaptureRate(), false, true);
            v.setEnabled(true);
            viz = v;
            Log.i(TAG, "viz=capture started (size " + v.getCaptureSize() + ", " + Visualizer.getMaxCaptureRate() / 1000 + " Hz)");
            return true;
        } catch (RuntimeException e) {
            // UnsupportedOperationException / IllegalStateException / SecurityException from the ROM.
            failed = true;
            Log.w(TAG, "viz=unavailable: " + e);
            stop();
            return false;
        }
    }

    public void stop() {
        if (viz != null) {
            try {
                viz.setEnabled(false);
                viz.release();
            } catch (RuntimeException ignored) {
            }
            viz = null;
        }
    }

    public boolean running() {
        return viz != null;
    }
}
