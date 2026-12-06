package com.bravo.warehouse

import com.bravo.warehouse.ui.navigation.BackNavigationAction
import com.bravo.warehouse.ui.navigation.ExitConfirmationState
import com.bravo.warehouse.ui.navigation.resolveBackNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackNavigationPolicyTest {
    @Test
    fun backOnDashboardRequestsExitConfirmation() {
        assertEquals(
            BackNavigationAction.CONFIRM_EXIT,
            resolveBackNavigation(isDashboard = true, canNavigateBack = false)
        )
    }

    @Test
    fun backOnNestedScreenNavigatesInsteadOfExiting() {
        assertEquals(
            BackNavigationAction.NAVIGATE_BACK,
            resolveBackNavigation(isDashboard = false, canNavigateBack = true)
        )
    }

    @Test
    fun backWithUnpoppableStackRequestsConfirmation() {
        assertEquals(
            BackNavigationAction.CONFIRM_EXIT,
            resolveBackNavigation(isDashboard = false, canNavigateBack = false)
        )
    }

    @Test
    fun cancelingExitConfirmationKeepsAppOpen() {
        val pending = ExitConfirmationState().request()
        assertTrue(pending.isVisible)
        val canceled = pending.cancel()
        assertFalse(canceled.isVisible)
    }

    @Test
    fun confirmingExitConfirmationDismissesPrompt() {
        val confirmed = ExitConfirmationState().request().confirm()
        assertFalse(confirmed.isVisible)
    }
}
