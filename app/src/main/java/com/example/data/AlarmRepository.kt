package com.example.data

import kotlinx.coroutines.flow.Flow

class AlarmRepository(private val alarmDao: AlarmDao) {
    val allAlarms: Flow<List<AlarmEntity>> = alarmDao.getAllAlarms()

    suspend fun getEnabledAlarms(): List<AlarmEntity> = alarmDao.getEnabledAlarms()

    suspend fun getAlarmById(id: Int): AlarmEntity? = alarmDao.getAlarmById(id)

    suspend fun upsertAlarm(alarm: AlarmEntity): Int {
        return if (alarm.id == 0) {
            alarmDao.insertAlarm(alarm).toInt()
        } else {
            alarmDao.updateAlarm(alarm)
            alarm.id
        }
    }

    suspend fun deleteAlarmById(id: Int) = alarmDao.deleteAlarmById(id)

    suspend fun setAlarmEnabled(id: Int, enabled: Boolean) = alarmDao.setAlarmEnabled(id, enabled)
}
