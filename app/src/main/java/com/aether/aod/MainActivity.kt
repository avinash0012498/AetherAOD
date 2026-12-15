package com.aether.aod

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private val tick = mutableIntStateOf(0)
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick.intValue++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = AodPreferencesRepository(applicationContext)
        val initial = runBlocking { repo.current() }
        setContent {
            AetherTheme {
                HomeScreen(initial, repo, tick.intValue) {
                    if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    override fun onResume() { super.onResume(); tick.intValue++ }
}

@Composable
fun AetherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFB8A9FF), onPrimary = Color.Black, background = Color.Black,
            surface = Color(0xFF111216), onSurface = Color.White,
            secondaryContainer = Color(0xFF2A2740), onSecondaryContainer = Color.White
        )
    ) { Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White, content = content) }
}

private val SAMPLE = AodLive(76, false, listOf("sample.a", "sample.b", "sample.c"), 3, "Midnight Drive", "Aether Sessions", 0)
private val GRAY = Color(0xFF9AA0A6)
private val ZONES = listOf("America/New_York", "Europe/London", "Europe/Paris", "Asia/Dubai", "Asia/Kolkata", "Asia/Tokyo", "Australia/Sydney")

fun saveSticker(ctx: Context, uri: Uri): String? = runCatching {
    val b = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
    val sc = 512f / maxOf(b.width, b.height)
    val bm = if (sc < 1f) Bitmap.createScaledBitmap(b, (b.width * sc).toInt(), (b.height * sc).toInt(), true) else b
    val f = File(ctx.filesDir, "sticker_${System.currentTimeMillis()}.png")
    f.outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    f.absolutePath
}.getOrNull()

private fun fmtMin(m: Int) = "%02d:%02d".format(m / 60, m % 60)

