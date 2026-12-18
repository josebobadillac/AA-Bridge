package dev.caraalink.video

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The car's own start screen (stage 1 of docs/superpowers/specs/2026-12-17-pantalla-inicio-design.md),
 * drawn with Jetpack Compose on our private virtual display. A Presentation has no Activity to own a
 * lifecycle, so [HostOwner] provides the lifecycle and saved-state owners Compose looks for.
 *
 * Real today: clock, date, battery, GPS speed, the Android Auto button, the theme switch.
 * Cards marked "ejemplo" show sample values until their data source is built.
 */
class CarHomePresentation(
    context: Context,
    display: Display,
    private val onOpenAa: () -> Unit,
) : Presentation(context, display) {

    private class HostOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
        init { controller.performRestore(null) }
        fun event(e: Lifecycle.Event) = registry.handleLifecycleEvent(e)
    }

    private val owner = HostOwner()
    private val ui = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences("car_home", Context.MODE_PRIVATE)

    private var homeState by mutableStateOf(HomeUiState())
    private var theme by mutableStateOf(HomeTheme.AURORA)
    private var screen by mutableStateOf(HomeScreen.DRIVE)
    private var speedKmh: Float? = null
    private var locationManager: LocationManager? = null

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            speedKmh = if (l.hasSpeed()) l.speed * 3.6f else null
            onSpeed()
        }
        @Deprecated("Deprecated in Java") override fun onStatusChanged(p: String?, st: Int, e: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    private val tick = object : Runnable {
        override fun run() {
            refreshInfo()
            ui.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = runCatching { HomeScreen.valueOf(prefs.getString("screen", null) ?: "") }.getOrDefault(HomeScreen.DRIVE)
        theme = runCatching { HomeTheme.valueOf(prefs.getString("theme", null) ?: "") }.getOrDefault(HomeTheme.AURORA)
        val m = DisplayMetrics()
        display.getRealMetrics(m)
        val scale = m.heightPixels / 720f
        val designW = m.widthPixels / scale

        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                CarHomeScreen(
                    state = homeState,
                    screen = screen,
                    theme = theme,
                    designW = designW,
                    scale = scale,
                    onOpenAa = onOpenAa,
                    onSelectScreen = {
                        screen = it
                        prefs.edit().putString("screen", it.name).apply()
                    },
                    onToggleTheme = {
                        theme = theme.next()
                        prefs.edit().putString("theme", theme.name).apply()
                    },
                )
            }
        }
        setContentView(view)
        val decor = window!!.decorView
        decor.setViewTreeLifecycleOwner(owner)
        decor.setViewTreeSavedStateRegistryOwner(owner)
        owner.event(Lifecycle.Event.ON_CREATE)
        refreshInfo()
    }

    private fun onSpeed() {
        homeState = homeState.copy(speedKmh = speedKmh?.toInt())
    }

    private fun refreshInfo() {
        val now = Date()
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val charging = (b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1).let {
            it == BatteryManager.BATTERY_STATUS_CHARGING || it == BatteryManager.BATTERY_STATUS_FULL
        }
        homeState = homeState.copy(
            time = SimpleDateFormat("H:mm", Locale.getDefault()).format(now),
            date = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now),
            battery = if (level >= 0) "${if (charging) "⚡" else "▮"} ${level * 100 / scale}%" else "",
        )
    }

    @SuppressLint("MissingPermission")
    override fun onStart() {
        super.onStart()
        owner.event(Lifecycle.Event.ON_START)
        owner.event(Lifecycle.Event.ON_RESUME)
        ui.post(tick)
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            // No location permission yet: the speed stays "--" and the screen stays in driving mode.
        } catch (_: IllegalArgumentException) {
            // No GPS provider (emulator or tablet).
        }
    }

    override fun onStop() {
        ui.removeCallbacks(tick)
        locationManager?.removeUpdates(locationListener)
        owner.event(Lifecycle.Event.ON_PAUSE)
        owner.event(Lifecycle.Event.ON_STOP)
        owner.event(Lifecycle.Event.ON_DESTROY)
        super.onStop()
    }

}
