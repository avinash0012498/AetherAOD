package com.aether.aod

import android.content.ComponentName
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class AodNotificationListener : NotificationListenerService() {
    private var controllers: List<MediaController> = emptyList()
    private val cb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = pushMedia()
        override fun onMetadataChanged(metadata: MediaMetadata?) = pushMedia()
    }

    override fun onListenerConnected() { refresh(); bindMedia() }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        refresh()
        if (!sbn.isOngoing) {
            AodState.pulse.value += 1
            sendBroadcast(Intent(ScreenStateReceiver.ACTION_NOTIF).setPackage(packageName))
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) = refresh()

    private fun refresh() {
        val l = try { activeNotifications?.filter { it.isClearable }.orEmpty() } catch (e: Exception) { emptyList() }
        AodState.count.value = l.size
        AodState.packages.value = l.map { it.packageName }.distinct()
    }

    private fun bindMedia() {
        try {
            val msm = getSystemService(MediaSessionManager::class.java)
            val cn = ComponentName(this, AodNotificationListener::class.java)
            msm.addOnActiveSessionsChangedListener({ setControllers(it) }, cn)
            setControllers(msm.getActiveSessions(cn))
        } catch (e: Exception) { }
    }

    private fun setControllers(l: List<MediaController>?) {
        controllers.forEach { it.unregisterCallback(cb) }
        controllers = l.orEmpty()
        controllers.forEach { it.registerCallback(cb) }
        pushMedia()
    }

    private fun pushMedia() {
        val m = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }?.metadata
        AodState.track.value = if (m == null) null
        else m.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty() to m.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
    }
}
