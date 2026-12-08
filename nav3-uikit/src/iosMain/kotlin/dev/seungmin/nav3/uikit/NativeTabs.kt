package dev.seungmin.nav3.uikit

import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.compositionLocalOf
import platform.UIKit.UITab

/**
 * The `UITab`s of the [NativeTabDisplay] whose `tabBar` is being composed, by tab index, on iOS with
 * [NativeContainers.UIKit]; `null` elsewhere (including with [NativeContainers.Compose], where
 * `tabBar` is drawn). Inside `tabBar` it is never `null` with UIKit containers: it may be empty
 * before the tabs exist, and it changes when tabs are added, removed or replaced after a root key
 * change, so key effects on the tab. Content sets properties such as `badgeValue`, `title` and
 * `image` from effects; [NativeNavigationConfiguration.tab] still makes each tab.
 */
public val LocalNativeTabs: CompositionLocal<List<UITab>?> get() = LocalDisplayTabs

internal val LocalDisplayTabs = compositionLocalOf<List<UITab>?> { null }
