package com.carscreen.launcher;

import android.service.notification.NotificationListenerService;

/**
 * Required only so the system will grant notification access, which is what unlocks
 * MediaSessionManager.getActiveSessions() for the now-playing card. It does nothing itself.
 */
public class NotificationListener extends NotificationListenerService {
}
