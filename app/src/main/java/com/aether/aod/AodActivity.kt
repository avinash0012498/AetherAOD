package com.aether.aod

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.runBlocking
import java.time.LocalTime

class AodActivity : ComponentActivity(), SensorEventListener {
    private lateinit var cfg: AodConfig
    private lateinit var sm: SensorManager
    private val handler = Handler(Looper.getMainLooper())
    private val battery = mutableStateOf(100 to false)
    private var preview = false
    private var limitSec = 0
    private var ambient = 1f

    private val endRun = Runnable { end(true) }
    private val finishRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { end(i?.getBooleanExtra("sleep", true) ?: true) }
    }
    private val batRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { battery.value = batteryFrom(i) }
    }
    private val tick = object : Runnable {
        override fun run() {
            if (!preview) {
                val (b, c) = battery.value
                val n = LocalTime.now()
                if (!AodRules.allowed(cfg, b, c, n.hour * 60 + n.minute)) end(true)
            }
            applyBrightness(ambient)
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preview = intent.getBooleanExtra("preview", false)
        cfg = runBlocking { AodPreferencesRepository(applicationContext).current() }
        val duration = intent.getIntExtra("duration", 0)
        val base = AodState.pulse.value - if (intent.getBooleanExtra("glow", false)) 1 else 0

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let {
            it.hide(WindowInsetsCompat.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        requestedOrientation = when (cfg.orient) {
            Orient.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            Orient.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            Orient.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (!preview) AodState.showing = true
        sm = getSystemService(SensorManager::class.java)
        battery.value = batteryInfo(this)
        ContextCompat.registerReceiver(this, finishRx, IntentFilter(ScreenStateReceiver.ACTION_FINISH), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, batRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        registerSensors()

        limitSec = if (duration > 0) duration else cfg.timeoutSec
        if (!preview) resetTimer(limitSec)
        handler.post(tick)

        setContent {
            AetherTheme {
                val p by AodState.pulse.collectAsState()
                val pk by AodState.packages.collectAsState()
                val cnt by AodState.count.collectAsState()
                val tr by AodState.track.collectAsState()
                val b by battery
                AodCanvasScreen(
                    cfg = cfg,
                    live = AodLive(b.first, b.second, pk, cnt, tr?.first.orEmpty(), tr?.second.orEmpty(), p - base),
                    preview = preview,
                    onTap = { if (preview) end(false) else if (limitSec > 0) resetTimer(10) },
                    onDoubleTap = {
                        if (preview || cfg.unlock == Unlock.DOUBLE_TAP) unlock()
                        else if (cfg.doubleTapSleep) end(true)
                    },
                    onSwipeUp = { if (cfg.unlock == Unlock.SWIPE_UP) unlock() }
                )
            }
        }
    }

    private fun resetTimer(sec: Int) {
        handler.removeCallbacks(endRun)
        if (sec > 0) handler.postDelayed(endRun, sec * 1000L)
    }

    private fun end(sleep: Boolean) {
        if (sleep && !preview) AodState.userSleep = true
        if (!isFinishing) finish()
    }

    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { end(false) }
                override fun onDismissCancelled() { end(false) }
                override fun onDismissError() { end(false) }
            })
        } else end(false)
    }

    private fun applyBrightness(amb: Float) {
        ambient = amb
        var b = cfg.brightness
        if (cfg.autoAmbient) b *= amb
        if (cfg.nightDim && isNightHour(LocalTime.now().hour)) b = 0.02f
        window.attributes = window.attributes.apply { screenBrightness = b.coerceIn(0.01f, 1f) }
    }

    private fun registerSensors() {
        applyBrightness(1f)
        if (preview) return
        if (cfg.pocketMode) {
            sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
        if (cfg.autoAmbient) sm.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_PROXIMITY -> if (e.values[0] < e.sensor.maximumRange.coerceAtMost(5f)) end(true)
            Sensor.TYPE_ACCELEROMETER -> if (e.values[2] < -8.5f) end(true)
            Sensor.TYPE_LIGHT -> applyBrightness(((e.values[0] + 20f) / 500f).coerceIn(0.1f, 1f))
        }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (cfg.unlock == Unlock.VOLUME && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            unlock(); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        if (!preview) AodState.showing = false
        handler.removeCallbacksAndMessages(null)
        sm.unregisterListener(this)
        unregisterReceiver(finishRx); unregisterReceiver(batRx)
        super.onDestroy()
    }
}
