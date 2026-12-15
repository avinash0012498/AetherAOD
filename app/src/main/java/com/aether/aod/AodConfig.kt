package com.aether.aod

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

enum class ClockStyle(val label: String) {
    THIN("Minimalist Thin"), BOLD_STACKED("Bold Stacked"), FLIP("Retro Flip"), DOT_MATRIX("Dot-Matrix"),
    PILL("Pill / Capsule"), SERIF("Editorial Serif"), CLASSIC("Classic Analog"), BAUHAUS("Bauhaus Dial"),
    CHRONO("Modern Chrono"), SUNBURST("Sunburst"), WORD("Word Clock"), DUAL("Dual Timezone")
}
enum class FontW(val label: String, val w: Int) { THIN("Thin", 100), LIGHT("Light", 300), REGULAR("Regular", 400), BOLD("Bold", 700) }
enum class Align(val label: String) { TOP("Top"), CENTER("Center"), BOTTOM("Bottom") }
enum class BatteryStyle(val label: String) { HIDDEN("Hidden"), TEXT("Percentage"), PILL("Pill bar"), RING("Ring") }
enum class NotifStyle(val label: String) { HIDDEN("Hidden"), ICONS("App icons"), COUNTER("Counter pill") }
enum class DateFmt(val pattern: String) { A("EEE, MMM d"), B("dd/MM/yyyy"), C("EEEE") }
enum class Mode(val label: String) {
    ALWAYS("Always Show"), TAP("Tap to Show"), RAISE("Raise to Show"),
    NOTIFICATIONS("New Notifications"), CHARGING("Charging Only")
}
enum class EdgeStyle(val label: String) { PULSE("Pulse"), WAVE("Wave"), CORNERS("Corners Only"), SOLID("Solid Rim") }
enum class Orient(val label: String) { PORTRAIT("Portrait"), LANDSCAPE("Landscape"), AUTO("Auto-Rotate") }
enum class Unlock(val label: String) { DOUBLE_TAP("Double-Tap"), SWIPE_UP("Swipe Up"), VOLUME("Volume Button") }

val PALETTE: List<Pair<String, Int>> = listOf(
    "Pure White" to 0xFFFFFFFF.toInt(), "Monochrome Gray" to 0xFF9AA0A6.toInt(), "Warm Amber" to 0xFFFFB300.toInt(),
    "Cyber Cyan" to 0xFF00E5FF.toInt(), "Neon Mint" to 0xFF3DDC97.toInt(), "Sunset Coral" to 0xFFFF7A6B.toInt(),
    "Royal Violet" to 0xFF8B7CFF.toInt()
)

