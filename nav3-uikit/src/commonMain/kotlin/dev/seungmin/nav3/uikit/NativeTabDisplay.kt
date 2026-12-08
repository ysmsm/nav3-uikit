package dev.seungmin.nav3.uikit

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultPredictivePopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import androidx.navigationevent.NavigationEvent

/**
 * Displays several Navigation 3 back stacks behind a tab bar, one back stack per tab, as in
 * Navigation 3's multiple back stack recipe.
 *
 * On iOS this is a `UITabBarController` whose tabs each hold a `UINavigationController` that
 * behaves like [NativeNavDisplay]: native pushes, swipe-back, sheets, overlays from
 * [sceneStrategies], and per-entry metadata from [NativeNavigation]. The system decides where the
 * tab bar goes: at the bottom on most iPhones, in the side bar on iPhone Duo, or as a sidebar where
 * one is available. The app makes each tab's `UITab`, with its title and image, in
 * `NativeNavigationConfiguration.tab`. Other platforms, and iOS with `NativeContainers.Compose`,
 * show the selected back stack in a `NavDisplay` with [tabBar] below it.
 *
 * The caller owns the selection and the back stacks, as `NavDisplay`'s caller owns its back stack.
 * When the user picks another tab in the tab bar, [onTabSelected] is called with its index, and the
 * display shows that tab once [selectedTab] changes. When UIKit pops a tab's screens on its own
 * (swipe-back, the back button, or tapping the selected tab again), [onBack] is called once per
 * removed entry with that tab's index. If the caller does not follow a pop, the display puts the
 * screens back.
 *
 * Every tab keeps its entries decorated while another tab is shown, so saveable state and
 * ViewModels survive tab switches. Entries of different tabs never share decorator state, even
 * when the same key is on two back stacks.
 *
 * A screen hides the tab bar from its metadata with [NativeNavigation.tabBarHidden], and from its
 * own state with [NativeTabBarHidden].
 *
 * On other platforms the `NavDisplay` receives the scene and transition parameters, and [tabBar]
 * is left out while an entry above the selected tab's root has [NativeNavigation.TabBarHidden] or
 * a screen calls [NativeTabBarHidden].
 * System back at the root of any tab but the first selects the first tab, as in Navigation 3's
 * multiple back stack recipe. iOS ignores the transition parameters.
 *
 * @param tabBar the tab bar on Android and desktop, and on iOS with `NativeContainers.Compose`.
 * With UIKit containers on iOS it is composed without taking space or showing anything, with
 * `LocalNativeTabs` set, so it can update the tabs.
 */
@Composable
public fun <T : Any> NativeTabDisplay(
    backStacks: List<List<T>>,
    selectedTab: Int,
    onTabSelected: (index: Int) -> Unit,
    tabBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    onBack: (tab: Int) -> Unit = { tab ->
        val backStack = backStacks[tab]
        if (backStack is MutableList<T>) {
            backStack.removeLastOrNull()
        }
    },
    entryDecorators: List<NavEntryDecorator<T>> =
        listOf(rememberSaveableStateHolderNavEntryDecorator()),
    sceneStrategies: List<SceneStrategy<T>> = remember { listOf(SinglePaneSceneStrategy()) },
    sceneDecoratorStrategies: List<SceneDecoratorStrategy<T>> = emptyList(),
    sharedTransitionScope: SharedTransitionScope? = null,
    sizeTransform: SizeTransform? = null,
    transitionSpec: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform =
        defaultTransitionSpec(),
    popTransitionSpec: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform =
        defaultPopTransitionSpec(),
    predictivePopTransitionSpec:
        AnimatedContentTransitionScope<Scene<T>>.(@NavigationEvent.SwipeEdge Int) -> ContentTransform =
        defaultPredictivePopTransitionSpec(),
    entryProvider: (key: T) -> NavEntry<T>,
) {
    require(backStacks.isNotEmpty()) { "NativeTabDisplay needs at least one tab" }
    require(selectedTab in backStacks.indices) { "selectedTab $selectedTab is not a tab index" }

    // Decorating every tab, not just the selected one, keeps the hidden tabs' entries out of
    // Navigation 3's pop handling while they are off screen.
    val entries = backStacks.mapIndexed { index, backStack ->
        key(index) { rememberTabEntries(index, backStack, entryDecorators, entryProvider) }
    }
    PlatformTabDisplay(
        roots = backStacks.map { it.firstOrNull() },
        entries = entries,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        onBack = onBack,
        options = NavDisplayOptions(
            contentAlignment = contentAlignment,
            sceneStrategies = sceneStrategies,
            sceneDecoratorStrategies = sceneDecoratorStrategies,
            sharedTransitionScope = sharedTransitionScope,
            sizeTransform = sizeTransform,
            transitionSpec = transitionSpec,
            popTransitionSpec = popTransitionSpec,
            predictivePopTransitionSpec = predictivePopTransitionSpec,
        ),
        tabBar = tabBar,
        modifier = modifier,
    )
}

