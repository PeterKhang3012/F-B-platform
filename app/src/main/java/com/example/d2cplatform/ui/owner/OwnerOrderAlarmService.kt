package com.example.d2cplatform.ui.owner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import com.example.d2cplatform.data.remote.objects
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Monitors new orders while the owner session remains open. */
class OwnerOrderAlarmService : Service() {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var ringing = false
    private var player: MediaPlayer? = null
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_NOT_STICKY
        val url = intent?.getStringExtra("url")
        val token = intent?.getStringExtra("token")
        if (url == null || token.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        started = true
        startForeground(42, notification(false))
        val api = if (intent.getBooleanExtra("offline", false)) MockOwnerApi() else OwnerApi(url)
        api.token = token
        worker.scheduleWithFixedDelay({
            try {
                val pending = api.request("/owner/dashboard").optJSONArray("orders").objects().any {
                    it.optString("status") in listOf("PENDING", "PLACED")
                }
                main.post { updateAlarm(pending) }
            } catch (error: OwnerApiError) {
                if (error.status == 401) stopSelf()
            } catch (_: java.io.IOException) {
                // Keep the last known order state during a transient connection failure.
            } catch (_: org.json.JSONException) {
                // Retry the next poll if the dashboard response was malformed.
            }
        }, 0, 3, TimeUnit.SECONDS)
        return START_NOT_STICKY
    }

    private fun updateAlarm(pending: Boolean) {
        if (!started || pending == ringing) return
        ringing = pending
        if (pending) playAlarm() else stopAlarm()
        getSystemService(NotificationManager::class.java).notify(42, notification(pending))
    }

    private fun stopAlarm() {
        player?.release()
        player = null
    }

    private fun playAlarm() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return
        val media = MediaPlayer()
        player = media
        try {
            media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            media.setDataSource(this, uri)
            media.isLooping = true
            media.setOnPreparedListener { it.start() }
            media.setOnErrorListener { failed, _, _ ->
                failed.release()
                if (player === failed) player = null
                true
            }
            media.prepareAsync()
        } catch (_: java.io.IOException) {
            media.release()
            player = null
        }
    }

    private fun notification(pending: Boolean): Notification {
        val channel = "owner_order_alarm"
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "Chuông đơn mới", NotificationManager.IMPORTANCE_LOW),
            )
            Notification.Builder(this, channel)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val open = Intent(this, OwnerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (pending) "Quán có đơn mới" else "Đang theo dõi đơn mới")
            .setContentText(if (pending) "Mở màn hình Chủ quán để xử lý đơn." else "Chuông sẽ reo khi có đơn chờ xác nhận.")
            .setOngoing(true)
            .apply {
                setContentIntent(
                    PendingIntent.getActivity(this@OwnerOrderAlarmService, 0, open, PendingIntent.FLAG_IMMUTABLE),
                )
            }.build()
    }

    override fun onDestroy() {
        started = false
        worker.shutdownNow()
        main.removeCallbacksAndMessages(null)
        stopAlarm()
        super.onDestroy()
    }
}
