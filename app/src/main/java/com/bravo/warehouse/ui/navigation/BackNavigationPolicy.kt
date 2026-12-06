package com.bravo.warehouse.ui.navigation

/** The action that should be taken when system Back is pressed in the app shell. */
internal enum class BackNavigationAction {
    NAVIGATE_BACK,
    CONFIRM_EXIT
}

/**
 * The dashboard is the app's home route. Back on it must ask before exiting;
 * elsewhere, navigate up when possible and only ask if the stack unexpectedly cannot pop.
 */
internal fun resolveBackNavigation(
    isDashboard: Boolean,
    canNavigateBack: Boolean
): BackNavigationAction =
    if (isDashboard || !canNavigateBack) {
        BackNavigationAction.CONFIRM_EXIT
    } else {
        BackNavigationAction.NAVIGATE_BACK
    }

/** Small state reducer so canceling an exit prompt never exits the activity. */
internal data class ExitConfirmationState(val isVisible: Boolean = false) {
    fun request(): ExitConfirmationState = copy(isVisible = true)
    fun cancel(): ExitConfirmationState = copy(isVisible = false)
    fun confirm(): ExitConfirmationState = copy(isVisible = false)
}
