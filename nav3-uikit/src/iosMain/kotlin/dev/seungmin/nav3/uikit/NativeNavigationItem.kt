package dev.seungmin.nav3.uikit

import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.metadata
import platform.UIKit.UINavigationItem

/**
 * Metadata key for a function that sets up the entry's `UINavigationItem`. It runs once, when the
 * entry's controller is created and before it is pushed. The title is then in place for the push
 * transition, for the next screen's back button and for the back button's history menu, even for
 * an entry whose view never loads. Later changes go through [LocalNativeNavigationItem].
 *
 * The library sets the item's `backAction`, which sends the back button to the entry's back
 * handlers, and replaces an action set here. Leading items hide the back button unless
 * `leftItemsSupplementBackButton` is set.
 */
public object NativeNavigationItemKey : NavMetadataKey<(UINavigationItem) -> Unit> {
    override fun toString(): String = "dev.seungmin.nav3.uikit.NativeNavigationItemKey"
}

/** Shows the native navigation bar for the entry, and sets up its `UINavigationItem` with [configure]. */
public fun NativeNavigation.navigationItem(configure: (UINavigationItem) -> Unit): Map<String, Any> =
    metadata {
        put(NativeNavigation.NavigationBar, true)
        put(NativeNavigationItemKey, configure)
    }

/**
 * The `UINavigationItem` of the entry being composed where [LocalNativeNavigationBar] is `true`,
 * and `null` elsewhere. Content changes it from effects, for example a title that follows loaded
 * data or buttons that follow state. Changes stay after the effect leaves composition, so undo them
 * in `onDispose`. A `UIAction` handler outlives recomposition: read the latest callback through
 * `rememberUpdatedState`, and do not capture the entry's controller in it.
 */
public val LocalNativeNavigationItem: CompositionLocal<UINavigationItem?> get() = LocalEntryNavigationItem

internal val LocalEntryNavigationItem = compositionLocalOf<UINavigationItem?> { null }
