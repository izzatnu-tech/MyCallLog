package com.mycalllog.app.ui.stats

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable fun StatsScreen(nav: androidx.navigation.NavHostController) { Text("StatsScreen") }

@Composable fun TypeBars(items: List<Pair<com.mycalllog.app.data.TypeGroup, Long>>) { Text(items.toString()) }
