package dev.caraalink.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Reads what is playing, the next navigation turn and pending notifications so the car home screen
 * can show them. It only keeps the latest values in memory ([CarData]); it never stores or sends them.
 * Needs "Notification access" granted to the app in the phone's settings.
 */
class CarNotificationService : NotificationListenerService() {

    private var sessions: MediaSessionManager? = null
    private var current: MediaController? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }
    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshMedia()
        override fun onSessionDestroyed() { current = null; CarData.controller = null; CarData.media = null }
    }

    override fun onListenerConnected() {
        CarData.listenerOn = true
        val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        sessions = mgr
        val me = ComponentName(this, CarNotificationService::class.java)
        runCatching {
            mgr.addOnActiveSessionsChangedListener(sessionsListener, me)
            pick(mgr.getActiveSessions(me))
        }
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        CarData.listenerOn = false
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsListener) }
        current?.unregisterCallback(controllerCallback)
        current = null
        CarData.controller = null
        CarData.media = null
        CarData.turn = null
        CarData.notifs = emptyList()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refreshNotifications()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refreshNotifications()

    private fun pick(list: List<MediaController>) {
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        if (best?.sessionToken == current?.sessionToken) { refreshMedia(); return }
        current?.unregisterCallback(controllerCallback)
        current = best
        CarData.controller = best
        best?.registerCallback(controllerCallback)
        refreshMedia()
    }

    private fun refreshMedia() {
        val c = current
        val md = c?.metadata
        if (c == null || md == null) { CarData.media = null; return }
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return
        val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
        CarData.media = MediaInfo(
            app = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(c.packageName, 0)).toString() }.getOrDefault(""),
            title = title,
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
            album = md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "",
            art = CarData.small(art),
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
        )
    }

    private fun refreshNotifications() {
        val all = runCatching { activeNotifications }.getOrNull() ?: return
        var turn: TurnInfo? = null
        val list = ArrayList<NotifInfo>()
        for (sbn in all) {
            val n = sbn.notification
            val x = n.extras
            val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            if (isNavigation(sbn)) {
                if (turn == null) turn = TurnInfo(title, text, iconBitmap(n))
                continue
            }
            // Skip our own, music players, group summaries and ongoing system chatter.
            if (sbn.packageName == packageName) continue
            if (n.category == Notification.CATEGORY_TRANSPORT || x.getParcelable<android.os.Parcelable>(Notification.EXTRA_MEDIA_SESSION) != null) continue
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (sbn.isOngoing || (title.isEmpty() && text.isEmpty())) continue
            // Android 11 hides other apps from us; the notification carries its own app info.
            val info = x.getParcelable<android.content.pm.ApplicationInfo>("android.appInfo")
            val app = runCatching { packageManager.getApplicationLabel(info ?: packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault("")
            list.add(NotifInfo(app, title, text))
        }
        CarData.turn = turn
        CarData.notifs = list.reversed()
    }

    private fun isNavigation(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName
        val n = sbn.notification
        return n.category == Notification.CATEGORY_NAVIGATION ||
            ((pkg == "com.google.android.apps.maps" || pkg == "com.waze") && sbn.isOngoing)
    }

    private fun iconBitmap(n: Notification) = runCatching {
        val d: Drawable? = n.getLargeIcon()?.loadDrawable(this) ?: n.smallIcon?.loadDrawable(this)
        d ?: return@runCatching null
        val w = d.intrinsicWidth.coerceAtLeast(1).coerceAtMost(256)
        val h = d.intrinsicHeight.coerceAtLeast(1).coerceAtMost(256)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, w, h)
        d.draw(Canvas(bmp))
        CarData.small(bmp, 256)
    }.getOrNull()
}
