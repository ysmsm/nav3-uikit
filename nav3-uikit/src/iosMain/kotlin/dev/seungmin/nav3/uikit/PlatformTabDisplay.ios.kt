package dev.seungmin.nav3.uikit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
    if (LocalNativeNavigationConfiguration.current.containers == NativeContainers.Compose) {
        WithoutNativeLocals {
            ComposeTabDisplay(entries, selectedTab, onTabSelected, onBack, options, tabBar, modifier)
        }
    } else {
        UIKitTabDisplay(roots, entries, selectedTab, onTabSelected, onBack, options, tabBar, modifier)
    }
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
    if (LocalNativeNavigationConfiguration.current.containers == NativeContainers.Compose) {
        WithoutNativeLocals { ComposeStackTabDisplay(entries, parts, onBack, options, tabBar, modifier) }
        return
    }
    // Only the selected tab is on screen, so a native pop always removes the last entries of the
    // back stack, whichever tab reports it.
    UIKitTabDisplay(
        roots = roots,
        entries = parts.ranges.map { range -> range?.let { entries.subList(it.first, it.last + 1) } ?: emptyList() },
        selectedTab = parts.selected,
        onTabSelected = onTabSelected,
        onBack = { onBack() },
        options = options,
        tabBar = tabBar,
        modifier = modifier,
    )
}

@Composable
private fun <T : Any> UIKitTabDisplay(
    roots: List<T?>,
    entries: List<List<NavEntry<T>>>,
    selectedTab: Int,
    onTabSelected: (index: Int) -> Unit,
    onBack: (tab: Int) -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
) {
    val parentLocals = currentCompositionLocalContext
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentOnBack by rememberUpdatedState(onBack)
    val configure = LocalNativeRootHost.current?.configure ?: {}
    val configuration = LocalNativeNavigationConfiguration.current
    val nativeChanges = remember { mutableIntStateOf(0) }
    val coordinator = remember {
        UIKitTabCoordinator<T>(
            parentLocals = parentLocals,
            configure = configure,
            configuration = configuration,
            onTabSelected = { currentOnTabSelected(it) },
            onBack = { currentOnBack(it) },
            onNativeChange = { nativeChanges.intValue++ },
        )
    }
    val overlays = entries.mapIndexed { index, tabEntries ->
        key(index) { rememberOverlays(tabEntries, options) { currentOnBack(index) } }
    }

    // See PlatformNavDisplay: a tab selection or pop the app did not follow is undone here.
    nativeChanges.intValue
    SideEffect { coordinator.update(roots, entries, overlays, selectedTab, parentLocals, configuration) }
    DisposableEffect(coordinator) { onDispose { coordinator.dispose() } }

    // On an open iPhone Duo the tab bar only appears in the vertical bar when the tab bar
    // controller is not inside Compose, so it goes to NativeNavigationViewController's root.
    // The app's tabBar is composed here, in the display's own composition, so it keeps running
    // whichever tab is shown and can update the UITabs; it takes no space and shows nothing.
    RootOrEmbeddedContainer(coordinator.tabBarController, modifier) {
        CompositionLocalProvider(LocalDisplayTabs provides coordinator.tabs, content = tabBar)
    }
}
