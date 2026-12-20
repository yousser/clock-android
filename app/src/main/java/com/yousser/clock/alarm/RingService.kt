package com.yousser.clock.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.yousser.clock.R
import com.yousser.clock.data.Store
import com.yousser.clock.ui.MainActivity

/**
 * Plays the ringtone and vibrates while an alarm or timer rings. Runs in the foreground so the
 * sound keeps playing when the app is closed. Stops itself after the silence delay in settings.
 */
class RingService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (action == ACTION_MUTE) {
            handler.removeCallbacks(riseRunnable)
            player?.setVolume(0f, 0f)
            return START_NOT_STICKY
        }
        val kind = intent?.getStringExtra(EXTRA_KIND) ?: KIND_ALARM
        val id = intent?.getIntExtra(EXTRA_ID, -1) ?: -1
        val snooze = intent?.getBooleanExtra(Scheduler.EXTRA_SNOOZE, false) ?: false

        val notification = buildNotification(kind, id)
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification,
            if (Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )

        // Start the sound only once per ring; a snooze or repeat restarts it.
        startSound(kind, id)
        startVibration(kind, id)
        if (player == null) {
            // No tone could play at all: a notification with the system alarm sound takes over.
            postFallback(this, kind, id)
            stopSelf()
            return START_NOT_STICKY
        }

        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, Store.silenceMinutes(this) * 60_000L)
        return START_NOT_STICKY
    }

    private fun ringUri(kind: String, id: Int): Uri {
        if (kind == KIND_ALARM) {
            if (id >= 0) Store.alarm(this, id)?.ringtone?.let { return Uri.parse(it) }
            Store.alarmRingtone(this)?.let { return Uri.parse(it) }
        } else {
            Store.timerRingtone(this)?.let { return Uri.parse(it) }
        }
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    }

    private var riseStep = 0
    private val riseRunnable = object : Runnable {
        override fun run() {
            val p = player ?: return
            val target = Store.ringVolumePercent(this@RingService) / 100f
            val v = AlarmMath.risingVolume(riseStep, RISE_STEPS, target)
            p.setVolume(v, v)
            if (riseStep < RISE_STEPS) {
                riseStep++
                handler.postDelayed(this, RISE_STEP_MS)
            }
        }
    }

    /**
     * Starts the looping tone. The chosen tone comes first; if it cannot be opened (for example a
     * file that was removed), the system alarm tone and then the system ringtone are tried.
     */
    private fun startSound(kind: String, id: Int) {
        stopSound()
        val candidates = listOf<Uri?>(
            ringUri(kind, id),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ).filterNotNull().distinct()
        for (uri in candidates) {
            val mp = openPlayer(uri) ?: continue
            player = mp
            handler.removeCallbacks(riseRunnable)
            riseStep = 0
            if (Store.risingVolumeOn(this)) {
                riseRunnable.run()
            } else {
                val v = Store.ringVolumePercent(this) / 100f
                mp.setVolume(v, v)
            }
            return
        }
    }

    /** Returns a started player for [uri], or null (the player is released again). */
    private fun openPlayer(uri: Uri): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            mp
        } catch (e: Exception) {
            mp.release()
            null
        }
    }

    private fun startVibration(kind: String, id: Int) {
        if (!Store.vibrateOn(this)) return
        val vibrate = if (kind == KIND_ALARM && id >= 0) Store.alarm(this, id)?.vibrate ?: true else true
        if (!vibrate) return
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 800, 600)
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(pattern, 0)
        }
    }

    private fun stopSound() {
        handler.removeCallbacks(riseRunnable)
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        player?.release()
        player = null
    }

    private fun buildNotification(kind: String, id: Int): Notification {
        val openIntent = Intent(this, RingActivity::class.java)
            .putExtra(EXTRA_KIND, kind)
            .putExtra(EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val fullScreen = PendingIntent.getActivity(
            this, NOTIFICATION_ID, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (kind == KIND_TIMER) "انتهى المؤقت" else "المنبه يرن"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("اضغط لإيقاف الرنين")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .addAction(0, "إيقاف", stop)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        stopSound()
        if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        } else {
            @Suppress("DEPRECATION")
            (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel()
        }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "ring"
        /** Channel for the fallback notification; it carries the system alarm sound. */
        const val CHANNEL_FALLBACK = "ring_fallback"
        const val ACTION_STOP = "com.yousser.clock.action.STOP_RING"
        const val ACTION_MUTE = "com.yousser.clock.action.MUTE_RING"
        private const val RISE_STEPS = 10
        private const val RISE_STEP_MS = 3_000L
        const val EXTRA_KIND = "kind"
        const val EXTRA_ID = "ring_id"
        const val KIND_ALARM = "alarm"
        const val KIND_TIMER = "timer"
        const val NOTIFICATION_ID = 77

        /** Creates the notification channels. Call once when the app starts. */
        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "المنبه والمؤقت", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "تنبيهات رنين المنبه والمؤقت"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_FALLBACK, "رنين بديل", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "يظهر عندما لا يمكن تشغيل نغمة المنبه"
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    enableVibration(true)
                }
            )
        }

        /** A timer that ended while its alarm was lost: a quiet notice that opens the app. */
        fun postTimerEnded(context: Context) {
            val open = PendingIntent.getActivity(
                context, NOTIFICATION_ID + 1, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, CHANNEL_FALLBACK)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("انتهى المؤقت")
                .setContentText("انتهى المؤقت أثناء إغلاق التطبيق أو إعادة تشغيل الهاتف")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID + 1, n)
        }

        /** Used when a ring cannot play in the foreground service: a full-screen notification with sound. */
        fun postFallback(context: Context, kind: String, id: Int) {
            val openIntent = Intent(context, RingActivity::class.java)
                .putExtra(EXTRA_KIND, kind)
                .putExtra(EXTRA_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = PendingIntent.getActivity(
                context, NOTIFICATION_ID, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, CHANNEL_FALLBACK)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (kind == KIND_TIMER) "انتهى المؤقت" else "المنبه يرن")
                .setContentText("اضغط لإيقاف الرنين")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
        }
    }
}
