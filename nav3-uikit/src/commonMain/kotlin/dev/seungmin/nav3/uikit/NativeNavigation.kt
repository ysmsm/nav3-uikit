package dev.seungmin.nav3.uikit

import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.metadata

/**
 * [NavEntry.metadata] keys that [NativeNavDisplay] and [NativeTabDisplay] read on iOS with UIKit
 * containers. Other platforms, and iOS with `NativeContainers.Compose`, ignore them, except
 * [TabBarHidden], which [NativeTabDisplay] reads everywhere.
 *
 * ```
 * entry<Detail>(metadata = NativeNavigation.navigationBar() + NativeNavigation.tabBarHidden()) { ... }
 * ```
 */
public object NativeNavigation {

    /**
     * Shows the native navigation bar while this entry is on top of a navigation stack. Entries
     * without it keep the bar hidden, so a screen that draws its own top app bar looks as it does
     * under `NavDisplay`. The app sets what the bar shows on iOS, through the entry's
     * `UINavigationItem`.
     */
    public object NavigationBar : NavMetadataKey<Boolean> {
        override fun toString(): String = "dev.seungmin.nav3.uikit.NavigationBar"
    }

    /**
     * Hides the tab bar of [NativeTabDisplay] while this entry is in its tab's back stack above the
     * tab's root, including while later entries are pushed on top of it. On iOS this is
     * `hidesBottomBarWhenPushed`; on other platforms [NativeTabDisplay] leaves out `tabBar`.
     * A full-screen flow over the tabs, such as a checkout, is pushed on the selected tab with this
     * metadata on its first entry. A screen whose state decides calls [NativeTabBarHidden] instead.
     */
    public object TabBarHidden : NavMetadataKey<Boolean> {
        override fun toString(): String = "dev.seungmin.nav3.uikit.TabBarHidden"
    }

    public fun navigationBar(): Map<String, Any> = metadata { put(NavigationBar, true) }

    public fun tabBarHidden(): Map<String, Any> = metadata { put(TabBarHidden, true) }
}

/**
 * Whether the native navigation bar is shown for the current entry. It is `true` on iOS inside a
 * pushed entry with [NativeNavigation.NavigationBar] metadata. It is `false` in sheets, in
 * overlays, in other entries, on iOS with `NativeContainers.Compose` and on other platforms, where
 * a screen draws its own top app bar.
 */
public val LocalNativeNavigationBar: CompositionLocal<Boolean> get() = LocalNativeNavigationBarShown

internal val LocalNativeNavigationBarShown = compositionLocalOf { false }