@Composable
fun HomeScreen(initial: AodConfig, repo: AodPreferencesRepository, tick: Int, requestNotif: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(initial) }
    val set: ((AodConfig) -> AodConfig) -> Unit = { f -> cfg = f(cfg) }

    LaunchedEffect(cfg) { delay(250); repo.save(cfg) }
    LaunchedEffect(cfg.enabled) {
        val i = Intent(ctx, AodForegroundService::class.java)
        if (cfg.enabled) ContextCompat.startForegroundService(ctx, i) else ctx.stopService(i)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val p = withContext(Dispatchers.IO) { saveSticker(ctx, uri) }
            if (p != null) set { it.copy(stickerPath = p) }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PreviewCard(cfg, onToggle = { v -> set { it.copy(enabled = v) } }, onFull = {
            scope.launch { repo.save(cfg); ctx.startActivity(Intent(ctx, AodActivity::class.java).putExtra("preview", true)) }
        })
        LazyColumn(
            Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { PermissionCard(ctx, tick, requestNotif) }

            item {
                Section("Clock Face", true) {
                    Chips("Style", ClockStyle.entries, cfg.clockStyle, { it.label }) { v -> set { it.copy(clockStyle = v) } }
                    if (cfg.clockStyle == ClockStyle.DUAL) Chips("Second timezone", ZONES, cfg.tz2, { it.substringAfter('/').replace('_', ' ') }) { v -> set { it.copy(tz2 = v) } }
                    Chips("Font weight", FontW.entries, cfg.weight, { it.label }) { v -> set { it.copy(weight = v) } }
                    SliderRow("Clock scale", cfg.scale, 0.7f..1.3f, 0, { "${(it * 100).toInt()}%" }) { v -> set { it.copy(scale = v) } }
                    Chips("Alignment", Align.entries, cfg.align, { it.label }) { v -> set { it.copy(align = v) } }
                    Toggle("24-hour format", cfg.use24h) { v -> set { it.copy(use24h = v) } }
                    Toggle("Show seconds", cfg.showSeconds) { v -> set { it.copy(showSeconds = v) } }
                }
            }

            item {
                Section("Color Studio") {
                    Lbl("Palette")
                    Palette(cfg.color) { c -> set { it.copy(color = c, dynamicAccent = false) } }
                    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(cfg.color, it) }
                    fun hsvSet(h: Float, s: Float, v: Float) = set { it.copy(color = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)), dynamicAccent = false) }
                    SliderRow("Hue", hsv[0], 0f..360f, 0, { "${it.toInt()}°" }) { hsvSet(it, hsv[1], hsv[2]) }
                    SliderRow("Saturation", hsv[1], 0f..1f, 0, { "${(it * 100).toInt()}%" }) { hsvSet(hsv[0], it, hsv[2]) }
                    SliderRow("Value", hsv[2], 0f..1f, 0, { "${(it * 100).toInt()}%" }) { hsvSet(hsv[0], hsv[1], it) }
                    var hex by remember(cfg.color) { mutableStateOf("%06X".format(cfg.color and 0xFFFFFF)) }
                    OutlinedTextField(hex, { v ->
                        hex = v.filter { it.isLetterOrDigit() }.take(6).uppercase()
                        if (hex.length == 6) runCatching { android.graphics.Color.parseColor("#$hex") }.onSuccess { c -> set { it.copy(color = c, dynamicAccent = false) } }
                    }, label = { Text("Hex color (RRGGBB)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Toggle("Gradient clock fill", cfg.gradient) { v -> set { it.copy(gradient = v) } }
                    if (cfg.gradient) Palette(cfg.gradientEnd) { c -> set { it.copy(gradientEnd = c) } }
                    Toggle("Wallpaper / Material You accent", cfg.dynamicAccent, "Android 12+") { v -> set { it.copy(dynamicAccent = v) } }
                }
            }

            item {
                Section("Display Elements") {
                    Chips("Date format", DateFmt.entries, cfg.dateFmt, { it.pattern }) { v -> set { it.copy(dateFmt = v) } }
                    Chips("Battery indicator", BatteryStyle.entries, cfg.battery, { it.label }) { v -> set { it.copy(battery = v) } }
                    Chips("Notification badges", NotifStyle.entries, cfg.notif, { it.label }) { v -> set { it.copy(notif = v) } }
                    Toggle("Now Playing pill", cfg.nowPlaying) { v -> set { it.copy(nowPlaying = v) } }
                    OutlinedTextField(cfg.signature, { v -> set { it.copy(signature = v) } },
                        label = { Text("Signature / quote") }, modifier = Modifier.fillMaxWidth())
                    SliderRow("Signature size", cfg.sigSize, 10f..36f, 0, { "${it.toInt()}sp" }) { v -> set { it.copy(sigSize = v) } }
                    SliderRow("Signature opacity", cfg.sigOpacity, 0.1f..1f, 0, { "${(it * 100).toInt()}%" }) { v -> set { it.copy(sigOpacity = v) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Pick sticker / image") }
                        if (cfg.stickerPath.isNotEmpty()) OutlinedButton(onClick = { set { it.copy(stickerPath = "") } }) { Text("Remove") }
                    }
                    Toggle("Circular crop", cfg.stickerCircle) { v -> set { it.copy(stickerCircle = v) } }
                    Toggle("Monochrome tint", cfg.stickerTint) { v -> set { it.copy(stickerTint = v) } }
                }
            }

            item {
                Section("Activation & Orientation") {
                    Chips("Show AOD", Mode.entries, cfg.mode, { it.label }) { v -> set { it.copy(mode = v) } }
                    Chips("Orientation", Orient.entries, cfg.orient, { it.label }) { v -> set { it.copy(orient = v) } }
                }
            }

            item {
                Section("Edge Lighting") {
                    Toggle("Glow on new notifications", cfg.edgeOn) { v -> set { it.copy(edgeOn = v) } }
                    Chips("Style", EdgeStyle.entries, cfg.edgeStyle, { it.label }) { v -> set { it.copy(edgeStyle = v) } }
                    SliderRow("Thickness", cfg.edgeThickness, 2f..16f, 0, { "${it.toInt()}dp" }) { v -> set { it.copy(edgeThickness = v) } }
                    SliderRow("Speed", cfg.edgeSpeed, 0.5f..3f, 0, { "%.1fx".format(it) }) { v -> set { it.copy(edgeSpeed = v) } }
                    SliderRow("Duration", cfg.edgeDuration.toFloat(), 2f..30f, 0, { "${it.toInt()}s" }) { v -> set { it.copy(edgeDuration = v.toInt()) } }
                    Palette(cfg.edgeColor) { c -> set { it.copy(edgeColor = c) } }
                }
            }

            item {
                Section("Brightness & Night") {
                    SliderRow("AOD brightness", cfg.brightness, 0.01f..1f, 0, { "${(it * 100).toInt()}%" }) { v -> set { it.copy(brightness = v) } }
                    Toggle("Auto ambient-light dimming", cfg.autoAmbient) { v -> set { it.copy(autoAmbient = v) } }
                    Toggle("Auto-dim night mode", cfg.nightDim, "2% brightness + warm amber, 22:00–06:00") { v -> set { it.copy(nightDim = v) } }
                }
            }

            item {
                Section("Screen Protection") {
                    Toggle("Pixel shift", cfg.pixelShift, "Moves layout every 60 s") { v -> set { it.copy(pixelShift = v) } }
                    Chips("Auto-timeout", listOf(5, 10, 30, 60, 0), cfg.timeoutSec, { if (it == 0) "Never" else if (it == 60) "1m" else "${it}s" }) { v -> set { it.copy(timeoutSec = v) } }
                    Toggle("Pocket & face-down mode", cfg.pocketMode) { v -> set { it.copy(pocketMode = v) } }
                }
            }

            item {
                Section("Schedule & Battery") {
                    val preset = when {
                        cfg.scheduleAll -> "All Day"
                        cfg.startMin == 420 && cfg.endMin == 1140 -> "Daytime Only"
                        cfg.startMin == 1260 && cfg.endMin == 420 -> "Bedside Night Clock"
                        else -> ""
                    }
                    Chips("Preset", listOf("All Day", "Daytime Only", "Bedside Night Clock"), preset, { it }) { v ->
                        set { when (v) {
                            "All Day" -> it.copy(scheduleAll = true)
                            "Daytime Only" -> it.copy(scheduleAll = false, startMin = 420, endMin = 1140)
                            else -> it.copy(scheduleAll = false, startMin = 1260, endMin = 420)
                        } }
                    }
                    if (!cfg.scheduleAll) {
                        SliderRow("Start", (cfg.startMin / 15).toFloat(), 0f..95f, 94, { fmtMin(it.toInt() * 15) }) { v -> set { it.copy(startMin = v.toInt() * 15) } }
                        SliderRow("End", (cfg.endMin / 15).toFloat(), 0f..95f, 94, { fmtMin(it.toInt() * 15) }) { v -> set { it.copy(endMin = v.toInt() * 15) } }
                    }
                    Chips("Turn off below battery", listOf(0, 5, 10, 15, 20), cfg.batteryCutoff, { if (it == 0) "Off" else "$it%" }) { v -> set { it.copy(batteryCutoff = v) } }
                }
            }

            item {
                Section("Gestures") {
                    Chips("Unlock / hand-off", Unlock.entries, cfg.unlock, { it.label }) { v -> set { it.copy(unlock = v) } }
                    Toggle("Double-tap to sleep", cfg.doubleTapSleep, "When unlock is Swipe Up or Volume") { v -> set { it.copy(doubleTapSleep = v) } }
                }
            }
        }
    }
}

