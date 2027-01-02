package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "WakeWordFgs"
private const val CHANNEL_ID = "assistente_voice_standby"
private const val NOTIFICATION_ID = 2027

/**
 * Android 14+ compliant foreground microphone service.
 *
 * Displays a persistent low-priority notification while active listening is authorized,
 * offers a direct "Parar escuta" button, and shuts down immediately if permission is
 * revoked or Android denies foreground microphone execution.
 */
class WakeWordForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForegroundCleanly()
                onStopRequestedByNotification?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_STATUS -> {
                val statusLabel = intent.getStringExtra(EXTRA_STATUS_LABEL) ?: "Aguardando \"ASSISTENTE\""
                if (_isRunning.value) {
                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(NOTIFICATION_ID, buildNotification(statusLabel))
                }
                return START_NOT_STICKY
            }
        }

        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "Refusing to start microphone FGS without RECORD_AUDIO")
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        val statusLabel = intent?.getStringExtra(EXTRA_STATUS_LABEL) ?: "Aguardando \"ASSISTENTE\""
        val notification = buildNotification(statusLabel)

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            _isRunning.value = true
            START_NOT_STICKY
        } catch (e: Exception) {
            Log.w(TAG, "Android blocked microphone foreground service start", e)
            _isRunning.value = false
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        stopForegroundCleanly()
        super.onDestroy()
    }

    private fun stopForegroundCleanly() {
        _isRunning.value = false
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Escuta ativa de voz",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Indica quando o microfone está aguardando a palavra ASSISTENTE."
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusLabel: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_mic)
            .setContentTitle("ASSISTENTE — Escuta ativa")
            .setContentText(statusLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(0, "Parar escuta", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.voice.ACTION_START_WAKE_SERVICE"
        const val ACTION_STOP = "com.example.voice.ACTION_STOP_WAKE_SERVICE"
        const val ACTION_UPDATE_STATUS = "com.example.voice.ACTION_UPDATE_WAKE_STATUS"
        const val EXTRA_STATUS_LABEL = "extra_status_label"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        @Volatile
        var onStopRequestedByNotification: (() -> Unit)? = null

        fun start(context: Context, statusLabel: String = "Aguardando \"ASSISTENTE\""): Boolean {
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!hasMic) return false
            return runCatching {
                val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_STATUS_LABEL, statusLabel)
                }
                ContextCompat.startForegroundService(context, intent)
                true
            }.onFailure { e ->
                Log.w(TAG, "Unable to start WakeWordForegroundService", e)
            }.getOrDefault(false)
        }

        fun updateStatus(context: Context, statusLabel: String) {
            if (!_isRunning.value) return
            runCatching {
                val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                    action = ACTION_UPDATE_STATUS
                    putExtra(EXTRA_STATUS_LABEL, statusLabel)
                }
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            }
            _isRunning.value = false
        }
    }
}
