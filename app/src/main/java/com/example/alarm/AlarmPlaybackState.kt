package com.example.alarm

import com.example.data.AlarmEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveAlarmState(
    val alarmId: Int,
    val timeText: String,
    val label: String,
    val mediaType: String = AlarmEntity.MEDIA_TYPE_DEFAULT,
    val mediaFilePath: String? = null,
    val soundTitle: String,
    val snoozeMinutes: Int,
    val isTest: Boolean
)

object AlarmPlaybackState {
    private val _activeAlarm = MutableStateFlow<ActiveAlarmState?>(null)
    val activeAlarm: StateFlow<ActiveAlarmState?> = _activeAlarm.asStateFlow()

    @Volatile
    private var positionProvider: (() -> Int)? = null

    fun setRinging(state: ActiveAlarmState?) {
        _activeAlarm.value = state
    }

    fun setPositionProvider(provider: (() -> Int)?) {
        positionProvider = provider
    }

    fun getCurrentAudioPositionMs(): Int {
        return runCatching { positionProvider?.invoke() ?: 0 }.getOrDefault(0)
    }
}
