package com.example.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.AlarmRingingScreen
import com.example.ui.theme.AlarmaVerdeTheme

class AlarmRingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenFlags()

        setContent {
            AlarmaVerdeTheme(darkTheme = true) {
                val activeAlarm by AlarmPlaybackState.activeAlarm.collectAsStateWithLifecycle()

                LaunchedEffect(activeAlarm) {
                    if (activeAlarm == null) {
                        finish()
                    }
                }

                activeAlarm?.let { state ->
                    AlarmRingingScreen(
                        alarmState = state,
                        onSnooze = {
                            startService(
                                Intent(this, AlarmService::class.java).apply {
                                    action = AlarmService.ACTION_SNOOZE
                                }
                            )
                            finish()
                        },
                        onDismiss = {
                            startService(
                                Intent(this, AlarmService::class.java).apply {
                                    action = AlarmService.ACTION_DISMISS
                                }
                            )
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}
