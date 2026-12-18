package dev.caraalink.video

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.media.CarData
import dev.caraalink.media.MediaInfo
import kotlin.math.max

/** What the clock, battery and GPS give the home screen; music, turn and notifications come from [CarData]. */
data class HomeUiState(
    val time: String = "",
    val date: String = "",
    val battery: String = "",
    val speedKmh: Int? = null,
)

/** The screens the driver picks between. Nothing switches by itself. */
enum class HomeScreen(val label: String) { DRIVE("Conducir"), MUSIC("Música"), APPS("Apps") }

enum class HomeTheme(val label: String) {
    AURORA("Aurora"), HUD("HUD");

    fun next() = values()[(ordinal + 1) % values().size]
}

private class Pal(
    val bgTop: Color, val bgBottom: Color,
    val text: Color, val muted: Color,
    val accent: Color, val accent2: Color,
    val card: Color, val cardBorder: Color, val radius: Int,
    val btnText: Color, val mono: Boolean,
    val music: Color,
)

private val AuroraPal = Pal(
    bgTop = Color(0xFF050B18), bgBottom = Color(0xFF0A1428),
    text = Color(0xFFEAF6FF), muted = Color(0xFF8FB3CC),
    accent = Color(0xFF67E8F9), accent2 = Color(0xFF6366F1),
    card = Color.White.copy(alpha = .07f), cardBorder = Color.White.copy(alpha = .18f), radius = 28,
    btnText = Color.White, mono = false, music = Color(0xFF2B1B3A).copy(alpha = .75f),
)
private val HudPal = Pal(
    bgTop = Color(0xFF02070A), bgBottom = Color(0xFF02070A),
    text = Color(0xFFD8FFF1), muted = Color(0xFF58B99A),
    accent = Color(0xFF22FFAA), accent2 = Color(0xFF22FFAA),
    card = Color(0xFF051916).copy(alpha = .7f), cardBorder = Color(0xFF22FFAA).copy(alpha = .55f), radius = 0,
    btnText = Color(0xFF22FFAA), mono = true, music = Color(0xFF051916).copy(alpha = .8f),
)

private val AMBER = Color(0xFFFBBF24)

/** Width of the right-hand column of cards on the driving screen (design units). */
private const val RIGHT_W = 420f

private fun Modifier.at(x: Float, y: Float) = offset(x.dp, y.dp)
private fun Modifier.sz(w: Float, h: Float) = size(w.dp, h.dp)
private fun Modifier.tap(onClick: () -> Unit) = clickable(MutableInteractionSource(), null) { onClick() }

/**
 * The car home screen. Laid out on a design grid 720 units tall and as wide as the car screen needs;
 * one design unit is one px at density 1, and the whole thing is scaled to the real car display.
 */
@Composable
fun CarHomeScreen(
    state: HomeUiState,
    screen: HomeScreen,
    theme: HomeTheme,
    designW: Float,
    scale: Float,
    onOpenAa: () -> Unit,
    onSelectScreen: (HomeScreen) -> Unit,
    onToggleTheme: () -> Unit,
) {
    val pal = if (theme == HomeTheme.HUD) HudPal else AuroraPal
    CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
        Box(Modifier.fillMaxSize().background(pal.bgTop).clipToBounds()) {
            Box(
                Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(designW.dp, 720.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale, transformOrigin = TransformOrigin(0f, 0f)),
            ) {
                // 0 -> 1 once when the screen appears: the car fades in under a light sweep, the gauge fills.
                val intro = remember { Animatable(0f) }
                LaunchedEffect(Unit) { intro.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) }

                Background(pal, theme, designW)
                CarImage(pal, screen, intro.value, designW)
                Crossfade(targetState = screen, animationSpec = tween(250), label = "screen") { s ->
                    Box(Modifier.fillMaxSize()) {
                        when (s) {
                            HomeScreen.DRIVE -> Driving(pal, theme, state, intro.value, designW, onOpenAa)
                            HomeScreen.MUSIC -> MusicScreen(pal, designW, onOpenAa)
                            HomeScreen.APPS -> Apps(pal, designW, onOpenAa)
                        }
                    }
                }
                Header(pal, state, designW, screen, theme, onSelectScreen, onToggleTheme)
            }
        }
    }
}

