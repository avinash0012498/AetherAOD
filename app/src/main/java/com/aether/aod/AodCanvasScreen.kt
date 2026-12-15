package com.aether.aod

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

data class AodLive(
    val battery: Int = 76, val charging: Boolean = false, val packages: List<String> = emptyList(),
    val count: Int = 0, val title: String = "", val artist: String = "", val pulse: Int = 0
)

fun monoFilter(c: Color): ColorFilter {
    val g = 1f / 3f
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        g * c.red, g * c.red, g * c.red, 0f, 0f,
        g * c.green, g * c.green, g * c.green, 0f, 0f,
        g * c.blue, g * c.blue, g * c.blue, 0f, 0f,
        0f, 0f, 0f, 1f, 0f)))
}

@Composable
fun AodCanvasScreen(
    cfg: AodConfig, live: AodLive, preview: Boolean,
    onTap: () -> Unit = {}, onDoubleTap: () -> Unit = {}, onSwipeUp: () -> Unit = {}
) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(cfg.showSeconds) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (cfg.showSeconds) 1000L - now % 1000 else 60_000L - now % 60_000)
        }
    }
    val t = remember(now) { ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()) }
    val night = cfg.nightDim && isNightHour(t.hour)
    val base = if (cfg.dynamicAccent && Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx).primary else Color(cfg.color)
    val c1 = if (night) Color(0xFFFF6A3D) else base
    val c2 = if (night || !cfg.gradient) c1 else Color(cfg.gradientEnd)
    val brush = remember(c1, c2) { Brush.linearGradient(listOf(c1, c2)) }

    val minuteIdx = (now / 60_000).toInt()
    val sx = if (cfg.pixelShift) ((minuteIdx * 7) % 9 - 4) * 2 else 0
    val sy = if (cfg.pixelShift) ((minuteIdx * 5) % 9 - 4) * 2 else 0
    val arr = when (cfg.align) { Align.TOP -> Arrangement.Top; Align.CENTER -> Arrangement.Center; Align.BOTTOM -> Arrangement.Bottom }

    var glow by remember { mutableStateOf(false) }
    LaunchedEffect(live.pulse) {
        if (live.pulse > 0 && cfg.edgeOn) { glow = true; delay(cfg.edgeDuration * 1000L); glow = false }
    }

    val bmp = remember(cfg.stickerPath) {
        if (cfg.stickerPath.isEmpty()) null else android.graphics.BitmapFactory.decodeFile(cfg.stickerPath)?.asImageBitmap()
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }) }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total < -150f) onSwipeUp() }) { _, d -> total += d }
            }
    ) {
        Column(
            Modifier.fillMaxSize().offset(sx.dp, sy.dp)
                .graphicsLayer(alpha = if (preview) cfg.brightness.coerceIn(0.25f, 1f) else 1f)
                .padding(horizontal = 24.dp, vertical = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = arr
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (cfg.battery == BatteryStyle.RING) BatteryRing(live.battery, brush, (300 * cfg.scale).dp)
                ClockFace(cfg, t, brush)
            }
            Spacer(Modifier.height(12.dp))
            Text(t.format(DateTimeFormatter.ofPattern(cfg.dateFmt.pattern)),
                style = TextStyle(brush = brush, fontSize = 16.sp, letterSpacing = 1.sp))
            when (cfg.battery) {
                BatteryStyle.TEXT -> {
                    Spacer(Modifier.height(8.dp))
                    Text("${live.battery}%" + if (live.charging) " ⚡" else "", style = TextStyle(brush = brush, fontSize = 13.sp))
                }
                BatteryStyle.PILL -> {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.width(90.dp).height(6.dp).background(Color(0x33FFFFFF), CircleShape)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(live.battery / 100f).background(brush, CircleShape))
                    }
                }
                else -> {}
            }
            if (cfg.notif == NotifStyle.ICONS && live.packages.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                val pm = ctx.packageManager
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    live.packages.take(6).forEach { pkg ->
                        val icon = remember(pkg) { runCatching { pm.getApplicationIcon(pkg).toBitmap(64, 64).asImageBitmap() }.getOrNull() }
                        if (icon != null) Image(icon, null, Modifier.size(22.dp), colorFilter = monoFilter(c1))
                        else Box(Modifier.size(10.dp).background(c1, CircleShape))
                    }
                }
            }
            if (cfg.notif == NotifStyle.COUNTER && live.count > 0) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.border(1.dp, brush, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 5.dp)) {
                    Text("${live.count} unread", style = TextStyle(brush = brush, fontSize = 12.sp))
                }
            }
            if (cfg.nowPlaying && live.title.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.border(0.5.dp, Color(0x44FFFFFF), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    Equalizer(c1)
                    Text("${live.title} — ${live.artist}".trimEnd(' ', '—'), maxLines = 1,
                        style = TextStyle(brush = brush, fontSize = 12.sp), modifier = Modifier.widthIn(max = 220.dp))
                }
            }
            if (cfg.signature.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(cfg.signature, color = c1.copy(alpha = cfg.sigOpacity), fontSize = cfg.sigSize.sp, textAlign = TextAlign.Center)
            }
            if (bmp != null) {
                Spacer(Modifier.height(16.dp))
                Image(bmp, null,
                    Modifier.size(88.dp).clip(if (cfg.stickerCircle) CircleShape else RoundedCornerShape(20.dp)),
                    contentScale = ContentScale.Crop, colorFilter = if (cfg.stickerTint) monoFilter(c1) else null)
            }
        }
        if (cfg.edgeOn && (preview || glow)) EdgeGlow(cfg)
    }
}

