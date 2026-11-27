package com.mycalllog.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.data.Filter

@Composable fun OnboardingScreen(onDone: () -> Unit) { Text("onboarding"); MyLogButton("ok", onClick = onDone) }
