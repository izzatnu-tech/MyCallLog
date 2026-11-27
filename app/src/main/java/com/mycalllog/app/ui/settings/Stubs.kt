package com.mycalllog.app.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable fun SettingsScreen(nav: androidx.navigation.NavHostController, health: com.mycalllog.app.archive.HealthState) { Text("x") }
@Composable fun ImportHistoryScreen(onBack: () -> Unit) { Text("x") }
@Composable fun BackupScreen(onBack: () -> Unit) { Text("x") }
@Composable fun HealthScreen(onBack: () -> Unit) { Text("x") }
@Composable fun TagsScreen(onBack: () -> Unit) { Text("x") }
@Composable fun SavedFiltersScreen(onBack: () -> Unit, onApply: (com.mycalllog.app.data.Filter) -> Unit) { Text("x") }
@Composable fun AppearanceScreen(onBack: () -> Unit) { Text("x") }
@Composable fun ActionsSettingsScreen(onBack: () -> Unit) { Text("x") }
@Composable fun DashboardConfigScreen(onBack: () -> Unit) { Text("x") }
@Composable fun SecurityScreen(onBack: () -> Unit) { Text("x") }
@Composable fun WidgetsScreen(onBack: () -> Unit) { Text("x") }
@Composable fun AboutScreen(onBack: () -> Unit) { Text("x") }
@Composable fun DraftsScreen(onBack: () -> Unit, onOpen: (String, Long) -> Unit) { Text("x") }
@Composable fun LanguageScreen(onBack: () -> Unit) { Text("x") }
