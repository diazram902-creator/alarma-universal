package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AlarmEntity
import com.example.data.AlarmMediaManager
import com.example.data.ImportedMedia
import com.example.ui.viewmodel.AlarmEditViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditScreen(
    alarmId: Int,
    viewModel: AlarmEditViewModel,
    onNavigateBack: (String?) -> Unit
) {
    LaunchedEffect(alarmId) {
        viewModel.loadAlarm(alarmId)
    }

    BackHandler {
        viewModel.stopPreview()
        onNavigateBack(null)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var useKeyboardInput by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    val mp3PickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importMp3FromUri(uri)
        }
    }

    // Zero-permission Android Photo Picker for gallery videos (Play Policy compliant)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importVideoFromUri(uri)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (uiState.isEditing) "Editar alarma" else "Nueva alarma",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (uiState.isLoaded) {
                            Text(
                                text = "Suena en ${uiState.nextTriggerCountdown()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.stopPreview()
                            onNavigateBack(null)
                        },
                        modifier = Modifier.testTag("back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { viewModel.testCurrentAlarm() },
                        modifier = Modifier.testTag("test_draft_alarm_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Probar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.isEditing) {
                        OutlinedButton(
                            onClick = {
                                viewModel.deleteCurrentAlarm {
                                    onNavigateBack("Alarma eliminada")
                                }
                            },
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("delete_edit_alarm_button"),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Eliminar")
                        }
                    }

                    Button(
                        onClick = {
                            viewModel.saveAlarm { message ->
                                onNavigateBack(message)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("save_alarm_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Guardar alarma",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!uiState.isLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Scaffold
        }

        val timePickerState = rememberTimePickerState(
            initialHour = uiState.hour,
            initialMinute = uiState.minute,
            is24Hour = true
        )

        LaunchedEffect(timePickerState.hour, timePickerState.minute) {
            viewModel.updateTime(timePickerState.hour, timePickerState.minute)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Time Picker Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Hora de la alarma",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { useKeyboardInput = !useKeyboardInput },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("toggle_time_input_mode")
                            ) {
                                Icon(
                                    imageVector = if (useKeyboardInput) Icons.Default.Schedule else Icons.Default.Keyboard,
                                    contentDescription = if (useKeyboardInput) "Usar reloj circular" else "Introducir hora con teclado",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        val pickerColors = TimePickerDefaults.colors(
                            clockDialColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            clockDialSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                            clockDialUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
                            selectorColor = MaterialTheme.colorScheme.primary,
                            timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface
                        )

                        if (useKeyboardInput) {
                            TimeInput(
                                state = timePickerState,
                                colors = pickerColors
                            )
                        } else {
                            TimePicker(
                                state = timePickerState,
                                colors = pickerColors
                            )
                        }
                    }
                }

                // 2. Sound & Gallery Video Studio Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Icon(
                                    imageVector = when (uiState.mediaType) {
                                        AlarmEntity.MEDIA_TYPE_VIDEO -> Icons.Default.Videocam
                                        AlarmEntity.MEDIA_TYPE_MP3 -> Icons.Default.AudioFile
                                        else -> Icons.Default.NotificationsActive
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Multimedia de la alarma",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Elige música MP3 o un video de tu galería",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // 3-Mode Segmented Switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MediaModeTab(
                                title = "Audio MP3",
                                icon = Icons.Default.MusicNote,
                                selected = uiState.mediaType == AlarmEntity.MEDIA_TYPE_MP3,
                                onClick = { viewModel.setMediaMode(AlarmEntity.MEDIA_TYPE_MP3) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_mp3_tab")
                            )
                            MediaModeTab(
                                title = "Video",
                                icon = Icons.Default.Videocam,
                                selected = uiState.mediaType == AlarmEntity.MEDIA_TYPE_VIDEO,
                                onClick = { viewModel.setMediaMode(AlarmEntity.MEDIA_TYPE_VIDEO) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_video_tab")
                            )
                            MediaModeTab(
                                title = "Tono base",
                                icon = Icons.Default.NotificationsActive,
                                selected = uiState.mediaType == AlarmEntity.MEDIA_TYPE_DEFAULT,
                                onClick = { viewModel.setMediaMode(AlarmEntity.MEDIA_TYPE_DEFAULT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_default_tab")
                            )
                        }

                        when (uiState.mediaType) {
                            AlarmEntity.MEDIA_TYPE_VIDEO -> {
                                VideoMediaSection(
                                    uiState = uiState,
                                    onPickVideo = {
                                        videoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                        )
                                    },
                                    onToggleVideoPreview = { path -> viewModel.toggleVideoPreviewState(path) },
                                    onSelectSaved = viewModel::selectSavedMedia,
                                    onDeleteSaved = viewModel::deleteSavedMedia
                                )
                            }

                            AlarmEntity.MEDIA_TYPE_MP3 -> {
                                Mp3MediaSection(
                                    uiState = uiState,
                                    onPickMp3 = {
                                        mp3PickerLauncher.launch(arrayOf("audio/mpeg", "audio/mp3", "audio/*"))
                                    },
                                    onToggleAudioPreview = viewModel::toggleAudioPreview,
                                    onSelectSaved = viewModel::selectSavedMedia,
                                    onDeleteSaved = viewModel::deleteSavedMedia
                                )
                            }

                            else -> {
                                val isPlayingDefault = uiState.previewPlayingKey == AlarmEditViewModel.DEFAULT_PREVIEW_KEY
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AnimatedWaveformBars(
                                            isPlaying = isPlayingDefault,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = AlarmEntity.DEFAULT_SOUND_TITLE,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "Tono de alarma integrado del sistema",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = { viewModel.toggleAudioPreview(null) },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isPlayingDefault) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isPlayingDefault) "Parar" else "Oír")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Repeat Days Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Repetir",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AlarmEntity.DAY_SHORT_LABELS.forEachIndexed { index, label ->
                                val selected = (uiState.repeatDaysMask and AlarmEntity.DAY_MASKS[index]) != 0
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            }
                                        )
                                        .clickable { viewModel.toggleDay(index) }
                                        .testTag("day_chip_$index"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RepeatPresetChip(
                                label = "Una vez",
                                selected = uiState.repeatDaysMask == 0,
                                onClick = { viewModel.setRepeatMask(0) }
                            )
                            RepeatPresetChip(
                                label = "Lun - Vie",
                                selected = uiState.repeatDaysMask == AlarmEntity.WEEKDAYS_MASK,
                                onClick = { viewModel.setRepeatMask(AlarmEntity.WEEKDAYS_MASK) }
                            )
                            RepeatPresetChip(
                                label = "Fin de sem.",
                                selected = uiState.repeatDaysMask == AlarmEntity.WEEKENDS_MASK,
                                onClick = { viewModel.setRepeatMask(AlarmEntity.WEEKENDS_MASK) }
                            )
                            RepeatPresetChip(
                                label = "Todos",
                                selected = uiState.repeatDaysMask == AlarmEntity.EVERY_DAY_MASK,
                                onClick = { viewModel.setRepeatMask(AlarmEntity.EVERY_DAY_MASK) }
                            )
                        }
                    }
                }

                // 4. Label & Playback Details Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.label,
                            onValueChange = viewModel::updateLabel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("alarm_label_input"),
                            label = { Text("Etiqueta de la alarma") },
                            placeholder = { Text("Ej. Despertar, Entrenamiento...") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                focusedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Despertar", "Trabajo", "Gimnasio", "Medicación").forEach { preset ->
                                RepeatPresetChip(
                                    label = preset,
                                    selected = uiState.label == preset,
                                    onClick = { viewModel.updateLabel(preset) }
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VolumeUp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Volumen de alarma",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    text = "${uiState.volumePercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = uiState.volumePercent.toFloat(),
                                onValueChange = { viewModel.updateVolume(it.roundToInt()) },
                                valueRange = 10f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Subida gradual de volumen",
                                style = MaterialTheme.typography.titleSmall
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0 to "Sin fade", 10 to "10 seg", 20 to "20 seg", 30 to "30 seg").forEach { (sec, text) ->
                                    RepeatPresetChip(
                                        label = text,
                                        selected = uiState.fadeInSeconds == sec,
                                        onClick = { viewModel.updateFadeIn(sec) }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Duración de posponer",
                                style = MaterialTheme.typography.titleSmall
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(5, 10, 15, 20).forEach { mins ->
                                    RepeatPresetChip(
                                        label = "$mins min",
                                        selected = uiState.snoozeMinutes == mins,
                                        onClick = { viewModel.updateSnooze(mins) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Vibration,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Vibración",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Vibrar al activar la alarma",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.vibrate,
                                onCheckedChange = viewModel::updateVibrate,
                                modifier = Modifier.testTag("vibrate_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MediaModeTab(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun Mp3MediaSection(
    uiState: com.example.ui.viewmodel.AlarmEditUiState,
    onPickMp3: () -> Unit,
    onToggleAudioPreview: (String?) -> Unit,
    onSelectSaved: (ImportedMedia) -> Unit,
    onDeleteSaved: (ImportedMedia) -> Unit
) {
    val filePath = uiState.soundFilePath
    val isPlayingCurrent = filePath != null && uiState.previewPlayingKey == filePath
    val durationText = AlarmMediaManager.formatDuration(uiState.soundDurationMs)

    if (filePath != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedWaveformBars(
                    isPlaying = isPlayingCurrent,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.soundTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Archivo MP3 listo")
                            if (durationText.isNotEmpty()) append(" · $durationText")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { onToggleAudioPreview(filePath) },
                    modifier = Modifier.testTag("preview_mp3_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (isPlayingCurrent) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isPlayingCurrent) "Parar" else "Oír")
                }
            }
        }
    }

    Button(
        onClick = onPickMp3,
        enabled = !uiState.isImportingMedia,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("pick_mp3_button"),
        shape = RoundedCornerShape(14.dp)
    ) {
        if (uiState.isImportingMedia) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (filePath != null) "Cambiar archivo MP3" else "Seleccionar archivo MP3")
    }

    if (uiState.savedMp3s.isNotEmpty()) {
        SavedMediaList(
            title = "MP3 importados recientemente",
            items = uiState.savedMp3s,
            selectedPath = uiState.soundFilePath,
            playingPath = uiState.previewPlayingKey,
            onSelect = onSelectSaved,
            onTogglePlay = { media -> onToggleAudioPreview(media.filePath) },
            onDelete = onDeleteSaved
        )
    }
}

@Composable
private fun VideoMediaSection(
    uiState: com.example.ui.viewmodel.AlarmEditUiState,
    onPickVideo: () -> Unit,
    onToggleVideoPreview: (String) -> Unit,
    onSelectSaved: (ImportedMedia) -> Unit,
    onDeleteSaved: (ImportedMedia) -> Unit
) {
    val videoPath = uiState.soundFilePath
    val isPlayingVideo = videoPath != null && uiState.previewPlayingKey == videoPath
    val durationText = AlarmMediaManager.formatDuration(uiState.soundDurationMs)

    if (videoPath != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.Black,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clickable { onToggleVideoPreview(videoPath) }
            ) {
                if (isPlayingVideo) {
                    AlarmVideoTextureView(
                        videoPath = videoPath,
                        muted = false,
                        volumePercent = uiState.volumePercent,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LocalVideoThumbnail(
                        thumbnailPath = uiState.thumbnailPath,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.2f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )

                Surface(
                    modifier = Modifier.align(Alignment.Center),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                ) {
                    Icon(
                        imageVector = if (isPlayingVideo) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlayingVideo) "Detener video" else "Reproducir vista previa",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(12.dp)
                            .size(28.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.soundTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("Video de galería")
                                if (durationText.isNotEmpty()) append(" · $durationText")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }

    Button(
        onClick = onPickVideo,
        enabled = !uiState.isImportingMedia,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("pick_video_button"),
        shape = RoundedCornerShape(14.dp)
    ) {
        if (uiState.isImportingMedia) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Icon(
                imageVector = Icons.Default.VideoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (videoPath != null) "Cambiar video de la galería" else "Elegir video de la galería")
    }

    if (uiState.savedVideos.isNotEmpty()) {
        SavedMediaList(
            title = "Videos importados recientemente",
            items = uiState.savedVideos,
            selectedPath = uiState.soundFilePath,
            playingPath = uiState.previewPlayingKey,
            onSelect = onSelectSaved,
            onTogglePlay = { media ->
                onSelectSaved(media)
                onToggleVideoPreview(media.filePath)
            },
            onDelete = onDeleteSaved
        )
    }
}

@Composable
private fun SavedMediaList(
    title: String,
    items: List<ImportedMedia>,
    selectedPath: String?,
    playingPath: String?,
    onSelect: (ImportedMedia) -> Unit,
    onTogglePlay: (ImportedMedia) -> Unit,
    onDelete: (ImportedMedia) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        items.forEach { item ->
            val selected = selectedPath == item.filePath
            val playingThis = playingPath == item.filePath
            val dur = AlarmMediaManager.formatDuration(item.durationMs)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(item) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (selected) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                } else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (item.thumbnailPath != null) {
                        LocalVideoThumbnail(
                            thumbnailPath = item.thumbnailPath,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Icon(
                            imageVector = if (selected) Icons.Default.Check else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (dur.isNotEmpty()) {
                            Text(
                                text = dur,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { onTogglePlay(item) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (playingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = "Previsualizar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onDelete(item) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Quitar elemento guardado",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepeatPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}
