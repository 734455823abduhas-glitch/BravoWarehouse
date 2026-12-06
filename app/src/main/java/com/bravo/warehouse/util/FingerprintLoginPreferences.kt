package com.bravo.warehouse.util

import android.content.Context

/** Stores only the user's opt-in choice; biometric templates remain in Android's secure system store. */
object FingerprintLoginPreferences {
    private const val PREFERENCES_NAME = "fingerprint_login_preferences"
    private const val KEY_ENABLED = "fingerprint_login_enabled"

    fun isEnabled(context: Context): Boolean = preferences(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
