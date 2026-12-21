package dev.personal.sovago.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import dev.personal.sovago.voicealert.AudioMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Service `location` giữ GPS + cảnh báo + overlay chạy nền ổn định.
 */
class NavAlertService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlay: FloatingAlertOverlay? = null
    private var observerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        overlay = FloatingAlertOverlay(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                OverlayBridge.onStopRequested?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                OverlayBridge.onToggleMute?.invoke()
                return START_STICKY
            }
            ACTION_SHOW_OVERLAY -> {
                if (Settings.canDrawOverlays(this)) overlay?.show()
            }
            ACTION_HIDE_OVERLAY -> {
                overlay?.hide()
            }
        }

        val notif = buildNotification(OverlayBridge.snapshot.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (intent?.getBooleanExtra(EXTRA_SHOW_OVERLAY, true) != false && Settings.canDrawOverlays(this)) {
            overlay?.show()
        }

        if (observerJob == null) {
            observerJob = serviceScope.launch {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                OverlayBridge.snapshot.collectLatest { snap ->
                    overlay?.render(snap)
                    nm.notify(NOTIF_ID, buildNotification(snap))
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        observerJob = null
        overlay?.hide()
        overlay = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SOVA Go Dẫn đường & Cảnh báo",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Hiển thị tốc độ và cảnh báo chạy nền"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(snap: OverlaySnapshot): Notification {
        val limitText = snap.limitKmh?.toString() ?: "--"
        val title = "${snap.speedKmh} km/h  |  Giới hạn: $limitText"
        val text = snap.upcomingTitle?.let {
            "$it (${snap.upcomingDistanceMeters ?: 0} m)"
        } ?: snap.nextTurnText ?: "Đang theo dõi tốc độ & cảnh báo (${snap.profile.displayNameVi})"

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NavAlertService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val muteIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, NavAlertService::class.java).setAction(ACTION_TOGGLE_MUTE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val muteLabel = if (snap.audioMode == AudioMode.SILENT) "Bật tiếng" else "Tắt tiếng"

        val contentIntent = OverlayBridge.openAppClassName?.let { cls ->
            val appIntent = Intent().setClassName(packageName, cls)
            PendingIntent.getActivity(
                this,
                0,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(0, muteLabel, muteIntent)
            .addAction(0, "Dừng", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "sova_nav_alert_fg"
        private const val NOTIF_ID = 1001

        const val ACTION_START = "dev.personal.sovago.ACTION_START"
        const val ACTION_STOP = "dev.personal.sovago.ACTION_STOP"
        const val ACTION_TOGGLE_MUTE = "dev.personal.sovago.ACTION_TOGGLE_MUTE"
        const val ACTION_SHOW_OVERLAY = "dev.personal.sovago.ACTION_SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "dev.personal.sovago.ACTION_HIDE_OVERLAY"
        const val EXTRA_SHOW_OVERLAY = "show_overlay"

        fun start(context: Context, showOverlay: Boolean) {
            val intent = Intent(context, NavAlertService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SHOW_OVERLAY, showOverlay)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, NavAlertService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun setOverlayVisible(context: Context, visible: Boolean) {
            val intent = Intent(context, NavAlertService::class.java).apply {
                action = if (visible) ACTION_SHOW_OVERLAY else ACTION_HIDE_OVERLAY
            }
            context.startService(intent)
        }
    }
}
