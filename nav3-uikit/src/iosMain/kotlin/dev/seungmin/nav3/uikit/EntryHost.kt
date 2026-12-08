@file:OptIn(ExperimentalNativeApi::class)

package dev.seungmin.nav3.uikit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.uikit.ComposeUIViewControllerConfiguration
import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.get
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import platform.UIKit.UIAction
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationOverFullScreen
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UIModalTransitionStyleCrossDissolve
import platform.UIKit.UINavigationItem
import platform.UIKit.UIPresentationController
import platform.UIKit.UISheetPresentationController
import platform.UIKit.UIViewController
import platform.UIKit.hidesBottomBarWhenPushed
import platform.UIKit.navigationItem
import platform.UIKit.presentationController
import platform.UIKit.sheetPresentationController
import platform.UIKit.systemBackgroundColor
import platform.darwin.NSObject

/** The locals at the NativeNavDisplay call site, shared by every hosted controller. */
internal class ParentLocals(initial: CompositionLocalContext) {
    var value by mutableStateOf(initial)
}

/**
 * What every host of one coordinator shares: the app's controller configuration and callbacks into
 * the coordinator. The callbacks must not hold the coordinator strongly, because hosted content
 * reaches them.
 */
internal class HostEnvironment(
    val parentLocals: ParentLocals,
    val configure: ComposeUIViewControllerConfiguration.() -> Unit,
    /** An entry's back handlers or [NativeTabBarHidden] calls changed. */
    val onEntryChromeChanged: () -> Unit,
    /** An entry's content left composition. */
    val onContentLeft: () -> Unit,
)

/**
 * One back stack entry hosted in its own Compose-backed UIViewController.
 *
 * Kotlin/Native cannot collect reference cycles that pass through Objective-C objects, so nothing
 * reachable from [viewController] or from a UIKit delegate may point back at this host or at the
 * coordinator with a strong reference. The controller's content only sees [EntryContent] and
 * [ParentLocals]; delegates and callbacks hold weak references.
 *
 * An entry that a scene strategy shows in an overlay scene is hosted with that scene's content
 * ([overlay]) over a clear, full-screen controller, so the screens below stay visible. A sheet
 * entry is hosted with its own content, like a pushed entry.
 */
