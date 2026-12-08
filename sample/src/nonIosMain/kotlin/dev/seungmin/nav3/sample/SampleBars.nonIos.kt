package dev.seungmin.nav3.sample

import androidx.compose.runtime.Composable
import dev.seungmin.nav3.uikit.NativeNavigation
import dev.seungmin.nav3.uikit.NativeSheetSceneStrategy

actual fun screenBar(title: String, large: Boolean): Map<String, Any> = NativeNavigation.navigationBar()

actual fun sheet(medium: Boolean): Map<String, Any> = NativeSheetSceneStrategy.sheet()

// Without a native bar, a screen draws its own top bar; the sample's screens do not.
@Composable
actual fun ToolbarItems(count: Int, onAdd: () -> Unit) = Unit

@Composable
actual fun TripItems(saved: Boolean, onSave: () -> Unit) = Unit

@Composable
actual fun AppTabBar(roots: List<Any?>, selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) =
    TabBar(roots, selected, badges, onSelect)
