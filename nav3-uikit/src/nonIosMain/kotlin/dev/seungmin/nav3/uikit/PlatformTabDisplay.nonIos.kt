package dev.seungmin.nav3.uikit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry

@Composable
internal actual fun <T : Any> PlatformTabDisplay(
    roots: List<T?>,
    entries: List<List<NavEntry<T>>>,
    selectedTab: Int,
    onTabSelected: (index: Int) -> Unit,
    onBack: (tab: Int) -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
) {
    ComposeTabDisplay(entries, selectedTab, onTabSelected, onBack, options, tabBar, modifier)
}

@Composable
internal actual fun <T : Any> PlatformStackTabDisplay(
    roots: List<T>,
    entries: List<NavEntry<T>>,
    parts: TabParts,
    onTabSelected: (index: Int) -> Unit,
    onBack: () -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
) {
    ComposeStackTabDisplay(entries, parts, onBack, options, tabBar, modifier)
}
