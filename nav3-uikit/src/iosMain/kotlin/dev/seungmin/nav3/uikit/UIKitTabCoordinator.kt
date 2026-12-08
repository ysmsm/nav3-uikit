package dev.seungmin.nav3.uikit

import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.uikit.ComposeUIViewControllerConfiguration
import androidx.navigation3.runtime.NavEntry
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlinx.cinterop.ObjCSignatureOverride
import platform.UIKit.UITab
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.NSObject

/**
 * Keeps a [UITabBarController] in sync with the tabs of [NativeTabDisplay]. Each tab is a
 * [UIKitNavigationCoordinator], so pushes, pops, sheets, and overlays inside a tab work exactly as
 * in [NativeNavDisplay].
 *
 * The caller owns the selection, as `NavDisplay`'s caller owns the back stack: a tap on another
 * tab only reports its index through [onTabSelected], and [update] selects the tab the caller then
 * asks for. Native pops inside a tab are applied by UIKit first and reported through [onBack];
 * [onNativeChange] makes the display call [update] again, which undoes a pop the caller did not
 * follow.
 *
 * The app makes each tab's [UITab] through [NativeNavigationConfiguration.tab], once when the tab
 * is created and again when its root key changes. A tab whose root key changes also gets a new
 * navigator, and so a new `UINavigationController`: UIKit does not let two [UITab]s share a view
 * controller, and the new root replaces the tab's whole stack anyway. An entry of the old stack
 * that is in the new one moves over with its host (see [RetiredHosts]).
 *
 * [tabs] holds the current [UITab]s as Compose state, for [LocalNativeTabs].
 */
