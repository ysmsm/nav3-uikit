package dev.seungmin.nav3.sample

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import dev.seungmin.nav3.uikit.LocalNativeNavigationItem
import dev.seungmin.nav3.uikit.LocalNativeTabs
import dev.seungmin.nav3.uikit.NativeNavigation
import dev.seungmin.nav3.uikit.NativeSheetSceneStrategy
import dev.seungmin.nav3.uikit.navigationItem
import dev.seungmin.nav3.uikit.sheet
import platform.UIKit.UIAction
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIImage
import platform.UIKit.UINavigationItemLargeTitleDisplayMode
import platform.UIKit.UISheetPresentationControllerDetent

actual fun screenBar(title: String, large: Boolean): Map<String, Any> =
    NativeNavigation.navigationItem {
        it.title = title
        it.largeTitleDisplayMode = if (large) {
            UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeAlways
        } else {
            UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeNever
        }
    }

actual fun sheet(medium: Boolean): Map<String, Any> =
    NativeSheetSceneStrategy.sheet {
        it.detents = if (medium) {
            listOf(UISheetPresentationControllerDetent.mediumDetent(), UISheetPresentationControllerDetent.largeDetent())
        } else {
            listOf(UISheetPresentationControllerDetent.largeDetent())
        }
        it.prefersGrabberVisible = true
    }

@Composable
actual fun AppTabBar(roots: List<Any?>, selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) {
    // Null where the display draws tabBar, with NativeContainers.Compose.
    val tabs = LocalNativeTabs.current ?: return TabBar(roots, selected, badges, onSelect)
    tabs.forEachIndexed { index, tab ->
        val badge = badges.getOrNull(index)
        // Keyed on the tab: a tab whose root changes is a new UITab, which gets the badge again.
        DisposableEffect(tab, badge) {
            tab.badgeValue = badge
            onDispose { tab.badgeValue = null }
        }
    }
}

@Composable
actual fun ToolbarItems(count: Int, onAdd: () -> Unit) {
    // Null unless the native bar is shown for this entry.
    val item = LocalNativeNavigationItem.current ?: return

    val title = "Toolbar $count"
    DisposableEffect(item, title) {
        val previous = item.title
        item.title = title
        onDispose { item.title = previous }
    }

    // UIKit keeps the button and its handler, so the handler reads the latest callback.
    val latestOnAdd by rememberUpdatedState(onAdd)
    DisposableEffect(item) {
        item.rightBarButtonItems = listOf(barButton("Add", "plus") { latestOnAdd() })
        onDispose { item.rightBarButtonItems = null }
    }
}

@Composable
actual fun TripItems(saved: Boolean, onSave: () -> Unit) {
    val item = LocalNativeNavigationItem.current ?: return
    val latestOnSave by rememberUpdatedState(onSave)
    DisposableEffect(item, saved) {
        val save = barButton("Save", if (saved) "heart.fill" else "heart") { latestOnSave() }
        val share = barButton("Share", "square.and.arrow.up") {}
        // UIKit lays out right bar button items from the trailing edge.
        item.rightBarButtonItems = listOf(share, save)
        onDispose { item.rightBarButtonItems = null }
    }
}

/** A bar button whose accessibility label is [title]. Its handler must not capture a controller. */
private fun barButton(title: String, systemImage: String, onClick: () -> Unit): UIBarButtonItem =
    UIBarButtonItem(
        primaryAction = UIAction.actionWithTitle(
            title = title,
            image = UIImage.systemImageNamed(systemImage),
            identifier = null,
            handler = { _ -> onClick() },
        ),
    )
