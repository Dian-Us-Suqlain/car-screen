package com.carscreen.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the iPhone remote server when the head unit boots. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            try {
                context.startForegroundService(new Intent(context, RemoteService.class));
            } catch (RuntimeException ignored) {
                // The launcher starts it again when the home screen opens.
            }
        }
    }
}
