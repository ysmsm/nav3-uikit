package dev.seungmin.nav3.uikit

import androidx.compose.runtime.Composable
import androidx.compose.ui.uikit.ComposeUIViewControllerConfiguration
import androidx.navigation3.runtime.NavEntry
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIAction
import platform.UIKit.UINavigationController
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import platform.UIKit.transitionCoordinator
import platform.darwin.NSObject

/**
 * Keeps a [UINavigationController] (plus a chain of presented sheets and overlays) in sync with
 * the decorated Navigation 3 entries.
 *
 * Direction 1, back stack to UIKit: [setEntries] diffs the entries against the hosted controllers
 * by `contentKey` and position, keeps the common prefix, and replaces the rest.
 *
 * Direction 2, UIKit to back stack: when UIKit removes controllers on its own (swipe-back, the
 * back button, dragging a sheet down), the hosts are dropped and [onBack] is called once per
 * removed entry. The resulting back stack change then diffs to a no-op. The app may also leave its
 * back stack as it is; [onNativeChange] then makes the display apply its entries again, which puts
 * the removed screens back.
 *
 * When the top entry's content has an enabled back handler, UIKit is not allowed to pop it; the
 * back action goes to that handler instead, as it would under `NavDisplay`.
 *
 * An entry that comes back while the host that showed it is still composed gets that host again
 * (see [RetiredHosts]), so that its content is never composed twice.
 */
