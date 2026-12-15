package com.example.fgoscanner.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun App() {
    val viewModel: ScannerViewModel = viewModel()
    val navController: NavHostController = rememberNavController()
    NavHost(navController = navController, startDestination = "report") {
        composable("report") {
            ReportScreen(
                viewModel = viewModel,
                onSettings = { navController.navigate("settings") }
            )
        }
        composable("settings") {
            SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

    }
}