/**
 * Displays one Navigation 3 back stack that holds several tabs, each starting at one of
 * [tabRoots], as the `TopLevelBackStack` of Navigation 3's `commonui` recipe does.
 *
 * This is the shape of an app that passes a single back stack to `NavDisplay` and draws its own
 * tab bar next to it: each tab's back stack starts at that tab's root key, and the back stack
 * holds the visited tabs one after another. For example, `[Home, Detail(1), Search, Detail(2)]`
 * holds the Home tab `[Home, Detail(1)]` and the Search tab `[Search, Detail(2)]`. The tab whose
 * root key comes last is the selected one, so the back stack is the only state the display reads.
 * [backStack] must start with one of the [tabRoots], because a key before the first tab root would
 * belong to no tab.
 *
 * When the user picks a tab, [onTabSelected] is called with its root key; pass what the app's own
 * tab bar called, such as the recipe's `addTopLevel`. [onBack] removes the last entry by default,
 * as in `NavDisplay`.
 *
 * On iOS this is the same `UITabBarController` as the `backStacks` overload, with each tab's
 * `UITab` made by `NativeNavigationConfiguration.tab`. Each tab shows its part of [backStack]; a
 * tab that occurs twice shows its last part, and a tab that is not in [backStack] is empty until it
 * is selected. When UIKit pops screens on its own, [onBack] is called once per removed entry; those
 * screens are always the last entries of [backStack], because only the selected tab is on screen.
 * UIKit has no back action at a tab's root, so the order of the tabs in [backStack] only matters on
 * other platforms.
 *
 * Other platforms, and iOS with `NativeContainers.Compose`, show the whole [backStack] in a
 * `NavDisplay` with [tabBar] below it, so system
 * back follows [backStack] exactly as it did under `NavDisplay`, including from one tab's root to
 * the tab before it. [tabBar] is left out while an entry of the selected tab's part above its root
 * has [NativeNavigation.TabBarHidden] or a screen calls [NativeTabBarHidden].
 *
 * The entries are decorated once, in [backStack] order, as `NavDisplay` decorates them. An entry
 * leaves composition and loses its decorator state when it leaves [backStack], so keep a tab's
 * entries in [backStack] while it is hidden if its screens should keep their state. To keep a
 * separate back stack per tab instead, use the `backStacks` overload.
 *
 * @param tabBar the tab bar on Android and desktop, and on iOS with `NativeContainers.Compose`.
 * With UIKit containers on iOS it is composed without taking space or showing anything, with
 * `LocalNativeTabs` set, so it can update the tabs.
 */