internal class UIKitNavigationCoordinator<T : Any>(
    private val parentLocals: ParentLocals,
    configure: ComposeUIViewControllerConfiguration.() -> Unit,
    /** The app's [NativeNavigationConfiguration.navigationController]; called once, not kept. */
    configureNavigationController: (UINavigationController) -> Unit,
    private val onBack: () -> Unit,
    private val onNativeChange: () -> Unit,
    /** Shared by the navigators of a tab display; a standalone display has its own. */
    retiredHosts: RetiredHosts<T>? = null,
    /**
     * Called after the top pushed entry or its [NativeTabBarHidden] calls may have changed. Must
     * not hold a tab coordinator strongly, because hosted content reaches it.
     */
    private val onTopChromeChanged: () -> Unit = {},
) {
    private val retired = retiredHosts ?: RetiredHosts()
    private val ownsRetired = retiredHosts == null

    val navigationController: UINavigationController =
        ContainerNavigationController(onAppear = weakly(this) { it.onContainerAppeared() })

    private val environment = HostEnvironment(
        parentLocals = parentLocals,
        configure = configure,
        onEntryChromeChanged = weakly(this) { it.updateTopChrome() },
        onContentLeft = retired.onContentLeft,
    )

    private val stack = mutableListOf<EntryHost<T>>()
    private val modals = mutableListOf<EntryHost<T>>()

    /** Hosts being animated out; their content stays composed until the transition ends. */
    private val retiring = mutableListOf<EntryHost<T>>()

    /**
     * Hosts UIKit removed on its own. They stay composed until the next [setEntries], so that when
     * the app keeps their entries, the same hosts go back instead of new ones composing the same
     * entries while the old content is still in composition.
     */
    private val detached = mutableListOf<EntryHost<T>>()

    private var latestEntries: List<NavEntry<T>> = emptyList()
    private var latestOverlays: SceneOverlays = SceneOverlays.None
    private var latestAnimate = true
    private var modalTransitionInFlight = false

    /**
     * The entries need a new host for an entry that a retired host still composes, shown another
     * way. They are applied again once that content has left composition.
     */
    private var waitingForRetired = false
    private val onRetiredContentLeft = weakly(this) { it.retiredContentLeft() }

    /**
     * A stack given to UIKit while a transition was running reaches UIKit in one of two ways, and
     * either way UIKit reports the end of the running transition with `didShow` while its stack is
     * not yet the hosts'. That `didShow` is no pop of the user's.
     *
     * - [settingNativeStack]: UIKit ends the running transition inside the `setViewControllers`
     *   call (iOS 26 and later).
     * - [pendingTop]: UIKit keeps its stack and applies the call after the running transition,
     *   then calls `didShow` again (iOS 18). This is the top controller of that call.
     */
    private var settingNativeStack = false
    private var pendingTop: UIViewController? = null

    /** A transition this coordinator started has not reported `didShow` yet. */
    private var transitionInFlight = false

    /** A modal is waiting for the container to be in a window, which it needs to be presented. */
    private var waitingForWindow = false
    private var hasApplied = false
    private var disposed = false

    /** Whether the top pushed entry hides the tab bar with [NativeTabBarHidden]. */
    val topRequestsTabBarHidden: Boolean
        get() = stack.lastOrNull()?.requestsTabBarHidden == true

    /**
     * Whether UIKit hides the tab bar for the stack, because an entry above the root has
     * [NativeNavigation.TabBarHidden] metadata (`hidesBottomBarWhenPushed`).
     */
    val hidesTabBarByMetadata: Boolean
        get() = stack.any { it.hidesTabBarWhenPushed }

    // The full-width content swipe exists from iOS 26.
    @OptIn(ExperimentalForeignApi::class)
    private val hasContentPopGesture =
        navigationController.respondsToSelector(NSSelectorFromString("interactiveContentPopGestureRecognizer"))

    // UIKit holds delegates weakly, so the coordinator keeps them alive.
    private val navigationDelegate = NavigationDelegate(this)

    init {
        navigationController.delegate = navigationDelegate
        navigationController.setNavigationBarHidden(true, animated = false)
        configureNavigationController(navigationController)
        retired.addListener(onRetiredContentLeft)
    }

    /**
     * Shows [entries]. [overlays] tells which entries the scene strategies show as sheets or in
     * other overlay scenes. With [animate] false, the change is applied without a transition even
     * while the container is on screen.
     */
    fun setEntries(
        entries: List<NavEntry<T>>,
        overlays: SceneOverlays,
        animate: Boolean = true,
    ) {
        if (disposed) return
        latestEntries = entries
        latestOverlays = overlays
        latestAnimate = animate
        if (modalTransitionInFlight) return // re-applied when the transition completes
        waitingForRetired = false

        val firstModal = entries.indexOfFirst { overlays.isModal(it) }.let { if (it == -1) entries.size else it }
        // The root entry is always pushed; there is nothing to present a modal from otherwise.
        val pushCount = if (entries.isEmpty()) 0 else maxOf(firstModal, 1)
        val animated = animate && hasApplied && navigationController.view.window != null

        if (syncStack(entries.subList(0, pushCount), animated)) {
            syncModals(entries.subList(pushCount, entries.size), animated)
            hasApplied = true
        }
        detached.forEach(::retire)
        detached.clear()
        updateTopChrome()
    }

    fun dispose() {
        disposed = true
        navigationController.delegate = null
        retired.removeListener(onRetiredContentLeft)
        (stack + modals + retiring + detached).forEach(::retire)
        stack.clear()
        modals.clear()
        retiring.clear()
        detached.clear()
        pendingTop = null
        if (ownsRetired) retired.clear()
    }

    /** Applies [entries] to the navigation stack; false when it has to wait for a retired host. */
    private fun syncStack(entries: List<NavEntry<T>>, animated: Boolean): Boolean {
        val common = updateCommonPrefix(stack, entries)
        if (common == stack.size && common == entries.size) {
            // UIKit can still show other screens than the hosts, for example after a change it
            // made at the end of a transition. Not while a transition runs: UIKit's stack then
            // differs on purpose.
            if (!transitionInFlight && pendingTop == null && navigationController.transitionCoordinator == null) {
                reconcileNative()
            }
            return true
        }

        val oldTop = stack.lastOrNull()
        // An entry that moved keeps its host, as it keeps its content under NavDisplay.
        val removed = stack.subList(common, stack.size).toMutableList()
        val added = entries.drop(common)
        if (added.any { !canHost(it, overlay = null, pushed = true, removed) }) {
            waitingForRetired = true
            return false
        }
        stack.removeFrom(common)
        added.forEach { stack += hostFor(it, overlay = null, pushed = true, removed) }
        // UIKit shows a back button for any item with a back action, even the root, and hides the
        // tab bar for a root with hidesBottomBarWhenPushed. Set before setViewControllers, which
        // reads the flag.
        stack.forEachIndexed { index, host ->
            host.isRoot = index == 0
            val item = host.viewController.navigationItem
            if (index == 0) {
                item.backAction = null
            } else {
                // The back action is the library's: it sends the back button to the entry's back
                // handlers. An action the app set on the item is replaced.
                val action = host.backAction ?: backAction(this, host).also { host.backAction = it }
                if (item.backAction != action) item.backAction = action
            }
        }

        // Only a change of the top controller produces a transition (and a didShow callback).
        val transition = animated && stack.lastOrNull() !== oldTop
        setNativeStack(transition)
        if (transition) retiring += removed else removed.forEach(::retire)
        return true
    }

    private fun syncModals(entries: List<NavEntry<T>>, animated: Boolean) {
        val common = updateCommonPrefix(modals, entries)

        if (common < modals.size) {
            // Dismissing the presenter's child dismisses everything presented above it too.
            val presenter = presenterFor(common)
            val removed = modals.removeFrom(common)
            modalTransitionInFlight = true
            presenter.dismissViewControllerAnimated(animated) {
                removed.forEach(::retire)
                modalTransitionInFlight = false
                setEntries(latestEntries, latestOverlays)
            }
            return
        }

        if (common < entries.size) {
            val presenter = presenterFor(common)
            if (presenter.view.window == null) {
                // Not on screen yet: the initial back stack ends with a sheet, or the tab is not
                // selected. Presented once the container appears.
                waitingForWindow = true
                return
            }
            val entry = entries[common]
            val overlay = latestOverlays.content[entry.contentKey]
            if (!canHost(entry, overlay, pushed = false)) {
                waitingForRetired = true
                return
            }
            val host = hostFor(entry, overlay, pushed = false)
            host.configureAsModal(this)
            modals += host
            modalTransitionInFlight = true
            presenter.presentViewController(host.viewController, animated) {
                modalTransitionInFlight = false
                setEntries(latestEntries, latestOverlays) // presents the next modal, if any
            }
        }
    }

    /**
     * A host for [entry]: one that still composes the entry and can show it the same way again,
     * or else a new one. The hosts that compose it are those in [removed], which the current
     * change takes off the stack, those UIKit removed, those being animated out, and those
     * retired whose content has not left composition yet.
     */
    private fun hostFor(
        entry: NavEntry<T>,
        overlay: (@Composable () -> Unit)?,
        pushed: Boolean,
        removed: MutableList<EntryHost<T>> = mutableListOf(),
    ): EntryHost<T> {
        val usable = { host: EntryHost<T> -> canReuse(host, entry, overlay, pushed) }
        val host = listOf(removed, detached, retiring).firstNotNullOfOrNull { hosts ->
            hosts.indexOfFirst(usable).takeIf { it != -1 }?.let { hosts.removeAt(it) }
        } ?: retired.take(entry.contentKey, usable) ?: return EntryHost(entry, overlay, environment)
        host.reactivate(entry, overlay, environment)
        // A tab's new navigator takes the host over from the navigator it replaced.
        val parent = host.viewController.parentViewController
        if (parent is UINavigationController && parent !== navigationController) {
            parent.setViewControllers(parent.viewControllers.filter { it !== host.viewController }, animated = false)
        }
        return host
    }

    /**
     * Whether [entry] can be shown now: no host composes it, or one that does can show it again.
     * Otherwise the new host has to wait until that content has left composition.
     */
    private fun canHost(
        entry: NavEntry<T>,
        overlay: (@Composable () -> Unit)?,
        pushed: Boolean,
        removed: List<EntryHost<T>> = emptyList(),
    ): Boolean {
        val composing = (removed + detached + retiring).filter { it.contentKey == entry.contentKey && it.isComposed }
        if (composing.any { canReuse(it, entry, overlay, pushed) }) return true
        if (composing.isNotEmpty()) return false
        return retired.holds(entry.contentKey) { canReuse(it, entry, overlay, pushed) } ||
            !retired.holds(entry.contentKey) { true }
    }

    private fun canReuse(
        host: EntryHost<T>,
        entry: NavEntry<T>,
        overlay: (@Composable () -> Unit)?,
        pushed: Boolean,
    ): Boolean =
        host.contentKey == entry.contentKey &&
            host.isOverlay == (overlay != null) &&
            host.isPushed == pushed &&
            host.environment.parentLocals === environment.parentLocals &&
            host.environment.configure === environment.configure &&
            // A sheet that is still up cannot be presented again.
            (pushed || host.viewController.presentingViewController == null)

    private fun retire(host: EntryHost<T>) {
        retired.add(host)
    }

    private fun retiredContentLeft() {
        if (!waitingForRetired || disposed) return
        setEntries(latestEntries, latestOverlays, latestAnimate)
    }

    private fun presenterFor(modalIndex: Int): UIViewController =
        if (modalIndex == 0) navigationController else modals[modalIndex - 1].viewController

    private fun onContainerAppeared() {
        if (!waitingForWindow) return
        waitingForWindow = false
        setEntries(latestEntries, latestOverlays)
    }

    fun onWillShow(viewController: UIViewController) {
        val host = stack.firstOrNull { it.viewController == viewController } ?: return
        navigationController.setNavigationBarHidden(!host.showsNavigationBar, animated = true)
    }

    fun onDidShow() {
        val pending = pendingTop
        if (pending != null) {
            // The end of the transition that was running when UIKit got the hosts' stack. The
            // screens animated out by that stack are still on screen.
            if (navigationController.viewControllers.lastOrNull() !== pending) {
                updateTopChrome()
                return
            }
            pendingTop = null
        }
        retiring.forEach(::retire)
        retiring.clear()
        // The end of the transition that the hosts' stack interrupted; UIKit applies that stack next.
        if (settingNativeStack) return
        transitionInFlight = false
        val native = navigationController.viewControllers
        val nativeCount = native.size
        if (nativeCount < stack.size && native.indices.all { native[it] === stack[it].viewController }) {
            val top = stack.last()
            if (top.interceptsBack) {
                // A pop that bypassed the back action, such as one from the back button's history
                // menu. Put the screens back and let the entry's back handler decide.
                setNativeStack(animated = true)
                top.dispatchBack()
                return
            }
            // UIKit popped on its own: swipe-back, the back button, or its long-press menu.
            reportNativeRemoval(stack.removeFrom(nativeCount))
        } else {
            reconcileNative()
        }
        updateTopChrome()
    }

    /** Puts UIKit's stack back to the hosts' if it shows other controllers. */
    private fun reconcileNative() {
        val native = navigationController.viewControllers
        val matches = native.size == stack.size && native.indices.all { native[it] === stack[it].viewController }
        if (!matches) setNativeStack(animated = false)
    }

    /** Gives UIKit the hosts' stack; with [animated], expects a transition and its `didShow`. */
    private fun setNativeStack(animated: Boolean) {
        val top = stack.lastOrNull()?.viewController
        settingNativeStack = true
        try {
            navigationController.setViewControllers(stack.map { it.viewController }, animated)
        } finally {
            settingNativeStack = false
        }
        pendingTop = top?.takeIf { navigationController.viewControllers.lastOrNull() !== it }
        if (animated) transitionInFlight = true
    }

    fun onSheetDismissedByUser(host: EntryHost<T>) {
        val index = modals.indexOf(host)
        if (index == -1) return
        reportNativeRemoval(modals.removeFrom(index))
    }

    private fun reportNativeRemoval(removed: List<EntryHost<T>>) {
        detached += removed
        repeat(removed.size) { onBack() }
        onNativeChange()
    }

    /**
     * Matches the navigation bar and the swipe-back gestures to the top entry. The gestures stay
     * off while that entry handles back itself; Compose's own edge gesture then delivers the swipe
     * to its handler.
     */
    @OptIn(ExperimentalForeignApi::class)
    fun updateTopChrome() {
        if (disposed) return
        val top = stack.lastOrNull() ?: return
        val enabled = !top.interceptsBack
        navigationController.interactivePopGestureRecognizer?.enabled = enabled
        if (hasContentPopGesture) {
            navigationController.interactiveContentPopGestureRecognizer?.enabled = enabled
        }
        // During a push or pop the top view controller is already the incoming one.
        if (navigationController.topViewController == top.viewController) {
            val hidden = !top.showsNavigationBar
            if (navigationController.isNavigationBarHidden() != hidden) {
                navigationController.setNavigationBarHidden(hidden, animated = hasApplied)
            }
        }
        onTopChromeChanged()
    }

    fun onBackButton(host: EntryHost<T>) {
        if (host.interceptsBack) {
            host.dispatchBack()
        } else {
            navigationController.popViewControllerAnimated(true)
        }
    }

    /** Updates the hosts that already show [entries]' leading keys and returns how many there are. */
    private fun updateCommonPrefix(hosts: List<EntryHost<T>>, entries: List<NavEntry<T>>): Int {
        var i = 0
        while (i < hosts.size && i < entries.size && hosts[i].contentKey == entries[i].contentKey) {
            hosts[i].update(entries[i], latestOverlays.content[entries[i].contentKey])
            i++
        }
        return i
    }
}

