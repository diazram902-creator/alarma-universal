package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Calendar

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val isEnabled: Boolean = true,
    val repeatDaysMask: Int = 0,
    val mediaType: String = MEDIA_TYPE_DEFAULT,
    val soundFilePath: String? = null,
    val soundTitle: String = DEFAULT_SOUND_TITLE,
    val soundDurationMs: Long = 0L,
    val thumbnailPath: String? = null,
    val volumePercent: Int = 85,
    val fadeInSeconds: Int = 10,
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 10,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val MEDIA_TYPE_DEFAULT = "DEFAULT"
        const val MEDIA_TYPE_MP3 = "MP3"
        const val MEDIA_TYPE_VIDEO = "VIDEO"

        const val DEFAULT_SOUND_TITLE = "Tono predeterminado"

        // Bitmask flags ordered Monday (0) .. Sunday (6)
        val DAY_MASKS = listOf(1, 2, 4, 8, 16, 32, 64)
        val DAY_SHORT_LABELS = listOf("L", "M", "X", "J", "V", "S", "D")
        val DAY_CALENDAR_CONSTANTS = listOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY,
            Calendar.SUNDAY
        )

        const val WEEKDAYS_MASK = 1 or 2 or 4 or 8 or 16
        const val WEEKENDS_MASK = 32 or 64
        const val EVERY_DAY_MASK = 1 or 2 or 4 or 8 or 16 or 32 or 64
    }

    val isVideoAlarm: Boolean get() = mediaType == MEDIA_TYPE_VIDEO && !soundFilePath.isNullOrBlank()
    val isMp3Alarm: Boolean get() = mediaType == MEDIA_TYPE_MP3 && !soundFilePath.isNullOrBlank()

    fun isDaySelected(dayIndex: Int): Boolean {
        if (dayIndex !in DAY_MASKS.indices) return false
        return (repeatDaysMask and DAY_MASKS[dayIndex]) != 0
    }

    fun formattedTime(): String = String.format("%02d:%02d", hour, minute)

    fun repeatSummary(): String {
        return when (repeatDaysMask) {
            0 -> "Una sola vez"
            EVERY_DAY_MASK -> "Todos los días"
            WEEKDAYS_MASK -> "Lun a Vie"
            WEEKENDS_MASK -> "Fin de semana"
            else -> {
                val names = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
                DAY_MASKS.indices
                    .filter { isDaySelected(it) }
                    .joinToString(", ") { names[it] }
            }
        }
    }
}
