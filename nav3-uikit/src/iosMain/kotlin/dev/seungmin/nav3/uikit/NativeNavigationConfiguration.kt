package dev.seungmin.nav3.uikit

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import platform.UIKit.UINavigationController
import platform.UIKit.UITab
import platform.UIKit.UITabBarController
import platform.UIKit.UIViewController

/** How the displays show their screens on iOS. */
public enum class NativeContainers {
    /** UIKit's containers: `UINavigationController`, `UITabBarController` and native sheets. */
    UIKit,

    /**
     * Compose, as on Android and desktop: [NativeNavDisplay] is a `NavDisplay`, [NativeTabDisplay]
     * shows `tabBar` below a `NavDisplay`, and [NativeSheetSceneStrategy] returns no scene.
     */
    Compose,
}

/**
 * How the native containers that the displays create look. Each function is called once for each
 * container, before it is shown. Do not keep the container, and do not change what the library
 * manages, which is listed for each function. With [NativeContainers.Compose] there are no native
 * containers, so the functions are never called.
 */
public class NativeNavigationConfiguration(
    /** Which containers the displays use. Choose it once, before the displays are composed. */
    public val containers: NativeContainers = NativeContainers.UIKit,
    /**
     * Configures each `UINavigationController`: that of every [NativeNavDisplay] and of every tab.
     * The library manages `delegate`, `viewControllers`, `navigationBarHidden` and whether the pop
     * gesture recognizers are enabled. It leaves `navigationBar.prefersLargeTitles` off.
     */
    public val navigationController: (UINavigationController) -> Unit = {},
    /**
     * Configures each `UITabBarController` of [NativeTabDisplay]. The library manages `delegate`,
     * `tabs`, `selectedTab` and whether the tab bar is hidden, for [NativeTabBarHidden].
     */
    public val tabBarController: (UITabBarController) -> Unit = {},
    /**
     * Makes the `UITab` of one tab. Called when the tab is created and again when its root key
     * changes; the returned tab replaces the previous one. A tab whose root key changes also gets a
     * new `UINavigationController`, for which [navigationController] runs first, so
     * [NativeTabContext.viewController] differs from the previous call's. The tab must have
     * [NativeTabContext.identifier] and a view controller provider that returns
     * [NativeTabContext.viewController]. A `UISearchTab` works too. By default the title is the
     * root key's `toString()` and there is no image.
     */
    public val tab: (NativeTabContext) -> UITab = ::defaultTab,
)

/** One tab of a [NativeTabDisplay], as [NativeNavigationConfiguration.tab] receives it. */
public class NativeTabContext internal constructor(
    /** The tab's position in `backStacks` or `tabRoots`. */
    public val index: Int,
    /** The tab's root key, or `null` for a tab whose back stack is empty. */
    public val root: Any?,
    /** The identifier the returned `UITab` must have. Unique within the display. */
    public val identifier: String,
    /**
     * The tab's `UINavigationController`. A tab whose root key changes gets a new one, which
     * [NativeNavigationConfiguration.navigationController] has already configured.
     */
    public val viewController: UIViewController,
)

/**
 * The configuration that the displays below use. [NativeNavigationViewController] provides it. An
 * app that embeds the displays in its own `ComposeUIViewController` provides it there.
 */
public val LocalNativeNavigationConfiguration: ProvidableCompositionLocal<NativeNavigationConfiguration> =
    staticCompositionLocalOf { NativeNavigationConfiguration() }

private fun defaultTab(context: NativeTabContext): UITab {
    // The provider block, which UIKit keeps, captures only the controller.
    val controller = context.viewController
    return UITab(context.root?.toString() ?: "", null, context.identifier) { controller }
}