internal class EntryHost<T : Any>(
    entry: NavEntry<T>,
    overlay: (@Composable () -> Unit)?,
    environment: HostEnvironment,
) {
    val contentKey: Any = entry.contentKey

    /** The environment of the coordinator that shows this host. */
    var environment: HostEnvironment = environment
        private set

    /** Entries keep the presentation they were created with. */
    val isOverlay: Boolean = overlay != null

    private val content = EntryContent(entry, overlay, environment)
    private var presentationDelegate: SheetPresentationDelegate<T>? = null

    val viewController: UIViewController =
        hostedController(content, environment, transparent = isOverlay)

    /**
     * The back action the coordinator gave this entry's navigation item. Its handler holds this
     * host and the coordinator weakly.
     */
    var backAction: UIAction? = null

    /**
     * Whether the entry is the root of its navigation stack, as the coordinator last set it.
     * [NativeNavigation.TabBarHidden] has no effect on a root, but UIKit would hide the tab bar
     * for a root controller with `hidesBottomBarWhenPushed`.
     */
    var isRoot: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            applyMetadata()
        }

    /** Whether the entry is pushed, rather than presented. */
    val isPushed: Boolean
        get() = content.pushed

    /**
     * Whether the entry's content is in composition. It stays there after [retire] until the
     * controller's composition runs again or Compose disposes it.
     */
    val isComposed: Boolean
        get() = content.composed

    /** Whether the native navigation bar is shown while this entry is on top. */
    val showsNavigationBar: Boolean
        get() = content.navigationBarShown

    /**
     * Whether the entry's content has an enabled back handler (`NavigationBackHandler`,
     * `BackHandler`, an open `ModalBottomSheet`, ...). UIKit must then not pop the entry on its
     * own; [dispatchBack] hands the back event to that handler instead.
     */
    val interceptsBack: Boolean
        get() = content.backInput.hasEnabledHandlers

    /** Whether the entry's content hides the tab bar with [NativeTabBarHidden]. */
    val requestsTabBarHidden: Boolean
        get() = content.tabBarRequests.hidden

    /**
     * Whether UIKit hides the tab bar while this entry is in its navigation stack, from
     * [NativeNavigation.TabBarHidden] metadata. Never on a root.
     */
    val hidesTabBarWhenPushed: Boolean
        get() = viewController.hidesBottomBarWhenPushed

    fun dispatchBack() {
        content.backInput.back()
    }

    init {
        viewController.view.backgroundColor =
            if (isOverlay) UIColor.clearColor else UIColor.systemBackgroundColor
        NativeNavDiagnostics.track(viewController)
        val navigationItem = viewController.navigationItem
        content.navigationItem = WeakReference(navigationItem)
        // Once, before the push: later metadata carries a new lambda whenever the back stack
        // changes, and running it again would undo what the content changed since.
        entry.metadata[NativeNavigationItemKey]?.invoke(navigationItem)
        applyMetadata()
    }

    fun update(newEntry: NavEntry<T>, overlay: (@Composable () -> Unit)?) {
        val metadataChanged = newEntry.metadata != content.entry.metadata
        content.entry = newEntry
        // An overlay whose scene is gone keeps its presentation and shows the entry directly.
        if (isOverlay) content.overlay = overlay
        if (metadataChanged) applyMetadata()
    }

    fun configureAsModal(coordinator: UIKitNavigationCoordinator<T>) {
        content.pushed = false
        if (isOverlay) {
            viewController.modalPresentationStyle = UIModalPresentationOverFullScreen
            viewController.modalTransitionStyle = UIModalTransitionStyleCrossDissolve
            return
        }
        viewController.modalPresentationStyle = UIModalPresentationPageSheet
        // Each presentation can have its own presentation controller, so a host that is presented
        // again after the user dismissed it is set up again.
        viewController.sheetPresentationController?.let { controller ->
            content.entry.metadata[NativeSheetKey]?.invoke(controller)
            content.sheetPresentation = WeakReference(controller)
        }
        // UIKit holds presentation delegates weakly, so this host keeps it alive.
        val delegate = SheetPresentationDelegate(this, coordinator)
        presentationDelegate = delegate
        viewController.presentationController?.delegate = delegate
    }

    /** Removes the entry's content from composition. Call once the controller is off screen. */
    fun retire() {
        content.active = false
    }

    /**
     * Shows [newEntry] again after [retire], for the coordinator with [environment]. The content
     * has not left composition yet, so it continues with its state.
     */
    fun reactivate(newEntry: NavEntry<T>, overlay: (@Composable () -> Unit)?, environment: HostEnvironment) {
        content.active = true
        if (environment !== this.environment) {
            this.environment = environment
            content.backInput.onChanged = environment.onEntryChromeChanged
            content.tabBarRequests.onChanged = environment.onEntryChromeChanged
            // Made again by the new coordinator; this one calls the old coordinator.
            backAction = null
        }
        update(newEntry, overlay)
    }

    private fun applyMetadata() {
        viewController.hidesBottomBarWhenPushed =
            !isRoot && content.entry.metadata[NativeNavigation.TabBarHidden] == true
    }
}

private class EntryContent<T : Any>(
    entry: NavEntry<T>,
    overlay: (@Composable () -> Unit)?,
    environment: HostEnvironment,
) {
    var entry by mutableStateOf(entry)
    var overlay by mutableStateOf(overlay)
    var active by mutableStateOf(true)
    var pushed by mutableStateOf(true)
    val backInput = EntryBackInput().apply { onChanged = environment.onEntryChromeChanged }

    /** The entry's [NativeTabBarHidden] calls. They outlive [retire], as the content does. */
    val tabBarRequests = TabBarHiddenRequests(environment.onEntryChromeChanged)

    /** Whether [entry]'s content is in composition; set from the composition itself. */
    var composed = false

    /** Called when the content leaves composition. Must not hold the coordinator strongly. */
    val onContentLeft = environment.onContentLeft

    // Weak: the controller keeps its navigation item, and a sheet presentation controller holds
    // the controller it presents, which would close a cycle through the controller's content.
    var navigationItem: WeakReference<UINavigationItem>? = null
    var sheetPresentation by mutableStateOf<WeakReference<UISheetPresentationController>?>(null)

    /** Whether the native navigation bar is shown for the entry: pushed, with the bar's metadata. */
    val navigationBarShown: Boolean
        get() = pushed && entry.metadata[NativeNavigation.NavigationBar] == true
}

