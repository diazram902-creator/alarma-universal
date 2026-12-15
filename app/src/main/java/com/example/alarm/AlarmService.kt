package com.example.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.AlarmaVerdeApp
import com.example.R
import com.example.data.AlarmEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var fadeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null

    private var currentAlarmId: Int = -1
    private var currentLabel: String = ""
    private var currentMediaType: String = AlarmEntity.MEDIA_TYPE_DEFAULT
    private var currentSoundPath: String? = null
    private var currentSoundTitle: String = AlarmEntity.DEFAULT_SOUND_TITLE
    private var currentVolumePercent: Int = 85
    private var currentFadeInSeconds: Int = 10
    private var currentVibrate: Boolean = true
    private var currentSnoozeMinutes: Int = 10
    private var currentIsTest: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                snoozeAlarmAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_ALARM, ACTION_TEST_ALARM -> {
                currentIsTest = intent.action == ACTION_TEST_ALARM || intent.getBooleanExtra(EXTRA_IS_TEST, false)
                currentAlarmId = intent.getIntExtra(EXTRA_ALARM_ID, -1)
                currentLabel = intent.getStringExtra(EXTRA_LABEL).orEmpty()
                currentSoundPath = intent.getStringExtra(EXTRA_SOUND_PATH)
                currentMediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE)
                    ?: if (!currentSoundPath.isNullOrBlank()) AlarmEntity.MEDIA_TYPE_MP3 else AlarmEntity.MEDIA_TYPE_DEFAULT
                currentSoundTitle = intent.getStringExtra(EXTRA_SOUND_TITLE)
                    ?.takeIf { it.isNotBlank() } ?: AlarmEntity.DEFAULT_SOUND_TITLE
                currentVolumePercent = intent.getIntExtra(EXTRA_VOLUME_PERCENT, 85)
                currentFadeInSeconds = intent.getIntExtra(EXTRA_FADE_IN_SECONDS, 10)
                currentVibrate = intent.getBooleanExtra(EXTRA_VIBRATE, true)
                currentSnoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 10)
                val isSnoozeTrigger = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)

                val notification = buildNotification()
                startForeground(NOTIFICATION_ID, notification)
                acquireWakeLock()

                val timeNow = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                AlarmPlaybackState.setRinging(
                    ActiveAlarmState(
                        alarmId = currentAlarmId,
                        timeText = timeNow,
                        label = currentLabel.ifBlank { "Alarma activa" },
                        mediaType = currentMediaType,
                        mediaFilePath = currentSoundPath,
                        soundTitle = currentSoundTitle,
                        snoozeMinutes = currentSnoozeMinutes,
                        isTest = currentIsTest
                    )
                )

                startPlayback()
                if (currentVibrate) startVibration()

                val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
                runCatching { startActivity(fullScreenIntent) }

                if (!currentIsTest && !isSnoozeTrigger && currentAlarmId > 0) {
                    rescheduleOrDisableAlarm(currentAlarmId)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun rescheduleOrDisableAlarm(alarmId: Int) {
        val app = applicationContext as AlarmaVerdeApp
        serviceScope.launch(Dispatchers.IO) {
            val alarm = app.repository.getAlarmById(alarmId) ?: return@launch
            if (alarm.repeatDaysMask == 0) {
                app.repository.setAlarmEnabled(alarmId, false)
                app.alarmScheduler.cancel(alarmId)
            } else if (alarm.isEnabled) {
                app.alarmScheduler.schedule(alarm)
            }
        }
    }

    private fun buildNotification(): Notification {
        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            2001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, AlarmService::class.java).apply {
            action = ACTION_DISMISS
        }
        val dismissPending = PendingIntent.getService(
            this,
            2002,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AlarmService::class.java).apply {
            action = ACTION_SNOOZE
        }
        val snoozePending = PendingIntent.getService(
            this,
            2003,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = currentLabel.ifBlank { getString(R.string.alarm_ringing_title) }
        val prefix = when (currentMediaType) {
            AlarmEntity.MEDIA_TYPE_VIDEO -> "Video"
            AlarmEntity.MEDIA_TYPE_MP3 -> "MP3"
            else -> "Tono"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("$prefix: $currentSoundTitle")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(0, "${getString(R.string.action_snooze)} (${currentSnoozeMinutes}m)", snoozePending)
            .addAction(0, getString(R.string.action_dismiss), dismissPending)
            .build()
    }

    private fun startPlayback() {
        stopPlayback()
        val targetVolume = (currentVolumePercent.coerceIn(10, 100)) / 100f
        val initialVolume = if (currentFadeInSeconds > 0) 0.05f else targetVolume

        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            isLooping = true
            setVolume(initialVolume, initialVolume)
        }

        val startedCustom = try {
            val path = currentSoundPath
            if (!path.isNullOrBlank() && File(path).exists()) {
                player.setDataSource(path)
                player.prepare()
                player.start()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }

        if (!startedCustom) {
            try {
                player.reset()
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                player.isLooping = true
                player.setVolume(initialVolume, initialVolume)
                val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (defaultUri != null) {
                    player.setDataSource(this, defaultUri)
                    player.prepare()
                    player.start()
                }
            } catch (_: Exception) {
                runCatching { player.release() }
                return
            }
        }

        mediaPlayer = player
        AlarmPlaybackState.setPositionProvider {
            runCatching { mediaPlayer?.currentPosition ?: 0 }.getOrDefault(0)
        }

        if (currentFadeInSeconds > 0) {
            fadeJob = serviceScope.launch {
                val steps = (currentFadeInSeconds * 4).coerceAtLeast(1)
                val stepDelayMs = 250L
                for (step in 1..steps) {
                    if (!isActive) break
                    val fraction = step.toFloat() / steps.toFloat()
                    val vol = (0.05f + (targetVolume - 0.05f) * fraction).coerceIn(0.05f, 1.0f)
                    runCatching { mediaPlayer?.setVolume(vol, vol) }
                    delay(stepDelayMs)
                }
            }
        }
    }

    private fun startVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = vib
        if (!vib.hasVibrator()) return

        val pattern = longArrayOf(0, 500, 400, 500, 800)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(pattern, 0)
        }
    }

    private fun stopPlayback() {
        AlarmPlaybackState.setPositionProvider(null)
        fadeJob?.cancel()
        fadeJob = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlarmaVerde::AlarmWakeLock").apply {
            setReferenceCounted(false)
            acquire(10 * 60 * 1000L)
        }
    }

    private fun snoozeAlarmAndSelf() {
        if (!currentIsTest && currentSnoozeMinutes > 0) {
            val app = applicationContext as AlarmaVerdeApp
            app.alarmScheduler.scheduleSnooze(
                alarmId = if (currentAlarmId > 0) currentAlarmId else 9999,
                label = currentLabel,
                mediaType = currentMediaType,
                soundFilePath = currentSoundPath,
                soundTitle = currentSoundTitle,
                volumePercent = currentVolumePercent,
                fadeInSeconds = currentFadeInSeconds,
                vibrate = currentVibrate,
                snoozeMinutes = currentSnoozeMinutes
            )
        }
        stopAlarmAndSelf()
    }

    private fun stopAlarmAndSelf() {
        stopPlayback()
        AlarmPlaybackState.setRinging(null)
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlayback()
        AlarmPlaybackState.setRinging(null)
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "alarm_ringing_channel"
        const val NOTIFICATION_ID = 7001

        const val ACTION_START_ALARM = "com.example.alarm.ACTION_START_ALARM"
        const val ACTION_TEST_ALARM = "com.example.alarm.ACTION_TEST_ALARM"
        const val ACTION_DISMISS = "com.example.alarm.ACTION_DISMISS"
        const val ACTION_SNOOZE = "com.example.alarm.ACTION_SNOOZE"

        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_MEDIA_TYPE = "extra_media_type"
        const val EXTRA_SOUND_PATH = "extra_sound_path"
        const val EXTRA_SOUND_TITLE = "extra_sound_title"
        const val EXTRA_VOLUME_PERCENT = "extra_volume_percent"
        const val EXTRA_FADE_IN_SECONDS = "extra_fade_in_seconds"
        const val EXTRA_VIBRATE = "extra_vibrate"
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_IS_TEST = "extra_is_test"
    }
}
