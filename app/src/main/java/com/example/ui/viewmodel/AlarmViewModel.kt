package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AlarmaVerdeApp
import com.example.alarm.ActiveAlarmState
import com.example.alarm.AlarmPlaybackState
import com.example.alarm.AlarmScheduler
import com.example.alarm.AlarmService
import com.example.data.AlarmEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NextAlarmSummary(
    val alarm: AlarmEntity,
    val triggerMillis: Long,
    val countdownText: String
)

class AlarmViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AlarmaVerdeApp
    private val repository = app.repository
    private val scheduler = app.alarmScheduler

    val alarms: StateFlow<List<AlarmEntity>> = repository.allAlarms
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeRingingAlarm: StateFlow<ActiveAlarmState?> = AlarmPlaybackState.activeAlarm

    private val _exactAlarmGranted = MutableStateFlow(scheduler.canScheduleExactAlarms())
    val exactAlarmGranted: StateFlow<Boolean> = _exactAlarmGranted.asStateFlow()

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(15_000L)
        }
    }

    val nextAlarmSummary: StateFlow<NextAlarmSummary?> = combine(alarms, tickerFlow) { list, now ->
        list.filter { it.isEnabled }
            .map { alarm ->
                val trigger = AlarmScheduler.computeNextTriggerMillis(alarm, now)
                alarm to trigger
            }
            .minByOrNull { it.second }
            ?.let { (alarm, trigger) ->
                NextAlarmSummary(
                    alarm = alarm,
                    triggerMillis = trigger,
                    countdownText = AlarmScheduler.formatTimeUntil(trigger, now)
                )
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    fun refreshExactAlarmStatus() {
        _exactAlarmGranted.value = scheduler.canScheduleExactAlarms()
    }

    fun toggleAlarm(alarm: AlarmEntity, enabled: Boolean, onScheduledMessage: (String) -> Unit) {
        viewModelScope.launch {
            val updated = alarm.copy(isEnabled = enabled)
            repository.upsertAlarm(updated)
            if (enabled) {
                val triggerMillis = scheduler.schedule(updated)
                if (triggerMillis != null) {
                    val countdown = AlarmScheduler.formatTimeUntil(triggerMillis)
                    onScheduledMessage("Alarma activada para dentro de $countdown")
                }
            } else {
                scheduler.cancel(alarm.id)
                onScheduledMessage("Alarma desactivada")
            }
        }
    }

    fun deleteAlarm(alarm: AlarmEntity) {
        viewModelScope.launch {
            scheduler.cancel(alarm.id)
            repository.deleteAlarmById(alarm.id)
        }
    }

    fun testAlarm(alarm: AlarmEntity) {
        val intent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_TEST_ALARM
            putExtra(AlarmService.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmService.EXTRA_LABEL, alarm.label.ifBlank { "Prueba de alarma" })
            putExtra(AlarmService.EXTRA_MEDIA_TYPE, alarm.mediaType)
            putExtra(AlarmService.EXTRA_SOUND_PATH, alarm.soundFilePath)
            putExtra(AlarmService.EXTRA_SOUND_TITLE, alarm.soundTitle)
            putExtra(AlarmService.EXTRA_VOLUME_PERCENT, alarm.volumePercent)
            putExtra(AlarmService.EXTRA_FADE_IN_SECONDS, 2)
            putExtra(AlarmService.EXTRA_VIBRATE, alarm.vibrate)
            putExtra(AlarmService.EXTRA_SNOOZE_MINUTES, alarm.snoozeMinutes)
            putExtra(AlarmService.EXTRA_IS_TEST, true)
        }
        ContextCompat.startForegroundService(app, intent)
    }

    fun stopActiveAlarm() {
        app.startService(
            Intent(app, AlarmService::class.java).apply {
                action = AlarmService.ACTION_DISMISS
            }
        )
    }
}
