package dev.seungmin.nav3.uikit

import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.scene.SinglePaneSceneStrategy

/**
 * Shows entries with [sheet] metadata as native sheets on iOS. Each one is presented over the
 * screens below it, and dragging it down calls `onBack`. An enabled back handler in its content
 * stops the drag and receives the back event. On other platforms, and on iOS with
 * `NativeContainers.Compose`, this strategy returns no scene, so the next strategy in the list shows
 * the entry, as without this strategy.
 *
 * Add it before [SinglePaneSceneStrategy], as with [DialogSceneStrategy]:
 * ```
 * sceneStrategies = listOf(NativeSheetSceneStrategy(), DialogSceneStrategy(), SinglePaneSceneStrategy())
 * ```
 * The display recognises this strategy only when it is passed directly in `sceneStrategies`, not
 * inside a strategy combined with `then`.
 *
 * UIKit presents sheets above the navigation stack, so on iOS an entry that comes after a sheet in
 * the back stack is presented as a sheet too. The sheet's look is UIKit's default; set it on iOS
 * with `NativeSheetSceneStrategy.sheet(configure)`.
 */
public class NativeSheetSceneStrategy<T : Any> : SceneStrategy<T> {

    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        val lastEntry = entries.lastOrNull() ?: return null
        if (lastEntry.metadata[SheetKey] != true) return null
        return nativeSheetScene(lastEntry, entries.dropLast(1))
    }

    public companion object {
        /** Marks an entry to be shown by [NativeSheetSceneStrategy]. */
        public object SheetKey : NavMetadataKey<Boolean> {
            override fun toString(): String = "dev.seungmin.nav3.uikit.NativeSheetSceneStrategy.SheetKey"
        }

        public fun sheet(): Map<String, Any> = metadata { put(SheetKey, true) }
    }
}

/**
 * The scene that shows [entry] as a native sheet over [previousEntries], or `null` where there are
 * no native sheets.
 */
internal expect fun <T : Any> nativeSheetScene(
    entry: NavEntry<T>,
    previousEntries: List<NavEntry<T>>,
): Scene<T>?
