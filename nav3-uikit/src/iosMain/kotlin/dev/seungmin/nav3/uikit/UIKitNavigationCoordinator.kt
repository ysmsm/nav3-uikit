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
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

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

    /**
     * Hosts being animated out, or still on screen until UIKit applies a stack it deferred; their
     * content stays composed until then.
     */
    private val retiring = mutableListOf<EntryHost<T>>()

    /** Modals being dismissed; their content stays composed until the dismissal ends. */
    private val dismissing = mutableListOf<EntryHost<T>>()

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
    private val onRetiredChanged = weakly(this) { it.retiredChanged() }

    /** What this navigator holds, for the other navigators of the display. */
    private val heldHosts = weaklyGet(this, emptyList()) { it.held() }

    /**
     * A stack given to UIKit while a transition was running reaches UIKit in one of two ways, and
     * either way UIKit reports the end of the running transition with `didShow` while its stack is
     * not yet the hosts'. That `didShow` is no pop of the user's.
     *
     * - [settingNativeStack]: UIKit ends the running transition inside the `setViewControllers`
     *   call (iOS 26 and later).
     * - [pendingStack]: UIKit keeps its stack and applies the call after the running transition,
     *   then calls `didShow` again (iOS 18). This is the stack of the last call, kept until UIKit
     *   shows it. If UIKit never applies it, for example because its tab was switched away during
     *   the transition, [checkPending] gives up waiting once UIKit is idle.
     */
    private var settingNativeStack = false
    private var pendingStack: List<UIViewController>? = null
    private var pendingCheckScheduled = false

    /** An animated change this coordinator made has not reported `didShow` yet. */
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
        retired.addListener(onRetiredChanged)
        retired.addHolder(heldHosts)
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
        } else {
            // A sheet or overlay that leaves can be what the stack waits for, as when its entry
            // becomes the root.
            dismissLeavingModals(entries.subList(pushCount, entries.size), animated)
        }
        detached.forEach(::retire)
        detached.clear()
        updateTopChrome()
    }

    fun dispose() {
        disposed = true
        navigationController.delegate = null
        retired.removeListener(onRetiredChanged)
        retired.removeHolder(heldHosts)
        val hosts = held()
        stack.clear()
        modals.clear()
        retiring.clear()
        dismissing.clear()
        detached.clear()
        pendingStack = null
        // The controllers leave this container now, so that a navigator that takes a host over
        // gets a controller that no other navigation controller or navigation bar still holds.
        navigationController.setViewControllers(emptyList<UIViewController>(), animated = false)
        hosts.forEach(::retire)
        if (ownsRetired) retired.clear()
    }

    /** Every host this navigator holds: shown, or leaving its containers. */
    private fun held(): List<EntryHost<T>> = stack + modals + retiring + dismissing + detached

    /** Applies [entries] to the navigation stack; false when it has to wait for a retired host. */
    private fun syncStack(entries: List<NavEntry<T>>, animated: Boolean): Boolean {
        val common = updateCommonPrefix(stack, entries)
        if (common == stack.size && common == entries.size) {
            // UIKit can still show other screens than the hosts, for example after a change it
            // made at the end of a transition. Not while a transition runs: UIKit's stack then
            // differs on purpose.
            if (!transitionInFlight && pendingStack == null && navigationController.transitionCoordinator == null) {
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
            // Off screen, the screens that leave go now: another navigator of the display may
            // wait for one of them while this one waits for a screen that navigator shows.
            val leaving = removed.filter { host -> added.none { it.contentKey == host.contentKey } }
            if (navigationController.view.window == null && leaving.isNotEmpty()) {
                stack.removeAll { host -> leaving.any { it === host } }
                applyStack(animated = false)
                leaving.forEach(::retire)
            }
            return false
        }
        stack.removeFrom(common)
        added.forEach { stack += hostFor(it, overlay = null, pushed = true, removed) }
        // Only a change of the top controller produces a transition (and a didShow callback).
        val transition = animated && stack.lastOrNull() !== oldTop
        applyStack(transition)
        // Screens stay composed while a transition animates them out, or until UIKit applies a
        // change it deferred until the running transition ends, because they are still shown.
        if (transition || pendingStack != null) retiring += removed else removed.forEach(::retire)
        return true
    }

    /** Gives UIKit the hosts' stack, after setting up each host for its place in it. */
    private fun applyStack(animated: Boolean) {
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

        setNativeStack(animated)
    }

    private fun syncModals(entries: List<NavEntry<T>>, animated: Boolean) {
        if (dismissLeavingModals(entries, animated)) return
        val common = modals.size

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
     * Dismisses the modals that [entries] no longer start with; true when a dismissal started.
     * The entries are applied again once it has finished.
     */
    private fun dismissLeavingModals(entries: List<NavEntry<T>>, animated: Boolean): Boolean {
        val common = updateCommonPrefix(modals, entries)
        if (common == modals.size) return false
        // Dismissing the presenter's child dismisses everything presented above it too.
        val presenter = presenterFor(common)
        val removed = modals.removeFrom(common)
        dismissing += removed
        modalTransitionInFlight = true
        presenter.dismissViewControllerAnimated(animated) {
            // Not those that dispose() retired already, which another navigator may show by now.
            removed.filter { host -> dismissing.removeAll { it === host } }.forEach(::retire)
            modalTransitionInFlight = false
            setEntries(latestEntries, latestOverlays)
        }
        return true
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
     * Whether [entry] can be shown now: no host composes it, or one that [hostFor] can take shows
     * it again. Otherwise the new host has to wait until that content has left composition or the
     * host that composes it is retired: a sheet or overlay still up or being dismissed, or a host
     * that another navigator of the display still holds.
     */
    private fun canHost(
        entry: NavEntry<T>,
        overlay: (@Composable () -> Unit)?,
        pushed: Boolean,
        removed: List<EntryHost<T>> = emptyList(),
    ): Boolean {
        val reusable = { host: EntryHost<T> -> canReuse(host, entry, overlay, pushed) }
        val takeable = (removed + detached + retiring).filter { it.contentKey == entry.contentKey && it.isComposed }
        if (takeable.any(reusable)) return true
        return retired.holds(entry.contentKey, reusable) || !retired.composes(entry.contentKey)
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

    private fun retiredChanged() {
        if (!waitingForRetired || disposed) return
        setEntries(latestEntries, latestOverlays, latestAnimate)
    }

    private fun presenterFor(modalIndex: Int): UIViewController =
        if (modalIndex == 0) navigationController else modals[modalIndex - 1].viewController

    private fun onContainerAppeared() {
        // A tab switched away during a transition can come back with UIKit's change half done.
        if (pendingStack != null && navigationController.transitionCoordinator == null) recoverPending()
        if (!waitingForWindow) return
        waitingForWindow = false
        setEntries(latestEntries, latestOverlays)
    }

    fun onWillShow(viewController: UIViewController) {
        val host = stack.firstOrNull { it.viewController == viewController } ?: return
        navigationController.setNavigationBarHidden(!host.showsNavigationBar, animated = true)
    }

    fun onDidShow() {
        val pending = pendingStack
        if (pending != null) {
            // The end of the transition that was running when UIKit got the hosts' stack. The
            // screens animated out by that stack are still on screen.
            if (!nativeShows(pending)) {
                updateTopChrome()
                return
            }
            pendingStack = null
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
        if (!nativeShows(stack.map { it.viewController })) setNativeStack(animated = false)
    }

    private fun nativeShows(controllers: List<UIViewController>): Boolean {
        val native = navigationController.viewControllers
        return native.size == controllers.size && native.indices.all { native[it] === controllers[it] }
    }

    /** Gives UIKit the hosts' stack; with [animated], expects a transition and its `didShow`. */
    private fun setNativeStack(animated: Boolean) {
        val wanted = stack.map { it.viewController }
        settingNativeStack = true
        try {
            navigationController.setViewControllers(wanted, animated)
        } finally {
            settingNativeStack = false
        }
        // A call made while UIKit still holds an earlier one waits too, even when UIKit already
        // shows its stack: UIKit applies the earlier call first.
        pendingStack = wanted.takeIf { pendingStack != null || !nativeShows(it) }
        // A change without animation ends any transition (iOS 26 and later) or waits for it
        // through pendingStack (iOS 18).
        transitionInFlight = animated
        if (pendingStack != null) schedulePendingCheck()
    }

    /** Checks [pendingStack] once the running transition, if any, has ended. */
    private fun schedulePendingCheck() {
        if (pendingCheckScheduled) return
        pendingCheckScheduled = true
        val check = weakly(this) { it.checkPending() }
        // Shortly after the transition: UIKit applies a deferred call as it ends.
        val later = { dispatch_after(dispatch_time(DISPATCH_TIME_NOW, PENDING_CHECK_DELAY), dispatch_get_main_queue(), check) }
        val queued = navigationController.transitionCoordinator
            ?.animateAlongsideTransition(null) { _ -> later() } == true
        if (!queued) later()
    }

    private fun checkPending() {
        pendingCheckScheduled = false
        if (disposed || pendingStack == null) return
        if (navigationController.transitionCoordinator != null) {
            schedulePendingCheck()
            return
        }
        recoverPending()
    }

    /**
     * UIKit is idle but has not reported the stack it was given: it applied it without `didShow`,
     * or dropped it. Stops waiting and gives UIKit the hosts' stack, if it shows another.
     */
    private fun recoverPending() {
        pendingStack = null
        retiring.forEach(::retire)
        retiring.clear()
        transitionInFlight = false
        reconcileNative()
        updateTopChrome()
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
private fun <C : Any, R> weaklyGet(target: C, default: R, read: (C) -> R): () -> R {
    val weak = WeakReference(target)
    return { weak.value?.let(read) ?: default }
}

/** How long after a transition [UIKitNavigationCoordinator] checks a stack UIKit deferred, in ns. */
private const val PENDING_CHECK_DELAY = 150_000_000L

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