internal class UIKitTabCoordinator<T : Any>(
    parentLocals: CompositionLocalContext,
    private val configure: ComposeUIViewControllerConfiguration.() -> Unit,
    configuration: NativeNavigationConfiguration,
    private val onTabSelected: (index: Int) -> Unit,
    private val onBack: (tab: Int) -> Unit,
    private val onNativeChange: () -> Unit,
) {
    val tabBarController = UITabBarController()

    /** Shared by every tab's navigator. */
    private val parentLocals = ParentLocals(parentLocals)

    /**
     * Shared by every tab's navigator, so that a tab's new navigator shows an entry with the host
     * of the navigator it replaces while that host's content is still composed.
     */
    private val retiredHosts = RetiredHosts<T>()
    private val navigators = mutableListOf<UIKitNavigationCoordinator<T>>()
    private val uiTabs = mutableListOf<UITab>()

    /** The tabs as UIKit shows them, by index; empty until the first [update]. */
    var tabs: List<UITab> by mutableStateOf(emptyList())
        private set

    /** The root key each tab's [UITab] was made for. */
    private val tabRoots = mutableListOf<Any?>()
    private var disposed = false

    // UIKit holds the delegate weakly, so the coordinator keeps it alive.
    private val delegate = TabBarDelegate(this)

    init {
        tabBarController.delegate = delegate
        configuration.tabBarController(tabBarController)
    }

    /**
     * Shows one tab per element of [roots], each with the [entries] of the same index. A tab whose
     * root key differs from the last update gets a new navigator and a new [UITab] from
     * [configuration]; its old navigator is disposed. Its new stack shows without a transition.
     */
    fun update(
        roots: List<Any?>,
        entries: List<List<NavEntry<T>>>,
        overlays: List<SceneOverlays>,
        selectedTab: Int,
        parentLocals: CompositionLocalContext,
        configuration: NativeNavigationConfiguration,
    ) {
        if (disposed) return
        this.parentLocals.value = parentLocals
        if (roots.size != navigators.size) resize(roots, configuration)

        val replaced = mutableListOf<UIKitNavigationCoordinator<T>>()
        roots.forEachIndexed { index, root ->
            if (tabRoots[index] != root) {
                // UIKit does not let the new UITab return the controller the old one still owns.
                val navigator = makeNavigator(index, configuration)
                replaced += navigators[index]
                navigators[index] = navigator
                tabRoots[index] = root
                uiTabs[index] = makeTab(configuration, index, root, navigator.navigationController)
            }
        }
        if (replaced.isNotEmpty()) {
            // A sheet of an old stack would otherwise stay up, presented from the tab bar
            // controller, and keep the new stack from presenting its own.
            replaced.forEach { old ->
                if (old.navigationController.presentedViewController != null) {
                    old.navigationController.dismissViewControllerAnimated(false, completion = null)
                }
            }
            tabBarController.setTabs(uiTabs.toList(), animated = false)
            tabs = uiTabs.toList()
            replaced.forEach { it.dispose() }
        }

        roots.indices.forEach { index ->
            // Only the tab that stays on screen animates. UIKit leaves a tab's transition half
            // done when the tab is switched away during it, with the old screens still stacked.
            navigators[index].setEntries(entries[index], overlays[index], animate = index == selectedTab)
        }

        val wanted = uiTabs[selectedTab]
        if (tabBarController.selectedTab != wanted) tabBarController.selectedTab = wanted
    }

    fun dispose() {
        disposed = true
        tabBarController.delegate = null
        navigators.forEach { it.dispose() }
        navigators.clear()
        retiredHosts.clear()
    }

    /**
     * Whether UIKit may select [tab] itself. Only the selected tab may be selected again, which
     * makes UIKit pop that tab to its root. Another tab is reported to the caller and selected by
     * [update] if the caller follows.
     */
    fun shouldSelect(tab: UITab): Boolean {
        if (tab.identifier == tabBarController.selectedTab?.identifier) return true
        val index = uiTabs.indexOfFirst { it.identifier == tab.identifier }
        if (index != -1) onTabSelected(index)
        return false
    }

    /** Adds or removes tabs at the end; the tabs that stay keep their screens. */
    private fun resize(roots: List<Any?>, configuration: NativeNavigationConfiguration) {
        while (navigators.size > roots.size) {
            navigators.removeLast().dispose()
            uiTabs.removeLast()
            tabRoots.removeLast()
        }
        for (index in navigators.size until roots.size) {
            val navigator = makeNavigator(index, configuration)
            navigators += navigator
            uiTabs += makeTab(configuration, index, roots[index], navigator.navigationController)
            tabRoots += roots[index]
        }
        tabBarController.setTabs(uiTabs.toList(), animated = false)
        tabs = uiTabs.toList()
    }

    /** Makes the navigator of tab [index], with a new `UINavigationController`. */
    private fun makeNavigator(
        index: Int,
        configuration: NativeNavigationConfiguration,
    ): UIKitNavigationCoordinator<T> {
        // The navigators must not capture this coordinator.
        val onBack = onBack
        val onNativeChange = onNativeChange
        return UIKitNavigationCoordinator(
            parentLocals = parentLocals,
            configure = configure,
            configureNavigationController = configuration.navigationController,
            onBack = { onBack(index) },
            onNativeChange = onNativeChange,
            retiredHosts = retiredHosts,
        )
    }
}

// A top-level function so nothing the app's tab, or its provider block, keeps can reach the
// coordinator.
private fun makeTab(
    configuration: NativeNavigationConfiguration,
    index: Int,
    root: Any?,
    controller: UIViewController,
): UITab {
    val identifier = "tab-$index"
    val tab = configuration.tab(NativeTabContext(index, root, identifier, controller))
    check(tab.identifier == identifier) {
        "NativeNavigationConfiguration.tab returned a UITab with identifier \"${tab.identifier}\" " +
            "for tab $index; it must use NativeTabContext.identifier (\"$identifier\")"
    }
    return tab
}

@OptIn(ExperimentalNativeApi::class)
private class TabBarDelegate(
    coordinator: UIKitTabCoordinator<*>,
) : NSObject(), UITabBarControllerDelegateProtocol {
    private val coordinator = WeakReference(coordinator)

    @ObjCSignatureOverride
    override fun tabBarController(tabBarController: UITabBarController, shouldSelectTab: UITab): Boolean =
        coordinator.value?.shouldSelect(shouldSelectTab) ?: true
}
