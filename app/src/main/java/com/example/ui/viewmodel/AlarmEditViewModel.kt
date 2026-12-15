package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AlarmaVerdeApp
import com.example.alarm.AlarmScheduler
import com.example.alarm.AlarmService
import com.example.data.AlarmEntity
import com.example.data.AlarmMediaKind
import com.example.data.ImportedMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

data class AlarmEditUiState(
    val alarmId: Int = 0,
    val isLoaded: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    val repeatDaysMask: Int = 0,
    val mediaType: String = AlarmEntity.MEDIA_TYPE_DEFAULT,
    val soundFilePath: String? = null,
    val soundTitle: String = AlarmEntity.DEFAULT_SOUND_TITLE,
    val soundDurationMs: Long = 0L,
    val thumbnailPath: String? = null,
    val volumePercent: Int = 85,
    val fadeInSeconds: Int = 10,
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 10,
    val savedMp3s: List<ImportedMedia> = emptyList(),
    val savedVideos: List<ImportedMedia> = emptyList(),
    val isImportingMedia: Boolean = false,
    val previewPlayingKey: String? = null,
    val errorMessage: String? = null
) {
    val isEditing: Boolean get() = alarmId > 0

    fun nextTriggerCountdown(): String {
        val draft = AlarmEntity(
            id = alarmId,
            hour = hour,
            minute = minute,
            repeatDaysMask = repeatDaysMask
        )
        val trigger = AlarmScheduler.computeNextTriggerMillis(draft)
        return AlarmScheduler.formatTimeUntil(trigger)
    }
}

class AlarmEditViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AlarmaVerdeApp
    private val repository = app.repository
    private val mediaManager = app.alarmMediaManager
    private val scheduler = app.alarmScheduler

    private val _uiState = MutableStateFlow(AlarmEditUiState())
    val uiState: StateFlow<AlarmEditUiState> = _uiState.asStateFlow()

    private var previewPlayer: MediaPlayer? = null

    fun loadAlarm(alarmId: Int) {
        if (_uiState.value.isLoaded && _uiState.value.alarmId == alarmId.coerceAtLeast(0)) return

        viewModelScope.launch {
            val savedMp3s = mediaManager.listSavedMp3s()
            val savedVideos = mediaManager.listSavedVideos()
            if (alarmId > 0) {
                val existing = repository.getAlarmById(alarmId)
                if (existing != null) {
                    _uiState.value = AlarmEditUiState(
                        alarmId = existing.id,
                        isLoaded = true,
                        hour = existing.hour,
                        minute = existing.minute,
                        label = existing.label,
                        repeatDaysMask = existing.repeatDaysMask,
                        mediaType = existing.mediaType,
                        soundFilePath = existing.soundFilePath,
                        soundTitle = existing.soundTitle,
                        soundDurationMs = existing.soundDurationMs,
                        thumbnailPath = existing.thumbnailPath,
                        volumePercent = existing.volumePercent,
                        fadeInSeconds = existing.fadeInSeconds,
                        vibrate = existing.vibrate,
                        snoozeMinutes = existing.snoozeMinutes,
                        savedMp3s = savedMp3s,
                        savedVideos = savedVideos
                    )
                    return@launch
                }
            }

            val nextHour = (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1) % 24
            _uiState.value = AlarmEditUiState(
                alarmId = 0,
                isLoaded = true,
                hour = nextHour,
                minute = 0,
                savedMp3s = savedMp3s,
                savedVideos = savedVideos
            )
        }
    }

    fun updateTime(hour: Int, minute: Int) {
        _uiState.update { it.copy(hour = hour, minute = minute) }
    }

    fun updateLabel(label: String) {
        _uiState.update { it.copy(label = label.take(40)) }
    }

    fun toggleDay(dayIndex: Int) {
        if (dayIndex !in AlarmEntity.DAY_MASKS.indices) return
        val mask = AlarmEntity.DAY_MASKS[dayIndex]
        _uiState.update { state ->
            state.copy(repeatDaysMask = state.repeatDaysMask xor mask)
        }
    }

    fun setRepeatMask(mask: Int) {
        _uiState.update { it.copy(repeatDaysMask = mask) }
    }

    fun updateVolume(percent: Int) {
        val clamped = percent.coerceIn(10, 100)
        _uiState.update { it.copy(volumePercent = clamped) }
        val vol = clamped / 100f
        runCatching { previewPlayer?.setVolume(vol, vol) }
    }

    fun updateFadeIn(seconds: Int) {
        _uiState.update { it.copy(fadeInSeconds = seconds) }
    }

    fun updateSnooze(minutes: Int) {
        _uiState.update { it.copy(snoozeMinutes = minutes) }
    }

    fun updateVibrate(vibrate: Boolean) {
        _uiState.update { it.copy(vibrate = vibrate) }
    }

    fun setMediaMode(mode: String) {
        stopPreview()
        when (mode) {
            AlarmEntity.MEDIA_TYPE_DEFAULT -> selectDefaultSound()
            AlarmEntity.MEDIA_TYPE_MP3 -> {
                val state = _uiState.value
                if (state.mediaType != AlarmEntity.MEDIA_TYPE_MP3) {
                    val firstMp3 = state.savedMp3s.firstOrNull()
                    if (firstMp3 != null) {
                        selectSavedMedia(firstMp3)
                    } else {
                        _uiState.update {
                            it.copy(
                                mediaType = AlarmEntity.MEDIA_TYPE_MP3,
                                soundFilePath = null,
                                soundTitle = "Sin MP3 seleccionado",
                                soundDurationMs = 0L,
                                thumbnailPath = null
                            )
                        }
                    }
                }
            }
            AlarmEntity.MEDIA_TYPE_VIDEO -> {
                val state = _uiState.value
                if (state.mediaType != AlarmEntity.MEDIA_TYPE_VIDEO) {
                    val firstVideo = state.savedVideos.firstOrNull()
                    if (firstVideo != null) {
                        selectSavedMedia(firstVideo)
                    } else {
                        _uiState.update {
                            it.copy(
                                mediaType = AlarmEntity.MEDIA_TYPE_VIDEO,
                                soundFilePath = null,
                                soundTitle = "Sin video seleccionado",
                                soundDurationMs = 0L,
                                thumbnailPath = null
                            )
                        }
                    }
                }
            }
        }
    }

    fun importMp3FromUri(uri: Uri) {
        stopPreview()
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
            val result = mediaManager.importMp3FromUri(uri)
            result.onSuccess { imported ->
                val updatedMp3s = mediaManager.listSavedMp3s()
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        mediaType = AlarmEntity.MEDIA_TYPE_MP3,
                        soundFilePath = imported.filePath,
                        soundTitle = imported.displayName,
                        soundDurationMs = imported.durationMs,
                        thumbnailPath = null,
                        savedMp3s = updatedMp3s
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        errorMessage = err.message ?: "No se pudo importar el archivo MP3"
                    )
                }
            }
        }
    }

    fun importVideoFromUri(uri: Uri) {
        stopPreview()
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
            val result = mediaManager.importVideoFromUri(uri)
            result.onSuccess { imported ->
                val updatedVideos = mediaManager.listSavedVideos()
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        mediaType = AlarmEntity.MEDIA_TYPE_VIDEO,
                        soundFilePath = imported.filePath,
                        soundTitle = imported.displayName,
                        soundDurationMs = imported.durationMs,
                        thumbnailPath = imported.thumbnailPath,
                        savedVideos = updatedVideos
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        errorMessage = err.message ?: "No se pudo importar el video de la galería"
                    )
                }
            }
        }
    }

    fun selectSavedMedia(media: ImportedMedia) {
        stopPreview()
        val type = if (media.kind == AlarmMediaKind.VIDEO) {
            AlarmEntity.MEDIA_TYPE_VIDEO
        } else {
            AlarmEntity.MEDIA_TYPE_MP3
        }
        _uiState.update {
            it.copy(
                mediaType = type,
                soundFilePath = media.filePath,
                soundTitle = media.displayName,
                soundDurationMs = media.durationMs,
                thumbnailPath = media.thumbnailPath,
                errorMessage = null
            )
        }
    }

    fun selectDefaultSound() {
        stopPreview()
        _uiState.update {
            it.copy(
                mediaType = AlarmEntity.MEDIA_TYPE_DEFAULT,
                soundFilePath = null,
                soundTitle = AlarmEntity.DEFAULT_SOUND_TITLE,
                soundDurationMs = 0L,
                thumbnailPath = null,
                errorMessage = null
            )
        }
    }

    fun deleteSavedMedia(media: ImportedMedia) {
        viewModelScope.launch {
            if (_uiState.value.previewPlayingKey == media.filePath) {
                stopPreview()
            }
            mediaManager.deleteSavedMedia(media)
            val updatedMp3s = mediaManager.listSavedMp3s()
            val updatedVideos = mediaManager.listSavedVideos()
            _uiState.update { state ->
                if (state.soundFilePath == media.filePath) {
                    state.copy(
                        mediaType = AlarmEntity.MEDIA_TYPE_DEFAULT,
                        soundFilePath = null,
                        soundTitle = AlarmEntity.DEFAULT_SOUND_TITLE,
                        soundDurationMs = 0L,
                        thumbnailPath = null,
                        savedMp3s = updatedMp3s,
                        savedVideos = updatedVideos
                    )
                } else {
                    state.copy(savedMp3s = updatedMp3s, savedVideos = updatedVideos)
                }
            }
        }
    }

    fun toggleAudioPreview(filePath: String?) {
        val key = filePath ?: DEFAULT_PREVIEW_KEY
        if (_uiState.value.previewPlayingKey == key) {
            stopPreview()
            return
        }
        startAudioPreview(filePath, key)
    }

    fun toggleVideoPreviewState(filePath: String) {
        _uiState.update { state ->
            val next = if (state.previewPlayingKey == filePath) null else filePath
            if (next != null) {
                previewPlayer?.let { p -> runCatching { if (p.isPlaying) p.stop(); p.release() } }
                previewPlayer = null
            }
            state.copy(previewPlayingKey = next)
        }
    }

    private fun startAudioPreview(filePath: String?, key: String) {
        stopPreview()
        val volume = _uiState.value.volumePercent.coerceIn(10, 100) / 100f
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            if (!filePath.isNullOrBlank() && File(filePath).exists()) {
                player.setDataSource(filePath)
            } else {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (uri == null) {
                    player.release()
                    _uiState.update { it.copy(errorMessage = "No se encontró tono predeterminado") }
                    return
                }
                player.setDataSource(app, uri)
            }
            player.setVolume(volume, volume)
            player.setOnCompletionListener {
                stopPreview()
            }
            player.prepare()
            player.start()
            previewPlayer = player
            _uiState.update { it.copy(previewPlayingKey = key, errorMessage = null) }
        } catch (_: Exception) {
            runCatching { player.release() }
            _uiState.update {
                it.copy(
                    previewPlayingKey = null,
                    errorMessage = "El archivo no se pudo reproducir. Prueba con otro."
                )
            }
        }
    }

    fun stopPreview() {
        previewPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        previewPlayer = null
        _uiState.update { it.copy(previewPlayingKey = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun testCurrentAlarm() {
        stopPreview()
        val state = _uiState.value
        val effectiveType = if (state.soundFilePath.isNullOrBlank()) {
            AlarmEntity.MEDIA_TYPE_DEFAULT
        } else {
            state.mediaType
        }
        val effectiveTitle = if (state.soundFilePath.isNullOrBlank()) {
            AlarmEntity.DEFAULT_SOUND_TITLE
        } else {
            state.soundTitle
        }
        val intent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_TEST_ALARM
            putExtra(AlarmService.EXTRA_ALARM_ID, state.alarmId)
            putExtra(AlarmService.EXTRA_LABEL, state.label.ifBlank { "Prueba de alarma" })
            putExtra(AlarmService.EXTRA_MEDIA_TYPE, effectiveType)
            putExtra(AlarmService.EXTRA_SOUND_PATH, state.soundFilePath)
            putExtra(AlarmService.EXTRA_SOUND_TITLE, effectiveTitle)
            putExtra(AlarmService.EXTRA_VOLUME_PERCENT, state.volumePercent)
            putExtra(AlarmService.EXTRA_FADE_IN_SECONDS, 2)
            putExtra(AlarmService.EXTRA_VIBRATE, state.vibrate)
            putExtra(AlarmService.EXTRA_SNOOZE_MINUTES, state.snoozeMinutes)
            putExtra(AlarmService.EXTRA_IS_TEST, true)
        }
        ContextCompat.startForegroundService(app, intent)
    }

    fun saveAlarm(onSaved: (String) -> Unit) {
        stopPreview()
        val state = _uiState.value
        val hasValidFile = !state.soundFilePath.isNullOrBlank() && File(state.soundFilePath).exists()
        val finalMediaType = if (hasValidFile) state.mediaType else AlarmEntity.MEDIA_TYPE_DEFAULT
        val finalTitle = if (hasValidFile) state.soundTitle else AlarmEntity.DEFAULT_SOUND_TITLE
        val finalPath = if (hasValidFile) state.soundFilePath else null
        val finalThumb = if (hasValidFile && finalMediaType == AlarmEntity.MEDIA_TYPE_VIDEO) state.thumbnailPath else null

        viewModelScope.launch {
            val entity = AlarmEntity(
                id = state.alarmId,
                hour = state.hour,
                minute = state.minute,
                label = state.label.trim(),
                isEnabled = true,
                repeatDaysMask = state.repeatDaysMask,
                mediaType = finalMediaType,
                soundFilePath = finalPath,
                soundTitle = finalTitle,
                soundDurationMs = if (hasValidFile) state.soundDurationMs else 0L,
                thumbnailPath = finalThumb,
                volumePercent = state.volumePercent,
                fadeInSeconds = state.fadeInSeconds,
                vibrate = state.vibrate,
                snoozeMinutes = state.snoozeMinutes
            )
            val savedId = repository.upsertAlarm(entity)
            val savedEntity = entity.copy(id = savedId)
            val triggerMillis = scheduler.schedule(savedEntity)
            val countdown = triggerMillis?.let { AlarmScheduler.formatTimeUntil(it) }
            val msg = if (countdown != null) {
                "Alarma guardada · suena en $countdown"
            } else {
                "Alarma guardada"
            }
            onSaved(msg)
        }
    }

    fun deleteCurrentAlarm(onDeleted: () -> Unit) {
        stopPreview()
        val id = _uiState.value.alarmId
        if (id <= 0) {
            onDeleted()
            return
        }
        viewModelScope.launch {
            scheduler.cancel(id)
            repository.deleteAlarmById(id)
            onDeleted()
        }
    }

    override fun onCleared() {
        stopPreview()
        super.onCleared()
    }

    companion object {
        const val DEFAULT_PREVIEW_KEY = "__default_alarm_tone__"
    }
}