@Composable
private fun Background(pal: Pal, theme: HomeTheme, w: Float) {
    val t = rememberInfiniteTransition(label = "bg")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(40000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    Box(
        Modifier.requiredSize(w.dp, 720.dp).drawBehind {
            drawRect(Brush.verticalGradient(listOf(pal.bgTop, pal.bgBottom)))
            if (theme == HomeTheme.AURORA) {
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFF38BDF8).copy(alpha = .30f), Color.Transparent), Offset(size.width * (.35f + .3f * drift), 280f), 620f),
                    radius = 620f, center = Offset(size.width * (.35f + .3f * drift), 280f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFF8B5CF6).copy(alpha = .30f), Color.Transparent), Offset(size.width * (.95f - .25f * drift), 700f), 560f),
                    radius = 560f, center = Offset(size.width * (.95f - .25f * drift), 700f),
                )
            } else {
                val line = pal.accent.copy(alpha = .06f)
                var x = 0f
                while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += 40f }
                var y = 0f
                while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += 40f }
            }
        },
    )
}

@Composable
private fun CarImage(pal: Pal, screen: HomeScreen, intro: Float, designW: Float) {
    val rx = designW - 40f - RIGHT_W
    val driveW = minOf(640f, rx - 20f - 400f)
    val driveX = 400f + (rx - 20f - 400f - driveW) / 2f
    val appsW = minOf(420f, designW * .28f)
    val shown = screen != HomeScreen.MUSIC
    val w = if (screen == HomeScreen.APPS) appsW else driveW
    val x by animateDpAsState((if (screen == HomeScreen.APPS) designW - 40f - appsW else driveX).dp, tween(500), label = "carx")
    val vis by animateFloatAsState(if (shown) 1f else 0f, tween(300), label = "carvis")
    val y = 100.dp
    val a = intro * vis
    val glow = Brush.radialGradient(listOf(pal.accent.copy(alpha = .30f), Color.Transparent))
    Box(Modifier.offset(x - 60.dp, y + 30.dp).sz(w + 120f, w * .56f + 60f).graphicsLayer(alpha = a).background(glow))
    Image(
        painterResource(R.drawable.car_gx3), contentDescription = null,
        modifier = Modifier
            .offset(x, y)
            .sz(w, w * .5556f)
            .graphicsLayer(alpha = a, scaleX = .9f + .1f * intro, scaleY = .9f + .1f * intro, compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                // One light sweep across the paint while the screen appears.
                if (intro < 1f) {
                    val cx = size.width * (-.3f + 1.6f * intro)
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .75f), Color.Transparent), cx - 140f, cx + 140f),
                        blendMode = BlendMode.SrcAtop,
                    )
                }
            },
    )
}

@Composable
private fun Header(
    pal: Pal, state: HomeUiState, w: Float, screen: HomeScreen, theme: HomeTheme,
    onSelect: (HomeScreen) -> Unit, onToggleTheme: () -> Unit,
) {
    Text(state.time, Modifier.at(40f, 20f), style = txt(pal, 78f, FontWeight.Light, pal.text))
    Text(state.date, Modifier.at(42f, 108f), style = txt(pal, 26f, FontWeight.Normal, pal.muted))
    Text(state.battery, Modifier.at(w - 190f, 36f), style = txt(pal, 30f, FontWeight.Normal, pal.accent))

    // Screen selector: three pills, always visible, the driver chooses.
    val tabW = 140f
    val tabsX = 340f
    for ((i, s) in HomeScreen.values().withIndex()) {
        val on = s == screen
        val shape = RoundedCornerShape(if (pal.radius == 0) 0.dp else 28.dp)
        Box(
            Modifier.at(tabsX + i * (tabW + 12f), 24f).sz(tabW, 56f).clip(shape)
                .background(if (on) pal.accent.copy(alpha = .22f) else Color.Transparent)
                .border(1.dp, if (on) pal.accent else pal.cardBorder, shape)
                .tap { onSelect(s) },
            contentAlignment = Alignment.Center,
        ) { Text(s.label, style = txt(pal, 24f, if (on) FontWeight.Bold else FontWeight.Normal, if (on) pal.accent else pal.muted)) }
    }
    // Theme switch: one tap flips Aurora <-> HUD.
    val themeX = tabsX + 3 * (tabW + 12f) + 8f
    Box(
        Modifier.at(themeX, 24f).sz(110f, 56f)
            .clip(RoundedCornerShape(28.dp)).border(1.dp, pal.cardBorder, RoundedCornerShape(28.dp))
            .tap { onToggleTheme() },
        contentAlignment = Alignment.Center,
    ) { Text("◐ ${theme.label}", style = txt(pal, 20f, FontWeight.Medium, pal.muted), maxLines = 1) }
}

