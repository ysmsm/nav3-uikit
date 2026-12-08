package dev.seungmin.nav3.uikit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.OverlayScene
import androidx.navigation3.scene.Scene
import platform.UIKit.UISheetPresentationController

/**
 * Metadata key for a function that sets up the entry's `UISheetPresentationController`: detents,
 * grabber, corner radius and so on. It runs before the sheet is presented, and again if the
 * library presents the sheet again after the app kept an entry the user dragged down. It does not
 * run again when the entry's metadata changes. The library manages `modalPresentationStyle` and
 * the presentation controller's `delegate`.
 */
public object NativeSheetKey : NavMetadataKey<(UISheetPresentationController) -> Unit> {
    override fun toString(): String = "dev.seungmin.nav3.uikit.NativeSheetKey"
}

/** Marks the entry as a sheet, as [NativeSheetSceneStrategy.sheet] does, and sets it up with [configure]. */
public fun NativeSheetSceneStrategy.Companion.sheet(
    configure: (UISheetPresentationController) -> Unit,
): Map<String, Any> = metadata {
    put(NativeSheetSceneStrategy.Companion.SheetKey, true)
    put(NativeSheetKey, configure)
}

/**
 * The `UISheetPresentationController` of the sheet being composed, and `null` elsewhere. Content
 * uses it to change the sheet while it is shown, for example to select a detent in
 * `animateChanges`.
 */
public val LocalNativeSheetPresentation: CompositionLocal<UISheetPresentationController?>
    get() = LocalEntrySheetPresentation

internal val LocalEntrySheetPresentation = compositionLocalOf<UISheetPresentationController?> { null }

internal actual fun <T : Any> nativeSheetScene(
    entry: NavEntry<T>,
    previousEntries: List<NavEntry<T>>,
): Scene<T>? {
    // The root entry is always pushed; there is nothing to present a sheet from otherwise.
    if (previousEntries.isEmpty()) return null
    return NativeSheetScene(entry, previousEntries)
}

/**
 * The scene of an entry that the iOS displays present as a native sheet. The displays host the
 * entry's own content in the sheet; [content] is only used where a `NavDisplay` shows this scene.
 */
internal class NativeSheetScene<T : Any>(
    private val entry: NavEntry<T>,
    override val previousEntries: List<NavEntry<T>>,
) : OverlayScene<T> {
    override val key: Any = entry.contentKey
    override val entries: List<NavEntry<T>> = listOf(entry)
    override val overlaidEntries: List<NavEntry<T>> get() = previousEntries
    override val content: @Composable () -> Unit = { entry.Content() }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NativeSheetScene<*>) return false
        return entry == other.entry && previousEntries == other.previousEntries
    }

    override fun hashCode(): Int = entry.hashCode() * 31 + previousEntries.hashCode()

    override fun toString(): String = "NativeSheetScene(entry=$entry, previousEntries=$previousEntries)"
}
