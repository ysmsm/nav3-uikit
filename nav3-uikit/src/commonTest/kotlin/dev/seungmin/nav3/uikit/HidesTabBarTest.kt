package dev.seungmin.nav3.uikit

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HidesTabBarTest {
    private val plain = emptyMap<String, Any>()
    private val hidden = NativeNavigation.tabBarHidden()

    @Test
    fun entryAboveRootHidesTabBar() {
        assertTrue(hidesTabBar(listOf(plain, hidden)))
    }

    @Test
    fun staysHiddenWhileLaterEntriesArePushed() {
        assertTrue(hidesTabBar(listOf(plain, hidden, plain, plain)))
    }

    @Test
    fun rootMetadataHasNoEffect() {
        assertFalse(hidesTabBar(listOf(hidden)))
        assertFalse(hidesTabBar(listOf(hidden, plain)))
    }

    @Test
    fun emptyOrPlainTabShowsTabBar() {
        assertFalse(hidesTabBar(emptyList()))
        assertFalse(hidesTabBar(listOf(plain, plain)))
    }
}
