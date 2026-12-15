package com.aether.aod

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.runBlocking

class ScreenStateReceiver(private val onEvent: (String) -> Unit) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { intent.action?.let(onEvent) }
    companion object {
        const val ACTION_NOTIF = "com.aether.aod.NOTIF"
        const val ACTION_FINISH = "com.aether.aod.FINISH"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val c = runBlocking { AodPreferencesRepository(context.applicationContext).current() }
        if (c.enabled) ContextCompat.startForegroundService(context, Intent(context, AodForegroundService::class.java))
    }
}