@Composable
private fun Tx(
    text: String, size: Float, brush: Brush, w: Int, family: FontFamily = FontFamily.Default,
    italic: Boolean = false, lh: Float = 1.15f, ls: Float = 0f
) = Text(text, style = TextStyle(
    brush = brush, fontSize = size.sp, fontWeight = FontWeight(w), fontFamily = family,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, textAlign = TextAlign.Center,
    lineHeight = (size * lh).sp, letterSpacing = ls.sp))

private val GLYPH = listOf(
    "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
    "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111")
private val HOURS = listOf("Twelve", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven")
private val PHR = mapOf(5 to "Five Past", 10 to "Ten Past", 15 to "Quarter Past", 20 to "Twenty Past", 25 to "Twenty-Five Past",
    30 to "Half Past", 35 to "Twenty-Five To", 40 to "Twenty To", 45 to "Quarter To", 50 to "Ten To", 55 to "Five To")

fun wordTime(h: Int, m: Int): String {
    val r = ((m + 2) / 5) * 5
    val n = HOURS[(if (r > 30) h + 1 else h) % 12]
    return if (r % 60 == 0) "$n O'Clock" else "${PHR[r]} $n"
}

@Composable
fun ClockFace(cfg: AodConfig, t: ZonedDateTime, brush: Brush) {
    val s = cfg.scale
    val w = cfg.weight.w
    val h = if (cfg.use24h) t.hour else (t.hour % 12).let { if (it == 0) 12 else it }
    val hh = "%02d".format(h)
    val hs = if (cfg.use24h) hh else h.toString()
    val mm = "%02d".format(t.minute)
    val ss = "%02d".format(t.second)
    when (cfg.clockStyle) {
        ClockStyle.THIN -> Tx("$hs:$mm" + if (cfg.showSeconds) ":$ss" else "", 92f * s, brush, w)
        ClockStyle.BOLD_STACKED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Tx(hh, 130f * s, brush, maxOf(w, 700), lh = 0.95f)
            Tx(mm, 130f * s, brush, maxOf(w, 700), lh = 0.95f)
            if (cfg.showSeconds) Tx(ss, 28f * s, brush, w)
        }
        ClockStyle.FLIP -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            (hh + mm).forEachIndexed { i, ch ->
                if (i == 2) Spacer(Modifier.width(10.dp))
                val shape = RoundedCornerShape(10.dp)
                Box(Modifier.size((52 * s).dp, (88 * s).dp).background(Color(0xFF16171B), shape).border(0.5.dp, Color(0x33FFFFFF), shape),
                    contentAlignment = Alignment.Center) {
                    Tx(ch.toString(), 64f * s, brush, maxOf(w, 400))
                    Box(Modifier.fillMaxWidth().height(1.5.dp).background(Color.Black))
                }
            }
        }
        ClockStyle.DOT_MATRIX -> {
            val txt = hh + mm
            val cell = 13f * s
            Canvas(Modifier.size((cell * 17).dp, (cell * 5).dp)) {
                val c = cell.dp.toPx()
                fun dot(col: Int, row: Int) = drawCircle(brush, c * 0.4f, Offset(col * c + c / 2, row * c + c / 2))
                var x = 0
                for (i in 0..3) {
                    if (i == 2) { dot(x, 1); dot(x, 3); x += 2 }
                    val g = GLYPH[txt[i] - '0']
                    for (k in 0 until 15) if (g[k] == '1') dot(x + k % 3, k / 3)
                    x += 4
                }
            }
        }
        ClockStyle.PILL -> Box(Modifier.border(2.5.dp, brush, RoundedCornerShape(50)).padding(horizontal = 34.dp, vertical = 12.dp)) {
            Tx("$hs:$mm", 60f * s, brush, w)
        }
        ClockStyle.SERIF -> Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tx(hs, 104f * s, brush, 400, FontFamily.Serif)
            Tx(mm, 104f * s, brush, 300, FontFamily.Serif, italic = true)
        }
        ClockStyle.CLASSIC, ClockStyle.BAUHAUS, ClockStyle.CHRONO, ClockStyle.SUNBURST ->
            AnalogFace(cfg.clockStyle, t, brush, cfg.showSeconds, s)
        ClockStyle.WORD -> Tx(wordTime(t.hour, t.minute).replace(' ', '\n'), 44f * s, brush, w, lh = 1.1f)
        ClockStyle.DUAL -> {
            val z = runCatching { ZoneId.of(cfg.tz2) }.getOrDefault(ZoneId.of("UTC"))
            val f = DateTimeFormatter.ofPattern(if (cfg.use24h) "HH:mm" else "h:mm")
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                listOf("HOME" to t.format(f), cfg.tz2.substringAfter('/').replace('_', ' ').uppercase() to t.withZoneSameInstant(z).format(f))
                    .forEach { (label, time) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Tx(time, 50f * s, brush, w)
                            Tx(label, 12f, brush, 500, ls = 2f)
                        }
                    }
            }
        }
    }
}

