package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.AlarmEntity
import java.util.Calendar
import java.util.concurrent.TimeUnit

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedule(alarm: AlarmEntity): Long? {
        if (!alarm.isEnabled) {
            cancel(alarm.id)
            return null
        }
        val triggerAtMillis = computeNextTriggerMillis(alarm)
        val pendingIntent = buildAlarmPendingIntent(alarm)

        if (canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(
                context,
                alarm.id,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            alarmManager.setAlarmClock(info, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
        return triggerAtMillis
    }

    fun scheduleSnooze(
        alarmId: Int,
        label: String,
        mediaType: String,
        soundFilePath: String?,
        soundTitle: String,
        volumePercent: Int,
        fadeInSeconds: Int,
        vibrate: Boolean,
        snoozeMinutes: Int
    ): Long {
        val triggerAtMillis = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(snoozeMinutes.toLong())
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(AlarmService.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmService.EXTRA_LABEL, label.ifBlank { "Alarma pospuesta" })
            putExtra(AlarmService.EXTRA_MEDIA_TYPE, mediaType)
            putExtra(AlarmService.EXTRA_SOUND_PATH, soundFilePath)
            putExtra(AlarmService.EXTRA_SOUND_TITLE, soundTitle)
            putExtra(AlarmService.EXTRA_VOLUME_PERCENT, volumePercent)
            putExtra(AlarmService.EXTRA_FADE_IN_SECONDS, fadeInSeconds)
            putExtra(AlarmService.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmService.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(AlarmService.EXTRA_IS_SNOOZE, true)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_OFFSET + alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(
                context,
                alarmId,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
        return triggerAtMillis
    }

    fun cancel(alarmId: Int) {
        val mainIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
        }
        val mainPending = PendingIntent.getBroadcast(
            context,
            alarmId,
            mainIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (mainPending != null) {
            alarmManager.cancel(mainPending)
            mainPending.cancel()
        }

        val snoozePending = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_OFFSET + alarmId,
            mainIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (snoozePending != null) {
            alarmManager.cancel(snoozePending)
            snoozePending.cancel()
        }
    }

    private fun buildAlarmPendingIntent(alarm: AlarmEntity): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(AlarmService.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmService.EXTRA_LABEL, alarm.label)
            putExtra(AlarmService.EXTRA_MEDIA_TYPE, alarm.mediaType)
            putExtra(AlarmService.EXTRA_SOUND_PATH, alarm.soundFilePath)
            putExtra(AlarmService.EXTRA_SOUND_TITLE, alarm.soundTitle)
            putExtra(AlarmService.EXTRA_VOLUME_PERCENT, alarm.volumePercent)
            putExtra(AlarmService.EXTRA_FADE_IN_SECONDS, alarm.fadeInSeconds)
            putExtra(AlarmService.EXTRA_VIBRATE, alarm.vibrate)
            putExtra(AlarmService.EXTRA_SNOOZE_MINUTES, alarm.snoozeMinutes)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val SNOOZE_REQUEST_OFFSET = 100_000

        fun computeNextTriggerMillis(
            alarm: AlarmEntity,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val candidate = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (alarm.repeatDaysMask == 0) {
                if (candidate.timeInMillis <= now.timeInMillis) {
                    candidate.add(Calendar.DAY_OF_YEAR, 1)
                }
                return candidate.timeInMillis
            }

            for (dayOffset in 0..7) {
                val check = (candidate.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                }
                if (check.timeInMillis <= now.timeInMillis) continue
                val dayOfWeek = check.get(Calendar.DAY_OF_WEEK)
                val index = AlarmEntity.DAY_CALENDAR_CONSTANTS.indexOf(dayOfWeek)
                if (index >= 0 && alarm.isDaySelected(index)) {
                    return check.timeInMillis
                }
            }
            return candidate.timeInMillis
        }

        fun formatTimeUntil(triggerMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
            val diff = (triggerMillis - nowMillis).coerceAtLeast(0L)
            val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(diff)
            val days = totalMinutes / (24 * 60)
            val hours = (totalMinutes % (24 * 60)) / 60
            val minutes = totalMinutes % 60

            return when {
                totalMinutes < 1 -> "menos de 1 min"
                days > 0 -> {
                    val dayWord = if (days == 1L) "día" else "días"
                    if (hours > 0) "$days $dayWord y $hours h" else "$days $dayWord"
                }
                hours > 0 && minutes > 0 -> "$hours h $minutes min"
                hours > 0 -> "$hours h"
                else -> "$minutes min"
            }
        }
    }
}