@Composable
fun PreviewCard(cfg: AodConfig, onToggle: (Boolean) -> Unit, onFull: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.padding(16.dp).fillMaxWidth().clip(shape).background(Color(0xFF111216))
            .border(0.5.dp, Color(0x22FFFFFF), shape).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(137.dp, 296.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))) {
            Box(Modifier.requiredSize(360.dp, 780.dp).align(Alignment.Center).scale(0.38f)) {
                AodCanvasScreen(cfg, SAMPLE, true)
            }
        }
        Column(Modifier.weight(1f).height(296.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Aether AOD", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Live preview", color = GRAY, fontSize = 13.sp)
            }
            Toggle("AOD enabled", cfg.enabled, null, onToggle)
            Button(onClick = onFull, modifier = Modifier.fillMaxWidth()) { Text("Full-Screen Preview") }
        }
    }
}

private class Perm(val name: String, val ok: Boolean, val grant: () -> Unit)

@Composable
fun PermissionCard(ctx: Context, tick: Int, requestNotif: () -> Unit) {
    val perms = remember(tick) {
        val pm = ctx.getSystemService(PowerManager::class.java)
        listOf(
            Perm("Display Over Other Apps", Settings.canDrawOverlays(ctx)) {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            },
            Perm("Notification Access", NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            Perm("Battery Optimization Exemption", pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            },
            Perm("Lock-Screen Notifications",
                Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                requestNotif)
        )
    }
    val pending = perms.filter { !it.ok }
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0xFF111216)).border(0.5.dp, Color(0x22FFFFFF), shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (pending.isEmpty()) Text("✓ All permissions granted", color = Color(0xFF3DDC97))
        else {
            Text("Setup required", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            pending.forEach { p ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, Modifier.weight(1f), fontSize = 14.sp)
                    Button(onClick = p.grant) { Text("Grant") }
                }
            }
        }
    }
}

@Composable
fun Section(title: String, open0: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(open0) }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF111216)).border(0.5.dp, Color(0x22FFFFFF), shape)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(if (open) "−" else "+", color = GRAY, fontSize = 18.sp)
        }
        if (open) Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
fun Lbl(t: String) = Text(t, color = GRAY, fontSize = 13.sp)

@Composable
fun Toggle(label: String, checked: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    val hap = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp)
            if (sub != null) Text(sub, color = GRAY, fontSize = 12.sp)
        }
        Switch(checked, { hap.performHapticFeedback(HapticFeedbackType.LongPress); onChange(it) })
    }
}

@Composable
fun SliderRow(label: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int, fmt: (Float) -> String, onChange: (Float) -> Unit) {
    val hap = LocalHapticFeedback.current
    fun bucket(x: Float) = ((x - range.start) / (range.endInclusive - range.start) * 20).toInt()
    var last by remember { mutableIntStateOf(bucket(v)) }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Lbl(label); Text(fmt(v), color = GRAY, fontSize = 13.sp) }
        Slider(v, { n ->
            val b = bucket(n)
            if (b != last) { last = b; hap.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            onChange(n)
        }, valueRange = range, steps = steps)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(label: String, options: List<T>, sel: T, name: (T) -> String, onSel: (T) -> Unit) {
    val hap = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Lbl(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o ->
                FilterChip(selected = o == sel, onClick = { hap.performHapticFeedback(HapticFeedbackType.LongPress); onSel(o) }, label = { Text(name(o)) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Palette(sel: Int, onPick: (Int) -> Unit) {
    val hap = LocalHapticFeedback.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PALETTE.forEach { (_, c) ->
            Box(Modifier.size(34.dp).background(Color(c), CircleShape)
                .border(if (c == sel) 2.dp else 0.5.dp, if (c == sel) Color.White else Color(0x44FFFFFF), CircleShape)
                .clickable { hap.performHapticFeedback(HapticFeedbackType.LongPress); onPick(c) })
        }
    }
}