// ---------------------------------------------------------------- driving

@Composable
private fun Driving(pal: Pal, theme: HomeTheme, state: HomeUiState, intro: Float, designW: Float, onOpenAa: () -> Unit) {
    val speed = state.speedKmh
    val gaugeTarget = ((speed ?: 0) / 160f).coerceIn(0f, 1f)
    val gauge by animateFloatAsState(max(gaugeTarget, if (intro < 1f) sweepBump(intro) else 0f), tween(400), label = "gauge")
    if (theme == HomeTheme.HUD) {
        Canvas(Modifier.at(60f, 150f).sz(330f, 330f)) {
            val stroke = 16f
            val inset = stroke / 2 + 4f
            drawArc(pal.accent.copy(alpha = .15f), 135f, 270f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(stroke, cap = StrokeCap.Butt))
            drawArc(pal.accent, 135f, 270f * gauge, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(stroke, cap = StrokeCap.Butt))
            drawCircle(pal.accent.copy(alpha = .35f), radius = size.minDimension / 2 - 40f, style = Stroke(1.5f))
        }
        Text(speed?.toString() ?: "--", Modifier.at(60f, 218f).sz(330f, 150f), style = txt(pal, 120f, FontWeight.Bold, pal.text), textAlign = TextAlign.Center)
        Text("km/h", Modifier.at(60f, 362f).sz(330f, 40f), style = txt(pal, 30f, FontWeight.Normal, pal.muted), textAlign = TextAlign.Center)
    } else {
        Text(speed?.toString() ?: "--", Modifier.at(40f, 150f), style = txt(pal, 190f, FontWeight.Light, pal.text))
        Text("km/h", Modifier.at(330f, 262f), style = txt(pal, 36f, FontWeight.Normal, pal.muted))
        Box(Modifier.at(46f, 384f).sz(520f, 4f).background(pal.muted.copy(alpha = .25f)))
        Box(Modifier.at(46f, 384f).sz(520f * gauge, 4f).background(Brush.horizontalGradient(listOf(pal.accent, pal.accent2))))
    }

    val rx = designW - 40f - RIGHT_W
    TurnCard(pal, 40f, 430f, minOf(700f, rx - 60f), 150f)
    MusicBar(pal, 40f, 596f, rx - 60f, 100f)
    NotificationsCard(pal, rx, 110f, RIGHT_W, 456f)
    AaButton(pal, rx, 596f, RIGHT_W, 100f, onOpenAa)
}

private fun sweepBump(intro: Float): Float = (1f - kotlin.math.abs(intro * 2f - 1f)) * .9f

