package dev.seungmin.nav3.sample

import androidx.compose.runtime.Composable

// Without UIKit there are no view controllers or vertical bar to report.

actual suspend fun liveViewControllerCount(): Int? = null

@Composable
actual fun verticalBarEdge(): String? = null

@Composable
actual fun containerPlacement(): String? = null

@Composable
actual fun nativeStackSizes(): String? = null

@Composable
actual fun rootChildCount(): Int? = null

@Composable
actual fun nativeTabBadges(): String? = null