/** Reports whether an entry's content handles back, and delivers native back actions to it. */
internal class EntryBackInput : NavigationEventInput() {
    var hasEnabledHandlers = false
        private set

    /** Called when [hasEnabledHandlers] changes. Must not hold the coordinator strongly. */
    var onChanged: (() -> Unit)? = null

    override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
        this.hasEnabledHandlers = hasEnabledHandlers
        onChanged?.invoke()
    }

    fun back() {
        if (hasEnabledHandlers) dispatchOnBackCompleted()
    }
}

// A top-level function so the content lambda cannot capture the EntryHost.
@OptIn(ExperimentalComposeUiApi::class)
private fun <T : Any> hostedController(
    content: EntryContent<T>,
    environment: HostEnvironment,
    transparent: Boolean,
): UIViewController {
    val parentLocals = environment.parentLocals
    val configure = environment.configure
    return ComposeUIViewController(
        configure = {
            // The app's root controller already checked Info.plist. Hosted controllers skip the
            // check so that an app which turned it off there is not stopped by it here.
            enforceStrictPlistSanityCheck = false
            configure()
            if (transparent) opaque = false
        },
    ) {
        // Each UIViewController is a separate composition. Re-provide the locals from where
        // NativeNavDisplay was called (theme, DI, ...), then restore this controller's own
        // platform locals (lifecycle, density, UIViewController, ...) on top of them.
        val ownLocals = currentCompositionLocalContext
        CompositionLocalProvider(parentLocals.value) {
            CompositionLocalProvider(ownLocals) {
                val navigationBarShown = content.navigationBarShown
                CompositionLocalProvider(
                    LocalNativeNavigationBarShown provides navigationBarShown,
                    LocalEntryNavigationItem provides
                        if (navigationBarShown) content.navigationItem?.value else null,
                    LocalEntrySheetPresentation provides content.sheetPresentation?.value,
                    LocalTabBarHiddenRequests provides content.tabBarRequests,
                ) {
                    val dispatcherOwner = LocalNavigationEventDispatcherOwner.current
                    DisposableEffect(dispatcherOwner) {
                        val dispatcher = dispatcherOwner?.navigationEventDispatcher
                        dispatcher?.addInput(content.backInput)
                        onDispose { dispatcher?.removeInput(content.backInput) }
                    }
                    // Leaving composition here is what lets Navigation 3 run the decorators' onPop.
                    if (content.active) {
                        // Reports when the content leaves, by recomposition after retire() or by
                        // Compose disposing the scene.
                        DisposableEffect(content) {
                            content.composed = true
                            onDispose {
                                content.composed = false
                                content.onContentLeft()
                            }
                        }
                        val overlay = content.overlay
                        if (overlay != null) overlay() else content.entry.Content()
                    }
                }
            }
        }
    }
}

private class SheetPresentationDelegate<T : Any>(
    host: EntryHost<T>,
    coordinator: UIKitNavigationCoordinator<T>,
) : NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
    private val host = WeakReference(host)
    private val coordinator = WeakReference(coordinator)

    override fun presentationControllerShouldDismiss(presentationController: UIPresentationController): Boolean =
        host.value?.interceptsBack != true

    override fun presentationControllerDidAttemptToDismiss(presentationController: UIPresentationController) {
        host.value?.dispatchBack()
    }

    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) {
        val host = host.value ?: return
        coordinator.value?.onSheetDismissedByUser(host)
    }
}
