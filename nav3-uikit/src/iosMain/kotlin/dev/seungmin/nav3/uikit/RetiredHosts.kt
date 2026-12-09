package dev.seungmin.nav3.uikit

import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Hosts of one display whose entries left the native containers but whose content may still be
 * composed. `retire()` removes an entry's content on the next recomposition, but a controller
 * that is off screen runs no frames, and Compose disposes its scene only once it notices, up to
 * half a second later. Until then the content still holds the entry's saveable state key and
 * ViewModel store entry, so a new host for the same entry would compose that key a second time.
 *
 * A coordinator that needs a host for an entry takes the one still composing it from here and
 * shows it again, as `NavDisplay` keeps an entry that is added back during its exit animation.
 * When it cannot (the entry is now shown another way, or another navigator of the display still
 * shows it), it waits until the content has left or the host is retired here.
 *
 * Shared by every navigator of a display, so that a tab's new navigator takes over the hosts of
 * the navigator it replaces, and an entry that moves to another tab's part of a single back stack
 * moves with its host. Each navigator also reports the hosts it still holds ([addHolder]), so that
 * no navigator composes an entry that another one still composes. Hosts leave as soon as their
 * content leaves composition, and all of them when the display leaves composition ([clear]).
 */
internal class RetiredHosts<T : Any> {
    private val hosts = mutableListOf<EntryHost<T>>()
    private val listeners = mutableListOf<() -> Unit>()
    private val holders = mutableListOf<() -> List<EntryHost<T>>>()
    private var notifyScheduled = false

    /**
     * Called from a host's content when it leaves composition, which may be while Compose disposes
     * a scene. Holds this registry weakly, because hosted content reaches it.
     */
    val onContentLeft: () -> Unit = weakly(this) { it.changed() }

    /**
     * Retires [host] and keeps it while its content is still composed. A navigator waiting for
     * another navigator to let the host go can then take it.
     */
    fun add(host: EntryHost<T>) {
        host.retire()
        if (host.isComposed && hosts.none { it === host }) {
            hosts += host
            changed()
        }
    }

    /** Removes and returns a host still composing [contentKey] that [matches] accepts. */
    fun take(contentKey: Any, matches: (EntryHost<T>) -> Boolean): EntryHost<T>? {
        prune()
        val index = hosts.indexOfFirst { it.contentKey == contentKey && matches(it) }
        return if (index == -1) null else hosts.removeAt(index)
    }

    /** Whether a host that [matches] accepts still composes [contentKey]. */
    fun holds(contentKey: Any, matches: (EntryHost<T>) -> Boolean): Boolean {
        prune()
        return hosts.any { it.contentKey == contentKey && matches(it) }
    }

    /** Whether any host, held by a navigator or retired here, still composes [contentKey]. */
    fun composes(contentKey: Any): Boolean {
        prune()
        return (hosts + holders.flatMap { it() }).any { it.contentKey == contentKey && it.isComposed }
    }

    /**
     * Adds a function that returns the hosts a navigator still holds: shown, or leaving its
     * containers. It must not hold its coordinator strongly.
     */
    fun addHolder(holder: () -> List<EntryHost<T>>) {
        holders += holder
    }

    fun removeHolder(holder: () -> List<EntryHost<T>>) {
        holders.removeAll { it === holder }
    }

    /**
     * Adds a function to call, on a later main queue turn, after any host's content has left
     * composition or a host was retired here. It must not hold its coordinator strongly.
     */
    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners.removeAll { it === listener }
    }

    fun clear() {
        hosts.clear()
        listeners.clear()
        holders.clear()
    }

    private fun prune() {
        hosts.removeAll { !it.isComposed }
    }

    private fun changed() {
        prune()
        if (notifyScheduled || listeners.isEmpty()) return
        notifyScheduled = true
        // Not from inside Compose's disposal or a navigator's update: the listeners change UIKit
        // containers.
        val notify = weakly(this) { it.notifyListeners() }
        dispatch_async(dispatch_get_main_queue()) { notify() }
    }

    private fun notifyListeners() {
        notifyScheduled = false
        listeners.toList().forEach { it() }
    }
}
