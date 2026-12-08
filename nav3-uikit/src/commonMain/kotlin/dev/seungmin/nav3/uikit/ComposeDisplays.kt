package dev.seungmin.nav3.uikit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

// The displays as Android and desktop show them, all in Compose. Other platforms always use them;
// iOS uses them with NativeContainers.Compose.

/**
 * Shows [entries] in a `NavDisplay` with every option. [NativeSheetSceneStrategy] is left out of
 * the scene strategies: without UIKit there is no native sheet, so the next strategy shows the
 * entry, as on platforms where the strategy returns no scene.
 */
@Composable
internal fun <T : Any> ComposeNavDisplay(
    entries: List<NavEntry<T>>,
    modifier: Modifier,
    onBack: () -> Unit,
    options: NavDisplayOptions<T>,
) {
    val sceneStrategies = remember(options.sceneStrategies) {
        options.sceneStrategies.filterNot { it is NativeSheetSceneStrategy<*> }
    }
    NavDisplay(
        entries = entries,
        modifier = modifier,
        contentAlignment = options.contentAlignment,
        sceneStrategies = sceneStrategies,
        sceneDecoratorStrategies = options.sceneDecoratorStrategies,
        sharedTransitionScope = options.sharedTransitionScope,
        sizeTransform = options.sizeTransform,
        transitionSpec = options.transitionSpec,
        popTransitionSpec = options.popTransitionSpec,
        predictivePopTransitionSpec = options.predictivePopTransitionSpec,
        onBack = onBack,
    )
}

/**
 * Shows the selected tab's [entries] in a `NavDisplay` with [tabBar] below it. [tabBar] is left
 * out while an entry above the tab's root has [NativeNavigation.TabBarHidden], or a screen calls
 * [NativeTabBarHidden].
 */
@Composable
internal fun <T : Any> ComposeTabDisplay(
    entries: List<List<NavEntry<T>>>,
    selectedTab: Int,
    onTabSelected: (index: Int) -> Unit,
    onBack: (tab: Int) -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
) {
    TabDisplayLayout(hidesTabBar(entries[selectedTab].map { it.metadata }), tabBar, modifier) {
        ComposeNavDisplay(entries[selectedTab], Modifier, onBack = { onBack(selectedTab) }, options)
    }

    // At the root of another tab, back returns to the first tab instead of leaving the app.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selectedTab != 0 && entries[selectedTab].size <= 1,
        onBackCompleted = { onTabSelected(0) },
    )
}

/**
 * Shows the whole single back stack of [entries] in a `NavDisplay` with [tabBar] below it. [tabBar]
 * is left out while an entry of the selected tab's part above its root has
 * [NativeNavigation.TabBarHidden], or a screen calls [NativeTabBarHidden].
 */
@Composable
internal fun <T : Any> ComposeStackTabDisplay(
    entries: List<NavEntry<T>>,
    parts: TabParts,
    onBack: () -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
) {
    // The whole back stack goes to NavDisplay, so back crosses from one tab to the one before it
    // exactly as it did before the app switched to this display.
    val selectedPart = parts.ranges[parts.selected]?.let { entries.subList(it.first, it.last + 1) }.orEmpty()
    TabDisplayLayout(hidesTabBar(selectedPart.map { it.metadata }), tabBar, modifier) {
        ComposeNavDisplay(entries, Modifier, onBack, options)
    }
}

/**
 * [content] above [tabBar]. [tabBar] is left out while [hiddenByMetadata] is true or a screen in
 * [content] calls [NativeTabBarHidden].
 */
@Composable
private fun TabDisplayLayout(
    hiddenByMetadata: Boolean,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val requests = remember { TabBarHiddenRequests() }
    Column(modifier) {
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(LocalTabBarHiddenRequests provides requests, content = content)
        }
        AnimatedVisibility(visible = !hiddenByMetadata && !requests.hidden) { tabBar() }
    }
}
