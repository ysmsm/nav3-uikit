package dev.seungmin.nav3.uikit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabBarHiddenRequestsTest {
    @Test
    fun hiddenWhileAnyCallHides() {
        val requests = TabBarHiddenRequests()
        assertFalse(requests.hidden)
        requests.add()
        requests.add()
        assertTrue(requests.hidden)
        requests.remove()
        assertTrue(requests.hidden)
        requests.remove()
        assertFalse(requests.hidden)
    }

    @Test
    fun reportsOnlyWhenHiddenChanges() {
        var changes = 0
        val requests = TabBarHiddenRequests { changes++ }
        requests.add()
        requests.add()
        requests.remove()
        assertEquals(1, changes)
        requests.remove()
        assertEquals(2, changes)
    }

    @Test
    fun reportsToTheLatestListener() {
        var first = 0
        var second = 0
        val requests = TabBarHiddenRequests { first++ }
        requests.add()
        // A reused entry host reports to the coordinator that shows it now.
        requests.onChanged = { second++ }
        requests.remove()
        assertEquals(1, first)
        assertEquals(1, second)
    }
}
