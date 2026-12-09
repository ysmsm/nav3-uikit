package dev.seungmin.nav3.sample

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.scene.SinglePaneSceneStrategy
import dev.seungmin.nav3.uikit.NativeNavigation
import dev.seungmin.nav3.uikit.NativeSheetSceneStrategy
import dev.seungmin.nav3.uikit.NativeTabBarHidden
import dev.seungmin.nav3.uikit.NativeTabDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Where the system put the vertical bar on iPhone Duo ("leading", "trailing"), or null. */
@Composable
expect fun verticalBarEdge(): String?

/**
 * The first screen of a full-screen flow over the tabs: pushed on the selected tab with the tab
 * bar hidden, which stays hidden for the screens pushed after it.
 */
@Serializable data object Focus : Route

/** A tab root with `tabBarHidden()`, which has no effect on a root: the tab bar stays shown. */
@Serializable data object FocusRoot : Route

/** A pushed screen that hides the tab bar from its state, with `NativeTabBarHidden`. */
@Serializable data object Panel : Route

/** [onSignOut], when set, adds a Sign out button to the Home tab. */
@Composable
fun TabsApp(onSignOut: (() -> Unit)? = null) {
    CompositionLocalProvider(LocalAccent provides Color(0xFF8A3FD1)) {
        val home = rememberNavBackStack(config, Home)
        val search = rememberNavBackStack(config, SearchHome)
        val profile = rememberNavBackStack(config, Profile)
        val backStacks = listOf(home, search, profile)
        var selected by rememberSaveable { mutableIntStateOf(0) }
        // Only the selected tab can be interacted with, so screens act on its back stack.
        val current: NavBackStack<NavKey> = backStacks[selected]
        val describe = { stack: List<NavKey> -> stack.joinToString(" > ") }
        val names = listOf("Home", "Search", "Profile")
        val selectTab = { tab: Int ->
            selected = tab
            EventLog.log("tab -> ${names[tab]}")
        }
        // Shown as the Search tab's badge, which changes while the app runs.
        var searchBadge by rememberSaveable { mutableIntStateOf(0) }
        // Outlives the screens, so a change scheduled from a screen still runs after it is gone.
        val appScope = rememberCoroutineScope()

        NativeTabDisplay(
            backStacks = backStacks,
            selectedTab = selected,
            onTabSelected = selectTab,
            tabBar = {
                AppTabBar(
                    roots = backStacks.map { it.firstOrNull() },
                    selected = selected,
                    onSelect = selectTab,
                    badges = listOf(null, searchBadge.takeIf { it > 0 }?.toString(), null),
                )
            },
            modifier = Modifier.fillMaxSize(),
            onBack = { tab ->
                backStacks[tab].removeLastOrNull()
                EventLog.log("onBack(${names[tab]}) -> ${describe(backStacks[tab])}")
            },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            sceneStrategies = remember {
                listOf(NativeSheetSceneStrategy(), DialogSceneStrategy(), SinglePaneSceneStrategy())
            },
            entryProvider = entryProvider {
                entry<Home>(metadata = screenBar("Home", large = true)) {
                    TabScreen(names[selected], describe(current)) {
                        onSignOut?.let { Button("Sign out", it) }
                        StateCounters()
                        Button("Open detail 1") { current += Detail(1) }
                        Button("Open settings sheet") { current += Settings }
                        Button("Go to Profile tab") { selected = 2 }
                        Button("Push detail 7 in Search tab") { search += Detail(7) }
                        Button("Open sheet in Search tab") { search += Settings }
                        Button("Open focus") { current += Focus }
                        // Switches away while UIKit still has the second push to apply.
                        Button("Push two and switch tab") {
                            appScope.launch {
                                home += Detail(1)
                                delay(150)
                                home += Detail(2)
                                selected = 1
                            }
                        }
                        LiveControllersButton()
                        EventList()
                    }
                }
                entry<SearchHome>(metadata = screenBar("Search", large = true)) {
                    TabScreen(names[selected], describe(current)) {
                        Button("Open detail 1") { current += Detail(1) }
                        Button("Open detail 2") { current += Detail(2) }
                    }
                }
                entry<Profile>(metadata = screenBar("Profile", large = true)) {
                    TabScreen(names[selected], describe(current)) {
                        Button("Go to Home tab") { selected = 0 }
                        Button("Open immersive") { current += Immersive }
                        Button("Search badge: $searchBadge") { searchBadge++ }
                        Button("Open panel") { current += Panel }
                        ExpandControls()
                    }
                }
                entry<Detail>(metadata = { screenBar("Detail ${it.id}") }) { key ->
                    val vm = viewModel { DetailViewModel(key.id) }
                    TabScreen(names[selected], describe(current)) {
                        Button("ViewModel taps: ${vm.taps}") { vm.taps++ }
                        Button("Push detail ${key.id + 1}") { current += Detail(key.id + 1) }
                        Button("Pop to root") { while (current.size > 1) current.removeLastOrNull() }
                        // Inside the focus flow: the new root is a screen below this one.
                        if (Focus in current) {
                            Button("Restart tab at focus") {
                                current.clear()
                                current += Focus
                            }
                            // The tab's root leaves, so this screen moves to the tab's new navigation stack.
                            if (current.firstOrNull() == Home) Button("Drop tab root") { current.remove(Home) }
                        }
                    }
                }
                entry<Settings>(metadata = sheet(medium = true)) {
                    TabScreen(names[selected], describe(current)) {
                        BasicText("Settings sheet", style = TextStyle(fontSize = 22.sp))
                        Button("Close sheet") { current.removeLastOrNull() }
                        // A new root while the sheet is still being dismissed, with the same sheet on top.
                        Button("Restart tab under sheet") {
                            val stack = current
                            appScope.launch {
                                stack.removeLastOrNull()
                                delay(100)
                                stack.clear()
                                stack += Focus
                                stack += Settings
                            }
                        }
                    }
                }
                entry<Focus>(metadata = screenBar("Focus") + NativeNavigation.tabBarHidden()) {
                    TabScreen(names[selected], describe(current)) {
                        BasicText("Tab bar hidden here", style = TextStyle(fontSize = 22.sp))
                        Button("Next step") { current += Detail(1) }
                        Button("Restart tab at focus root") {
                            current.clear()
                            current += FocusRoot
                        }
                        // The new root is the screen already shown, whose content is still composed.
                        Button("Restart tab at focus") {
                            current.clear()
                            current += Focus
                        }
                        BasicText("native=${nativeStackSizes() ?: "?"}")
                    }
                }
                entry<FocusRoot>(metadata = screenBar("Focus root") + NativeNavigation.tabBarHidden()) {
                    TabScreen(names[selected], describe(current)) {
                        BasicText("Tab bar shown on a root", style = TextStyle(fontSize = 22.sp))
                        Button("Next step") { current += Detail(1) }
                    }
                }
                entry<Panel>(metadata = screenBar("Panel")) {
                    TabScreen(names[selected], describe(current)) {
                        ExpandControls()
                        Button("Open focus") { current += Focus }
                    }
                }
                entry<Immersive> {
                    TabScreen(names[selected], describe(current)) {
                        BasicText("No navigation bar here", style = TextStyle(fontSize = 22.sp))
                        Button("Back") { current.removeLastOrNull() }
                    }
                }
            },
        )
    }
}

