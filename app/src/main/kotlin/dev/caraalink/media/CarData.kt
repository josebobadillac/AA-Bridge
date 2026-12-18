package dev.caraalink.media

import android.graphics.Bitmap
import android.media.session.MediaController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class MediaInfo(
    val app: String,
    val title: String,
    val artist: String,
    val album: String,
    val art: ImageBitmap?,
    val playing: Boolean,
    val durationMs: Long,
)

data class TurnInfo(val title: String, val text: String, val icon: ImageBitmap?)

data class NotifInfo(val app: String, val title: String, val text: String)

/**
 * What the phone knows that the car screen shows. Filled by [CarNotificationService] (needs the
 * user to grant notification access) and read by the Compose home screen. Nothing here leaves the phone.
 */
object CarData {
    /** True while the phone's notification access is granted to us and the service is connected. */
    var listenerOn by mutableStateOf(false)
    var media by mutableStateOf<MediaInfo?>(null)
    var turn by mutableStateOf<TurnInfo?>(null)
    var notifs by mutableStateOf<List<NotifInfo>>(emptyList())

    @Volatile var controller: MediaController? = null

    fun positionMs(): Long {
        val st = controller?.playbackState ?: return 0L
        val base = st.position.coerceAtLeast(0L)
        if (st.state != android.media.session.PlaybackState.STATE_PLAYING) return base
        val elapsed = android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime
        return base + (elapsed * st.playbackSpeed).toLong()
    }

    fun previous() { controller?.transportControls?.skipToPrevious() }
    fun next() { controller?.transportControls?.skipToNext() }
    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    /** Scales a bitmap down so a big album cover never costs much memory. */
    fun small(bmp: Bitmap?, max: Int = 480): ImageBitmap? {
        bmp ?: return null
        val r = max.toFloat() / maxOf(bmp.width, bmp.height)
        val out = if (r < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * r).toInt().coerceAtLeast(1), (bmp.height * r).toInt().coerceAtLeast(1), true) else bmp
        return out.asImageBitmap()
    }
}
