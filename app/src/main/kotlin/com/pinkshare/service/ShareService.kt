package com.pinkshare.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.pinkshare.MainActivity
import com.pinkshare.PinkShareApp
import com.pinkshare.R
import com.pinkshare.data.ShareController
import com.pinkshare.data.ShareState
import com.pinkshare.model.SharedFile
import kotlinx.coroutines.launch

class ShareService : LifecycleService() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val controller: ShareController by lazy { (application as PinkShareApp).controller }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        lifecycleScope.launch {
            controller.state.collect { state -> updateNotification(state, controller.files.value) }
        }
        lifecycleScope.launch {
            controller.files.collect { files -> updateNotification(controller.state.value, files) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            controller.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(controller.state.value, controller.files.value), type)
        acquireLock()
        return START_STICKY
    }

    override fun onDestroy() {
        releaseLock()
        super.onDestroy()
    }

    private fun updateNotification(state: ShareState, files: List<SharedFile>) {
        if (!state.running && !state.starting) return
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, buildNotification(state, files))
        }
    }

    private fun buildNotification(state: ShareState, files: List<SharedFile>): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, ShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val url = state.primaryUrl?.url
        val text = when {
            state.starting -> "正在启动本地服务…"
            url != null -> url
            state.running -> "未检测到局域网地址"
            else -> "分享已暂停"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (state.running) "PinkShare 正在分享" else "PinkShare")
            .setContentText(text)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$text\n共 ${files.size} 个文件 · 同网络设备用浏览器打开即可下载")
            )
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(R.drawable.ic_notification, "停止分享", stop)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "分享服务", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "显示局域网分享地址与状态"
                    setShowBadge(false)
                }
            )
        }
    }

    private fun acquireLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val power = getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PinkShare::ShareServer").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    companion object {
        const val ACTION_STOP = "com.pinkshare.action.STOP"
        private const val CHANNEL_ID = "share_service"
        private const val NOTIFICATION_ID = 1001
    }
}