@Composable
private fun AnalogFace(st: ClockStyle, t: ZonedDateTime, brush: Brush, secs: Boolean, s: Float) {
    Canvas(Modifier.size((280f * s).dp)) {
        val c = center
        val r = size.minDimension / 2f
        val sec = t.second.toFloat()
        val min = t.minute + sec / 60f
        val hr = (t.hour % 12) + min / 60f
        fun pt(deg: Float, len: Float, o: Offset = c): Offset {
            val a = Math.toRadians((deg - 90f).toDouble())
            return Offset(o.x + (cos(a) * len).toFloat(), o.y + (sin(a) * len).toFloat())
        }
        fun hand(deg: Float, from: Float, len: Float, w: Float) = drawLine(brush, pt(deg, from), pt(deg, len), w, StrokeCap.Round)
        val hD = hr * 30f; val mD = min * 6f; val sD = sec * 6f
        when (st) {
            ClockStyle.CLASSIC -> {
                for (i in 0 until 12) hand(i * 30f, r * 0.9f, r * 0.98f, if (i % 3 == 0) 5f else 2.5f)
                hand(hD, 0f, r * 0.5f, 9f); hand(mD, 0f, r * 0.78f, 6f)
                if (secs) hand(sD, -r * 0.12f, r * 0.86f, 2f)
            }
            ClockStyle.BAUHAUS -> {
                drawCircle(brush, r * 0.98f, c, style = Stroke(6f))
                for (i in 0 until 4) drawCircle(brush, r * 0.07f, pt(i * 90f, r * 0.84f))
                hand(hD, 0f, r * 0.46f, 16f); hand(mD, 0f, r * 0.72f, 10f)
                drawCircle(brush, r * 0.06f, c)
                if (secs) hand(sD, 0f, r * 0.8f, 3f)
            }
            ClockStyle.CHRONO -> {
                for (i in 0 until 60) hand(i * 6f, r * (if (i % 5 == 0) 0.86f else 0.93f), r * 0.98f, if (i % 5 == 0) 4f else 1.5f)
                val sc = pt(180f, r * 0.38f)
                drawCircle(brush, r * 0.2f, sc, style = Stroke(2f))
                hand(hD, 0f, r * 0.5f, 8f); hand(mD, 0f, r * 0.75f, 5f)
                if (secs) drawLine(brush, sc, pt(sD, r * 0.17f, sc), 2f, StrokeCap.Round)
            }
            else -> {
                for (i in 0 until 60) hand(i * 6f, r * (if (i % 5 == 0) 0.7f else 0.8f), r * 0.98f, if (i % 5 == 0) 3.5f else 1.5f)
                hand(hD, 0f, r * 0.4f, 5f); hand(mD, 0f, r * 0.58f, 3f)
                drawCircle(brush, 7f, c)
                if (secs) hand(sD, 0f, r * 0.66f, 1.5f)
            }
        }
    }
}

