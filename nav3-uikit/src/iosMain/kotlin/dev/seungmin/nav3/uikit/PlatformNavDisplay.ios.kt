package dev.seungmin.nav3.uikit

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.get
import androidx.navigation3.scene.rememberSceneState
import platform.UIKit.UIViewController

@Composable
internal actual fun <T : Any> PlatformNavDisplay(
    entries: List<NavEntry<T>>,
    modifier: Modifier,
    onBack: () -> Unit,
    options: NavDisplayOptions<T>,
) {
    if (LocalNativeNavigationConfiguration.current.containers == NativeContainers.Compose) {
        WithoutNativeLocals { ComposeNavDisplay(entries, modifier, onBack, options) }
    } else {
        UIKitNavDisplay(entries, modifier, onBack, options)
    }
}

/**
 * With [NativeContainers.Compose], screens see the locals as on other platforms, even when the
 * display is composed inside a screen of a display with UIKit containers.
 */
@Composable
internal fun WithoutNativeLocals(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalNativeNavigationBarShown provides false,
        LocalEntryNavigationItem provides null,
        LocalEntrySheetPresentation provides null,
        LocalDisplayTabs provides null,
        content = content,
    )
}

@Composable
private fun <T : Any> UIKitNavDisplay(
    entries: List<NavEntry<T>>,
    modifier: Modifier,
    onBack: () -> Unit,
    options: NavDisplayOptions<T>,
) {
    // The entries were decorated in the host composition, so Navigation 3's own pop tracking
    // decides when per-entry state (saveable state, ViewModels) is cleared. Each entry's content
    // is then composed inside its own UIViewController.
    val parentLocals = currentCompositionLocalContext
    val currentOnBack by rememberUpdatedState(onBack)
    val configure = LocalNativeRootHost.current?.configure ?: {}
    val configuration = LocalNativeNavigationConfiguration.current
    val nativeChanges = remember { mutableIntStateOf(0) }
    val sharedLocals = remember { ParentLocals(parentLocals) }
    val coordinator = remember {
        UIKitNavigationCoordinator<T>(
            parentLocals = sharedLocals,
            configure = configure,
            configureNavigationController = configuration.navigationController,
            onBack = { currentOnBack() },
            onNativeChange = { nativeChanges.intValue++ },
        )
    }
    val overlays = rememberOverlays(entries, options, onBack)

    // Reading the counter recomposes this display after every change UIKit made on its own, so the
    // effect below runs even when the app kept its back stack, and UIKit follows the entries again.
    nativeChanges.intValue
    SideEffect {
        sharedLocals.value = parentLocals
        coordinator.setEntries(entries, overlays)
    }
    DisposableEffect(coordinator) { onDispose { coordinator.dispose() } }

    EmbeddedContainer(coordinator.navigationController, modifier)
}

/**
 * Embeds a display's native container in Compose through UIKit interop. A UIKit view has no size
 * of its own to measure, so the container fills the space [modifier] leaves it, as `NavDisplay`
 * does with screens that fill the screen.
 */
@Composable
internal fun EmbeddedContainer(controller: UIViewController, modifier: Modifier) {
    UIKitViewController(
        factory = { controller },
        modifier = modifier.fillMaxSize(),
        properties = UIKitInteropProperties(
            interactionMode = UIKitInteropInteractionMode.NonCooperative,
            isNativeAccessibilityEnabled = true,
        ),
    )
}

/**
 * Which entries the scene strategies show other than by pushing them.
 *
 * [content] holds, by content key, the content of each entry that a strategy shows in an overlay
 * scene other than a native sheet, such as a dialog. [sheets] holds the content keys of the entries
 * that [NativeSheetSceneStrategy] shows. With [sheetStrategy], every entry with sheet metadata is a
 * sheet, also below the top of the back stack, where the strategies do not reach.
 */
internal class SceneOverlays(
    val content: Map<Any, @Composable () -> Unit>,
    val sheets: Set<Any>,
    val sheetStrategy: Boolean,
) {
    /** Whether [entry] is presented over the navigation stack instead of being pushed. */
    fun isModal(entry: NavEntry<*>): Boolean =
        entry.contentKey in content || isSheet(entry)

    private fun isSheet(entry: NavEntry<*>): Boolean =
        entry.contentKey in sheets ||
            (sheetStrategy && entry.metadata[NativeSheetSceneStrategy.Companion.SheetKey] == true)

    companion object {
        val None = SceneOverlays(emptyMap(), emptySet(), sheetStrategy = false)
    }
}

/**
 * Runs the scene strategies as `NavDisplay` does, so sheets, dialogs and other overlays come from
 * the same metadata and strategies on every platform. Overlay scenes of more than one entry are not
 * supported; their entries are pushed.
 */
@Composable
internal fun <T : Any> rememberOverlays(
    entries: List<NavEntry<T>>,
    options: NavDisplayOptions<T>,
    onBack: () -> Unit,
): SceneOverlays {
    if (entries.isEmpty()) return SceneOverlays.None
    val sceneState = rememberSceneState(
        entries = entries,
        sceneStrategies = options.sceneStrategies,
        sceneDecoratorStrategies = options.sceneDecoratorStrategies,
        onBack = onBack,
    )
    val sheetStrategy = options.sceneStrategies.any { it is NativeSheetSceneStrategy<*> }
    // Keyed on the overlays alone: comparing the whole scene state also compares every previous scene.
    return remember(sceneState.overlayScenes, sheetStrategy) {
        val content = mutableMapOf<Any, @Composable () -> Unit>()
        val sheets = mutableSetOf<Any>()
        sceneState.overlayScenes.forEach { scene ->
            val entry = scene.entries.singleOrNull() ?: return@forEach
            if (scene is NativeSheetScene<*>) sheets += entry.contentKey else content[entry.contentKey] = scene.content
        }
        SceneOverlays(content, sheets, sheetStrategy)
    }
}
