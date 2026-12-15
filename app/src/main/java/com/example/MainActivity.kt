package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AlarmEditScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.AlarmaVerdeTheme
import com.example.ui.viewmodel.AlarmEditViewModel
import com.example.ui.viewmodel.AlarmViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlarmaVerdeTheme {
                AlarmaVerdeNavGraph()
            }
        }
    }
}

@Composable
private fun AlarmaVerdeNavGraph() {
    val navController = rememberNavController()
    val alarmViewModel: AlarmViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME
    ) {
        composable(ROUTE_HOME) { backStackEntry ->
            val snackbarMessage = backStackEntry.savedStateHandle.get<String>("alarm_snackbar")
            HomeScreen(
                viewModel = alarmViewModel,
                snackbarMessage = snackbarMessage,
                onSnackbarShown = {
                    backStackEntry.savedStateHandle.remove<String>("alarm_snackbar")
                },
                onCreateAlarm = {
                    navController.navigate("edit?alarmId=-1")
                },
                onEditAlarm = { alarmId ->
                    navController.navigate("edit?alarmId=$alarmId")
                }
            )
        }

        composable(
            route = "edit?alarmId={alarmId}",
            arguments = listOf(
                navArgument("alarmId") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            )
        ) { backStackEntry ->
            val alarmId = backStackEntry.arguments?.getInt("alarmId") ?: -1
            val editViewModel: AlarmEditViewModel = viewModel()
            AlarmEditScreen(
                alarmId = alarmId,
                viewModel = editViewModel,
                onNavigateBack = { message ->
                    if (!message.isNullOrBlank()) {
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "alarm_snackbar",
                            message
                        )
                    }
                    navController.popBackStack()
                }
            )
        }
    }
}

private const val ROUTE_HOME = "home"
