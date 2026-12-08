package dev.seungmin.nav3.uikit

import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene

internal actual fun <T : Any> nativeSheetScene(
    entry: NavEntry<T>,
    previousEntries: List<NavEntry<T>>,
): Scene<T>? = null
