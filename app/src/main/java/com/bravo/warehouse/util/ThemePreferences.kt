package com.bravo.warehouse.util

import android.content.Context

object ThemePreferences {
    private const val PREFS_NAME = "bravo_warehouse_ui_prefs"
    private const val KEY_DARK_MODE = "dark_mode_enabled"

    fun isDarkMode(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DARK_MODE, false)
    }

    fun setDarkMode(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }
}