/** A toggle that hides the tab bar while it is expanded. */
@Composable
private fun ExpandControls() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    NativeTabBarHidden(hidden = expanded)
    Button(if (expanded) "Collapse" else "Expand") { expanded = !expanded }
}

/** [Screen] plus the insets and vertical bar edge the screen sees, for checking iPhone Duo. */
@Composable
private fun TabScreen(tab: String, backStack: String, content: @Composable () -> Unit) {
    Screen("$tab: $backStack") {
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val insets = WindowInsets.safeDrawing
        val edge = verticalBarEdge()
        with(density) {
            val l = insets.getLeft(this, direction).toDp().value.toInt()
            val t = insets.getTop(this).toDp().value.toInt()
            val r = insets.getRight(this, direction).toDp().value.toInt()
            val b = insets.getBottom(this).toDp().value.toInt()
            BasicText(
                "insets l=$l t=$t r=$r b=$b · host=${launchFlag("NAV3_HOST") ?: "root"} · bar=${edge ?: "none"}",
                style = TextStyle(fontSize = 12.sp, color = Color.Gray),
            )
        }
        content()
        // Last, so that it does not move the screen's buttons.
        BasicText(
            "container=${containerPlacement() ?: "?"}",
            style = TextStyle(fontSize = 12.sp, color = Color.Gray),
        )
        nativeTabBadges()?.let { BasicText("tabBadges=$it", style = TextStyle(fontSize = 12.sp, color = Color.Gray)) }
    }
}