data class AodConfig(
    val enabled: Boolean = true,
    val clockStyle: ClockStyle = ClockStyle.THIN,
    val weight: FontW = FontW.LIGHT,
    val scale: Float = 1f,
    val align: Align = Align.CENTER,
    val use24h: Boolean = true,
    val showSeconds: Boolean = false,
    val tz2: String = "Europe/London",
    val color: Int = 0xFFFFFFFF.toInt(),
    val gradient: Boolean = false,
    val gradientEnd: Int = 0xFF00E5FF.toInt(),
    val dynamicAccent: Boolean = false,
    val dateFmt: DateFmt = DateFmt.A,
    val battery: BatteryStyle = BatteryStyle.TEXT,
    val notif: NotifStyle = NotifStyle.ICONS,
    val nowPlaying: Boolean = true,
    val signature: String = "",
    val sigSize: Float = 16f,
    val sigOpacity: Float = 0.7f,
    val stickerPath: String = "",
    val stickerCircle: Boolean = true,
    val stickerTint: Boolean = true,
    val mode: Mode = Mode.ALWAYS,
    val edgeOn: Boolean = true,
    val edgeStyle: EdgeStyle = EdgeStyle.PULSE,
    val edgeThickness: Float = 6f,
    val edgeSpeed: Float = 1f,
    val edgeDuration: Int = 8,
    val edgeColor: Int = 0xFF00E5FF.toInt(),
    val brightness: Float = 0.3f,
    val autoAmbient: Boolean = false,
    val nightDim: Boolean = true,
    val pixelShift: Boolean = true,
    val timeoutSec: Int = 0,
    val pocketMode: Boolean = true,
    val scheduleAll: Boolean = true,
    val startMin: Int = 1260,
    val endMin: Int = 420,
    val batteryCutoff: Int = 10,
    val orient: Orient = Orient.PORTRAIT,
    val unlock: Unlock = Unlock.DOUBLE_TAP,
    val doubleTapSleep: Boolean = true
) {
    fun toJson(): String = JSONObject().apply {
        put("enabled", enabled); put("clockStyle", clockStyle.name); put("weight", weight.name)
        put("scale", scale.toDouble()); put("align", align.name); put("use24h", use24h)
        put("showSeconds", showSeconds); put("tz2", tz2); put("color", color); put("gradient", gradient)
        put("gradientEnd", gradientEnd); put("dynamicAccent", dynamicAccent); put("dateFmt", dateFmt.name)
        put("battery", battery.name); put("notif", notif.name); put("nowPlaying", nowPlaying)
        put("signature", signature); put("sigSize", sigSize.toDouble()); put("sigOpacity", sigOpacity.toDouble())
        put("stickerPath", stickerPath); put("stickerCircle", stickerCircle); put("stickerTint", stickerTint)
        put("mode", mode.name); put("edgeOn", edgeOn); put("edgeStyle", edgeStyle.name)
        put("edgeThickness", edgeThickness.toDouble()); put("edgeSpeed", edgeSpeed.toDouble())
        put("edgeDuration", edgeDuration); put("edgeColor", edgeColor); put("brightness", brightness.toDouble())
        put("autoAmbient", autoAmbient); put("nightDim", nightDim); put("pixelShift", pixelShift)
        put("timeoutSec", timeoutSec); put("pocketMode", pocketMode); put("scheduleAll", scheduleAll)
        put("startMin", startMin); put("endMin", endMin); put("batteryCutoff", batteryCutoff)
        put("orient", orient.name); put("unlock", unlock.name); put("doubleTapSleep", doubleTapSleep)
    }.toString()

    companion object {
        fun fromJson(s: String?): AodConfig {
            val d = AodConfig()
            if (s == null) return d
            return try {
                val j = JSONObject(s)
                AodConfig(
                    enabled = j.optBoolean("enabled", d.enabled), clockStyle = j.en("clockStyle", d.clockStyle),
                    weight = j.en("weight", d.weight), scale = j.f("scale", d.scale), align = j.en("align", d.align),
                    use24h = j.optBoolean("use24h", d.use24h), showSeconds = j.optBoolean("showSeconds", d.showSeconds),
                    tz2 = j.optString("tz2", d.tz2), color = j.optInt("color", d.color),
                    gradient = j.optBoolean("gradient", d.gradient), gradientEnd = j.optInt("gradientEnd", d.gradientEnd),
                    dynamicAccent = j.optBoolean("dynamicAccent", d.dynamicAccent), dateFmt = j.en("dateFmt", d.dateFmt),
                    battery = j.en("battery", d.battery), notif = j.en("notif", d.notif),
                    nowPlaying = j.optBoolean("nowPlaying", d.nowPlaying), signature = j.optString("signature", d.signature),
                    sigSize = j.f("sigSize", d.sigSize), sigOpacity = j.f("sigOpacity", d.sigOpacity),
                    stickerPath = j.optString("stickerPath", d.stickerPath),
                    stickerCircle = j.optBoolean("stickerCircle", d.stickerCircle),
                    stickerTint = j.optBoolean("stickerTint", d.stickerTint), mode = j.en("mode", d.mode),
                    edgeOn = j.optBoolean("edgeOn", d.edgeOn), edgeStyle = j.en("edgeStyle", d.edgeStyle),
                    edgeThickness = j.f("edgeThickness", d.edgeThickness), edgeSpeed = j.f("edgeSpeed", d.edgeSpeed),
                    edgeDuration = j.optInt("edgeDuration", d.edgeDuration), edgeColor = j.optInt("edgeColor", d.edgeColor),
                    brightness = j.f("brightness", d.brightness), autoAmbient = j.optBoolean("autoAmbient", d.autoAmbient),
                    nightDim = j.optBoolean("nightDim", d.nightDim), pixelShift = j.optBoolean("pixelShift", d.pixelShift),
                    timeoutSec = j.optInt("timeoutSec", d.timeoutSec), pocketMode = j.optBoolean("pocketMode", d.pocketMode),
                    scheduleAll = j.optBoolean("scheduleAll", d.scheduleAll), startMin = j.optInt("startMin", d.startMin),
                    endMin = j.optInt("endMin", d.endMin), batteryCutoff = j.optInt("batteryCutoff", d.batteryCutoff),
                    orient = j.en("orient", d.orient), unlock = j.en("unlock", d.unlock),
                    doubleTapSleep = j.optBoolean("doubleTapSleep", d.doubleTapSleep)
                )
            } catch (e: Exception) { d }
        }
    }
}

private inline fun <reified E : Enum<E>> JSONObject.en(k: String, d: E): E =
    try { enumValueOf<E>(getString(k)) } catch (e: Exception) { d }

private fun JSONObject.f(k: String, d: Float): Float = optDouble(k, d.toDouble()).toFloat()

/** Shared runtime state between the notification listener, service and AOD activity. */
object AodState {
    @Volatile var showing = false
    @Volatile var userSleep = false
    val packages = MutableStateFlow<List<String>>(emptyList())
    val count = MutableStateFlow(0)
    val track = MutableStateFlow<Pair<String, String>?>(null)
    val pulse = MutableStateFlow(0)
}

object AodRules {
    fun allowed(c: AodConfig, battery: Int, charging: Boolean, minuteOfDay: Int): Boolean {
        if (!c.enabled) return false
        if (c.mode == Mode.CHARGING && !charging) return false
        if (c.batteryCutoff > 0 && battery < c.batteryCutoff && !charging) return false
        if (!c.scheduleAll) {
            val s = c.startMin; val e = c.endMin
            val inside = if (s <= e) minuteOfDay in s until e else (minuteOfDay >= s || minuteOfDay < e)
            if (!inside) return false
        }
        return true
    }
}

fun isNightHour(h: Int) = h >= 22 || h < 6

fun batteryFrom(i: Intent?): Pair<Int, Boolean> {
    val l = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 50) ?: 50
    val s = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val p = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    return (l * 100 / s.coerceAtLeast(1)) to (p != 0)
}

fun batteryInfo(c: Context): Pair<Int, Boolean> =
    batteryFrom(c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