@Composable
public fun <T : Any> NativeTabDisplay(
    backStack: List<T>,
    tabRoots: List<T>,
    onTabSelected: (root: T) -> Unit,
    tabBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    onBack: () -> Unit = {
        if (backStack is MutableList<T>) {
            backStack.removeLastOrNull()
        }
    },
    entryDecorators: List<NavEntryDecorator<T>> =
        listOf(rememberSaveableStateHolderNavEntryDecorator()),
    sceneStrategies: List<SceneStrategy<T>> = remember { listOf(SinglePaneSceneStrategy()) },
    sceneDecoratorStrategies: List<SceneDecoratorStrategy<T>> = emptyList(),
    sharedTransitionScope: SharedTransitionScope? = null,
    sizeTransform: SizeTransform? = null,
    transitionSpec: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform =
        defaultTransitionSpec(),
    popTransitionSpec: AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform =
        defaultPopTransitionSpec(),
    predictivePopTransitionSpec:
        AnimatedContentTransitionScope<Scene<T>>.(@NavigationEvent.SwipeEdge Int) -> ContentTransform =
        defaultPredictivePopTransitionSpec(),
    entryProvider: (key: T) -> NavEntry<T>,
) {
    require(tabRoots.isNotEmpty()) { "NativeTabDisplay needs at least one tab" }
    require(backStack.isNotEmpty()) { "NativeTabDisplay backstack cannot be empty" }
    require(tabRoots.toSet().size == tabRoots.size) { "NativeTabDisplay tab roots must be distinct" }
    require(backStack.first() in tabRoots) {
        "NativeTabDisplay backstack must start with a tab root, but starts with ${backStack.first()}"
    }

    val entries = rememberDecoratedNavEntries(backStack, entryDecorators, entryProvider)
    PlatformStackTabDisplay(
        roots = tabRoots,
        entries = entries,
        parts = tabParts(backStack, tabRoots),
        onTabSelected = { onTabSelected(tabRoots[it]) },
        onBack = onBack,
        options = NavDisplayOptions(
            contentAlignment = contentAlignment,
            sceneStrategies = sceneStrategies,
            sceneDecoratorStrategies = sceneDecoratorStrategies,
            sharedTransitionScope = sharedTransitionScope,
            sizeTransform = sizeTransform,
            transitionSpec = transitionSpec,
            popTransitionSpec = popTransitionSpec,
            predictivePopTransitionSpec = predictivePopTransitionSpec,
        ),
        tabBar = tabBar,
        modifier = modifier,
    )
}

/**
 * Where each tab's part of a single back stack is: [ranges] holds, per tab, the indices of its last
 * part, or null for a tab that is not in the back stack. [selected] is the tab of the last part.
 */
internal class TabParts(val ranges: List<IntRange?>, val selected: Int)

internal fun <T : Any> tabParts(backStack: List<T>, roots: List<T>): TabParts {
    val ranges = MutableList<IntRange?>(roots.size) { null }
    var selected = 0
    var start = 0
    while (start < backStack.size) {
        var end = start + 1
        while (end < backStack.size && backStack[end] !in roots) end++
        val tab = roots.indexOf(backStack[start])
        // Keys before the first tab root are not shown.
        if (tab != -1) {
            ranges[tab] = start until end
            selected = tab
        }
        start = end
    }
    return TabParts(ranges, selected)
}

/**
 * Whether the tab bar is hidden for a tab whose back stack has entries with [metadata], first the
 * root's: when an entry above the root has [NativeNavigation.TabBarHidden], as with UIKit's
 * `hidesBottomBarWhenPushed`. The root's own metadata has no effect.
 */
internal fun hidesTabBar(metadata: List<Map<String, Any>>): Boolean =
    metadata.drop(1).any { it[NativeNavigation.TabBarHidden] == true }

/**
 * Shows [entries] split into tabs by [parts]. [roots] holds each tab's root key, which iOS passes
 * to `NativeNavigationConfiguration.tab`.
 */
@Composable
internal expect fun <T : Any> PlatformStackTabDisplay(
    roots: List<T>,
    entries: List<NavEntry<T>>,
    parts: TabParts,
    onTabSelected: (index: Int) -> Unit,
    onBack: () -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
)

@Composable
private fun <T : Any> rememberTabEntries(
    tab: Int,
    backStack: List<T>,
    entryDecorators: List<NavEntryDecorator<T>>,
    entryProvider: (key: T) -> NavEntry<T>,
): List<NavEntry<T>> {
    // Decorators are shared by all tabs and keep their state by content key. Prefixing the key
    // with the tab keeps two tabs showing the same destination apart.
    val entries = remember(backStack.toList()) {
        backStack.map { key ->
            val entry = entryProvider(key)
            NavEntry(key, "tab$tab/${entry.contentKey}", entry.metadata) { entry.Content() }
        }
    }
    return rememberDecoratedNavEntries(entries, entryDecorators)
}

/**
 * Shows one back stack per tab. [roots] holds each tab's root key, or `null` for a tab whose back
 * stack is empty, which iOS passes to `NativeNavigationConfiguration.tab`.
 */
@Composable
internal expect fun <T : Any> PlatformTabDisplay(
    roots: List<T?>,
    entries: List<List<NavEntry<T>>>,
    selectedTab: Int,
    onTabSelected: (index: Int) -> Unit,
    onBack: (tab: Int) -> Unit,
    options: NavDisplayOptions<T>,
    tabBar: @Composable () -> Unit,
    modifier: Modifier,
)
