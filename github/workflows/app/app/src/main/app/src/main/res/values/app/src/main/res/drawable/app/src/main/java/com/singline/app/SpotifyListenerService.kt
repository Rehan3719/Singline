package com.singline.app

import android.service.notification.NotificationListenerService

/**
 * Required by Android so MediaSessionManager.getActiveSessions()
 * can read Spotify's active playback metadata and position.
 */
class SpotifyListenerService : NotificationListenerService()