@Composable
private fun BatteryRing(level: Int, brush: Brush, dia: Dp) {
    Canvas(Modifier.size(dia)) {
        val w = 5.dp.toPx()
        val tl = Offset(w / 2, w / 2)
        val sz = Size(size.width - w, size.height - w)
        drawArc(Color(0x22FFFFFF), -90f, 360f, false, tl, sz, style = Stroke(w))
        drawArc(brush, -90f, 360f * level / 100f, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
    }
}

@Composable
private fun Equalizer(color: Color) {
    val inf = rememberInfiniteTransition(label = "eq")
    Row(Modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(500, 380, 620).forEach { d ->
            val h by inf.animateFloat(0.25f, 1f, infiniteRepeatable(tween(d, easing = LinearEasing), RepeatMode.Reverse), label = "bar")
            Box(Modifier.width(3.dp).fillMaxHeight(h).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun EdgeGlow(cfg: AodConfig) {
    val inf = rememberInfiniteTransition(label = "edge")
    val phase by inf.animateFloat(
        0f, 1f, infiniteRepeatable(tween((3000 / cfg.edgeSpeed).toInt().coerceAtLeast(300), easing = LinearEasing)), label = "ph")
    val col = Color(cfg.edgeColor)
    Canvas(Modifier.fillMaxSize()) {
        val w = cfg.edgeThickness.dp.toPx()
        val pulse = 0.3f + 0.7f * (0.5f + 0.5f * sin(phase * 6.2831855f))
        val tl = Offset(w / 2, w / 2)
        val sz = Size(size.width - w, size.height - w)
        val cr = CornerRadius(44.dp.toPx())
        when (cfg.edgeStyle) {
            EdgeStyle.SOLID -> drawRoundRect(col, tl, sz, cr, style = Stroke(w))
            EdgeStyle.PULSE -> drawRoundRect(col.copy(alpha = pulse), tl, sz, cr, style = Stroke(w))
            EdgeStyle.WAVE -> rotate(phase * 360f, center) {
                drawRoundRect(
                    Brush.sweepGradient(0f to Color.Transparent, 0.3f to col, 0.6f to Color.Transparent, 1f to Color.Transparent, center = center),
                    tl, sz, cr, style = Stroke(w))
            }
            EdgeStyle.CORNERS -> {
                val d = 72.dp.toPx()
                val a = col.copy(alpha = pulse)
                val st = Stroke(w, cap = StrokeCap.Round)
                val dz = Size(d, d)
                drawArc(a, 180f, 90f, false, tl, dz, style = st)
                drawArc(a, 270f, 90f, false, Offset(size.width - d - w / 2, w / 2), dz, style = st)
                drawArc(a, 0f, 90f, false, Offset(size.width - d - w / 2, size.height - d - w / 2), dz, style = st)
                drawArc(a, 90f, 90f, false, Offset(w / 2, size.height - d - w / 2), dz, style = st)
            }
        }
    }
}