@Composable
private fun TurnCard(pal: Pal, x: Float, y: Float, w: Float, h: Float) {
    Card(pal, x, y, w, h)
    val turn = CarData.turn
    if (turn == null) {
        Text("Sin navegación", Modifier.at(x + 30f, y + 40f), style = txt(pal, 36f, FontWeight.Bold, pal.text))
        Text(
            if (CarData.listenerOn) "Abre Maps o Waze en el teléfono" else "Falta el acceso a notificaciones",
            Modifier.at(x + 30f, y + 92f).sz(w - 60f, 40f), style = txt(pal, 24f, FontWeight.Normal, pal.muted), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        return
    }
    val icon = turn.icon
    if (icon != null) {
        Image(icon, null, Modifier.at(x + 28f, y + 25f).sz(100f, 100f), contentScale = ContentScale.Fit)
    } else {
        Text("↰", Modifier.at(x + 36f, y + 6f), style = txt(pal, 96f, FontWeight.Bold, pal.accent))
    }
    Text(turn.title.ifEmpty { "Navegando" }, Modifier.at(x + 150f, y + 24f).sz(w - 180f, 64f), style = txt(pal, 46f, FontWeight.Bold, pal.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(turn.text, Modifier.at(x + 150f, y + 90f).sz(w - 180f, 44f), style = txt(pal, 26f, FontWeight.Normal, pal.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun NotificationsCard(pal: Pal, x: Float, y: Float, w: Float, h: Float) {
    Card(pal, x, y, w, h)
    val list = CarData.notifs
    Text("NOTIFICACIONES", Modifier.at(x + 24f, y + 18f), style = txt(pal, 22f, FontWeight.Normal, pal.muted))
    if (list.isNotEmpty()) Text(list.size.toString(), Modifier.at(x + w - 80f, y + 8f).sz(56f, 44f), style = txt(pal, 34f, FontWeight.Bold, AMBER), textAlign = TextAlign.End)
    if (!CarData.listenerOn) {
        Text("Activa el acceso a notificaciones de GX3 Bridge en los ajustes del teléfono.", Modifier.at(x + 24f, y + 80f).sz(w - 48f, 200f), style = txt(pal, 26f, FontWeight.Normal, pal.muted))
        return
    }
    if (list.isEmpty()) {
        Text("Nada pendiente", Modifier.at(x + 24f, y + 80f), style = txt(pal, 30f, FontWeight.Normal, pal.muted))
        return
    }
    for ((i, n) in list.take(3).withIndex()) {
        val yy = y + 64f + i * 128f
        Text(n.app, Modifier.at(x + 24f, yy).sz(w - 48f, 28f), style = txt(pal, 20f, FontWeight.Normal, pal.accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(n.title, Modifier.at(x + 24f, yy + 28f).sz(w - 48f, 40f), style = txt(pal, 28f, FontWeight.Bold, pal.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(n.text, Modifier.at(x + 24f, yy + 68f).sz(w - 48f, 34f), style = txt(pal, 22f, FontWeight.Normal, pal.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- music

@Composable
private fun MusicScreen(pal: Pal, designW: Float, onOpenAa: () -> Unit) {
    val m = CarData.media
    val shape = RoundedCornerShape(if (pal.radius == 0) 0.dp else 24.dp)
    Card(pal, 40f, 145f, designW - 80f, 435f)
    if (m == null) {
        Text("Nada sonando", Modifier.at(80f, 270f), style = txt(pal, 56f, FontWeight.Bold, pal.text))
        Text(
            if (CarData.listenerOn) "Reproduce música en el teléfono" else "Activa el acceso a notificaciones de GX3 Bridge en los ajustes del teléfono",
            Modifier.at(80f, 350f).sz(designW - 160f, 80f), style = txt(pal, 28f, FontWeight.Normal, pal.muted),
        )
    } else {
        val art = m.art
        Box(Modifier.at(70f, 165f).sz(390f, 390f).clip(shape).background(Brush.linearGradient(listOf(pal.accent2, pal.accent)))) {
            if (art != null) Image(art, null, Modifier.size(390.dp), contentScale = ContentScale.Crop)
        }
        val tx = 500f
        val tw = designW - tx - 80f
        Text(m.app.uppercase(), Modifier.at(tx, 165f).sz(tw, 30f), style = txt(pal, 22f, FontWeight.Normal, pal.accent), maxLines = 1)
        Text(m.title, Modifier.at(tx, 200f).sz(tw, 80f), style = txt(pal, 52f, FontWeight.Bold, pal.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(m.artist, Modifier.at(tx, 278f).sz(tw, 46f), style = txt(pal, 34f, FontWeight.Normal, pal.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (m.album.isNotEmpty()) Text(m.album, Modifier.at(tx, 324f).sz(tw, 36f), style = txt(pal, 26f, FontWeight.Normal, pal.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Progress(pal, tx, 392f, tw, m)
        Controls(pal, tx, 450f, tw, m.playing, big = true)
    }
    AaButton(pal, designW - 40f - 300f, 596f, 300f, 100f, onOpenAa)
}

@Composable
private fun Progress(pal: Pal, x: Float, y: Float, w: Float, m: MediaInfo) {
    // Re-read the playback position once a second; the phone's player only reports it when it changes.
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(m) { while (true) { pos = CarData.positionMs(); kotlinx.coroutines.delay(1000) } }
    val frac = if (m.durationMs > 0) (pos.toFloat() / m.durationMs).coerceIn(0f, 1f) else 0f
    Box(Modifier.at(x, y).sz(w, 8f).background(pal.muted.copy(alpha = .25f)))
    Box(Modifier.at(x, y).sz(w * frac, 8f).background(Brush.horizontalGradient(listOf(pal.accent, pal.accent2))))
    Text(fmt(pos), Modifier.at(x, y + 14f), style = txt(pal, 20f, FontWeight.Normal, pal.muted))
    if (m.durationMs > 0) Text(fmt(m.durationMs), Modifier.at(x + w - 120f, y + 14f).sz(120f, 28f), style = txt(pal, 20f, FontWeight.Normal, pal.muted), textAlign = TextAlign.End)
}

private fun fmt(ms: Long): String { val s = (ms / 1000).toInt(); return "%d:%02d".format(s / 60, s % 60) }

@Composable
private fun Controls(pal: Pal, x: Float, y: Float, w: Float, playing: Boolean, big: Boolean) {
    val s = if (big) 100f else 60f
    val f = if (big) 64f else 40f
    val gap = if (big) 40f else 16f
    val items = listOf<Pair<String, () -> Unit>>(
        "⏮" to { CarData.previous() },
        (if (playing) "⏸" else "▶") to { CarData.playPause() },
        "⏭" to { CarData.next() },
    )
    val total = 3 * s + 2 * gap
    for ((i, it) in items.withIndex()) {
        val shape = RoundedCornerShape(if (pal.radius == 0) 0.dp else (s / 2).dp)
        Box(
            Modifier.at(x + (if (big) 0f else w - total) + i * (s + gap), y).sz(s, s)
                .clip(shape)
                .background(if (i == 1) pal.accent.copy(alpha = .22f) else Color.Transparent)
                .border(1.dp, if (i == 1) pal.accent else pal.cardBorder, shape)
                .tap(it.second),
            contentAlignment = Alignment.Center,
        ) { Text(it.first, style = txt(pal, f, FontWeight.Normal, pal.text)) }
    }
}

@Composable
private fun MusicBar(pal: Pal, x: Float, y: Float, w: Float, h: Float) {
    val m = CarData.media
    val shape = RoundedCornerShape(if (pal.radius == 0) 0.dp else (h / 2).dp)
    Box(Modifier.at(x, y).sz(w, h).clip(shape).background(pal.music).border(1.dp, pal.cardBorder, shape))
    val art = m?.art
    Box(Modifier.at(x + 18f, y + (h - 68f) / 2).sz(68f, 68f).clip(RoundedCornerShape(if (pal.radius == 0) 0.dp else 14.dp)).background(Brush.linearGradient(listOf(pal.accent2, pal.accent)))) {
        if (art != null) Image(art, null, Modifier.size(68.dp), contentScale = ContentScale.Crop)
    }
    val tw = w - 18f - 68f - 20f - 3 * 60f - 2 * 16f - 60f
    if (m == null) {
        Text(if (CarData.listenerOn) "Nada sonando" else "Sin acceso a notificaciones", Modifier.at(x + 110f, y + h / 2 - 18f).sz(tw, 40f), style = txt(pal, 26f, FontWeight.Normal, pal.muted), maxLines = 1)
        return
    }
    Text(m.title, Modifier.at(x + 110f, y + 14f).sz(tw, 38f), style = txt(pal, 28f, FontWeight.Bold, pal.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(m.artist, Modifier.at(x + 110f, y + 54f).sz(tw, 32f), style = txt(pal, 22f, FontWeight.Normal, pal.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Controls(pal, x, y + (h - 60f) / 2, w - 30f, m.playing, big = false)
}

// ---------------------------------------------------------------- apps

@Composable
private fun Apps(pal: Pal, designW: Float, onOpenAa: () -> Unit) {
    Text(
        "Aquí irán YouTube y tus apps · pronto", Modifier.at(40f, 160f).sz(designW - 80f - 440f, 40f),
        style = txt(pal, 24f, FontWeight.Normal, pal.muted), maxLines = 1,
    )
    val gap = 20f
    val tw = (designW - 80f - 4 * gap) / 5f
    fun tx(i: Int) = 40f + i * (tw + gap)
    Tile(pal, tx(0), tw, "YouTube", Color(0xFFE11D2E), "etapa 3")
    Tile(pal, tx(1), tw, "Twitch", Color(0xFF6D3FC9), "etapa 3")
    Tile(pal, tx(2), tw, "Videos", Color(0xFF3B4A56), "etapa 2")
    Tile(pal, tx(3), tw, "Netflix", Color(0xFF2A2A2A), "puede verse negro")
    AaButton(pal, tx(4), 400f, tw, 190f, onOpenAa)
    MusicBar(pal, 40f, 606f, designW - 80f, 92f)
}

@Composable
private fun Tile(pal: Pal, x: Float, w: Float, name: String, color: Color, note: String) {
    val shape = RoundedCornerShape(pal.radius.dp)
    Box(Modifier.at(x, 400f).sz(w, 190f).graphicsLayer(alpha = .55f).clip(shape).background(color)) {
        Text(name, Modifier.at(20f, 62f), style = txt(pal, 34f, FontWeight.Bold, Color.White))
        Text(note, Modifier.at(20f, 130f), style = txt(pal, 19f, FontWeight.Normal, Color(0xFFFFE9A8)))
    }
}

// ---------------------------------------------------------------- pieces

@Composable
private fun Card(pal: Pal, x: Float, y: Float, w: Float, h: Float, radius: Int = pal.radius) {
    val shape = RoundedCornerShape(radius.dp)
    Box(Modifier.at(x, y).sz(w, h).clip(shape).background(pal.card).border(1.dp, pal.cardBorder, shape))
}

@Composable
private fun AaButton(pal: Pal, x: Float, y: Float, w: Float, h: Float, onOpenAa: () -> Unit) {
    val breathe by rememberInfiniteTransition(label = "aa").animateFloat(0.15f, 0.55f, infiniteRepeatable(tween(3200), RepeatMode.Reverse), label = "b")
    val hud = pal.radius == 0
    val shape = RoundedCornerShape(if (hud) 0.dp else 28.dp)
    Box(
        Modifier.at(x, y).sz(w, h)
            .drawBehind {
                for (i in 3 downTo 1) {
                    val g = i * 8f
                    drawRoundRect(pal.accent.copy(alpha = breathe * .12f * (4 - i)), Offset(-g, -g), Size(size.width + 2 * g, size.height + 2 * g), CornerRadius(if (hud) 0f else 28f + g))
                }
            }
            .clip(shape)
            .background(if (hud) Brush.linearGradient(listOf(pal.accent.copy(alpha = .14f), pal.accent.copy(alpha = .14f))) else Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFF6366F1))))
            .border(if (hud) 2.dp else 0.dp, pal.accent, shape)
            .tap { onOpenAa() },
        contentAlignment = Alignment.Center,
    ) { Text("Android Auto", style = txt(pal, if (w < 300f) 26f else 34f, FontWeight.Bold, pal.btnText), textAlign = TextAlign.Center) }
}

private fun txt(pal: Pal, size: Float, weight: FontWeight, color: Color) = TextStyle(
    fontSize = size.sp, fontWeight = weight, color = color,
    fontFamily = if (pal.mono) FontFamily.Monospace else FontFamily.Default,
    lineHeight = (size * 1.1f).sp,
)
