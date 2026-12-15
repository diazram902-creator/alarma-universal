package com.example

import com.example.alarm.AlarmScheduler
import com.example.data.AlarmEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AlarmSchedulerTest {

    @Test
    fun oneShotAlarmLaterTodaySchedulesSameDay() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 9, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val alarm = AlarmEntity(id = 1, hour = 9, minute = 30, repeatDaysMask = 0)
        val trigger = AlarmScheduler.computeNextTriggerMillis(alarm, now.timeInMillis)

        val result = Calendar.getInstance().apply { timeInMillis = trigger }
        assertEquals(9, result.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, result.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, result.get(Calendar.MINUTE))
    }

    @Test
    fun oneShotAlarmInPastSchedulesTomorrow() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 9, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val alarm = AlarmEntity(id = 1, hour = 7, minute = 15, repeatDaysMask = 0)
        val trigger = AlarmScheduler.computeNextTriggerMillis(alarm, now.timeInMillis)

        val result = Calendar.getInstance().apply { timeInMillis = trigger }
        assertEquals(10, result.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, result.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, result.get(Calendar.MINUTE))
    }

    @Test
    fun repeatMaskSummaryAndDaySelectionAreConsistent() {
        val weekdays = AlarmEntity(
            id = 2,
            hour = 7,
            minute = 0,
            repeatDaysMask = AlarmEntity.WEEKDAYS_MASK
        )
        assertEquals("Lun a Vie", weekdays.repeatSummary())
        assertTrue(weekdays.isDaySelected(0))
        assertTrue(!weekdays.isDaySelected(6))
    }

    @Test
    fun mediaTypeFlagsMatchAlarmKind() {
        val videoAlarm = AlarmEntity(
            id = 3,
            hour = 8,
            minute = 0,
            mediaType = AlarmEntity.MEDIA_TYPE_VIDEO,
            soundFilePath = "/data/user/0/app/files/alarm_videos/sample.mp4",
            soundTitle = "sample.mp4"
        )
        assertTrue(videoAlarm.isVideoAlarm)
        assertTrue(!videoAlarm.isMp3Alarm)

        val mp3Alarm = videoAlarm.copy(mediaType = AlarmEntity.MEDIA_TYPE_MP3)
        assertTrue(mp3Alarm.isMp3Alarm)
        assertTrue(!mp3Alarm.isVideoAlarm)
    }
}