/** Removes the elements from [index] on and returns them. */
private fun <E> MutableList<E>.removeFrom(index: Int): List<E> {
    val tail = subList(index, size)
    return tail.toList().also { tail.clear() }
}

// Top-level functions so the blocks UIKit and hosted content keep capture only weak references.
@OptIn(ExperimentalNativeApi::class)
internal fun <C : Any> weakly(target: C, action: (C) -> Unit): () -> Unit {
    val weak = WeakReference(target)
    return { weak.value?.let(action) }
}

@OptIn(ExperimentalNativeApi::class)
private fun <T : Any> backAction(coordinator: UIKitNavigationCoordinator<T>, host: EntryHost<T>): UIAction {
    val weakCoordinator = WeakReference(coordinator)
    val weakHost = WeakReference(host)
    return UIAction.actionWithHandler { _ ->
        val h = weakHost.value
        if (h != null) weakCoordinator.value?.onBackButton(h)
    }
}

/** Reports when the container appears, which is when modals that waited for a window can show. */
private class ContainerNavigationController(
    private val onAppear: () -> Unit,
) : UINavigationController(nibName = null, bundle = null) {
    override fun viewDidAppear(animated: Boolean) {
        super.viewDidAppear(animated)
        onAppear()
    }
}

@OptIn(ExperimentalNativeApi::class)
private class NavigationDelegate(
    coordinator: UIKitNavigationCoordinator<*>,
) : NSObject(), UINavigationControllerDelegateProtocol {
    private val coordinator = WeakReference(coordinator)

    @ObjCSignatureOverride
    override fun navigationController(
        navigationController: UINavigationController,
        willShowViewController: UIViewController,
        animated: Boolean,
    ) {
        coordinator.value?.onWillShow(willShowViewController)
    }

    @ObjCSignatureOverride
    override fun navigationController(
        navigationController: UINavigationController,
        didShowViewController: UIViewController,
        animated: Boolean,
    ) {
        coordinator.value?.onDidShow()
    }
}
