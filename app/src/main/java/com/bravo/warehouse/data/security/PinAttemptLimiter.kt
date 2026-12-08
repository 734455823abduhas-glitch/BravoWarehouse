package com.bravo.warehouse.data.security

import android.content.Context

object PinAttemptLimiter {

    private const val PREFS_NAME = "pin_attempt_security"
    private const val MAX_ATTEMPTS = 5
    private const val LOCK_DURATION = 60_000L

    data class AttemptStatus(
        val isLocked: Boolean,
        val remainingAttempts: Int,
        val remainingLockMillis: Long
    )

    @Synchronized
    fun getStatus(
        context: Context,
        userId: Long
    ): AttemptStatus {
        val prefs = preferences(context)
        val key = userId.toString()

        val lockUntil = prefs.getLong("${key}_lock", 0L)
        val now = System.currentTimeMillis()

        if (lockUntil > now) {
            return AttemptStatus(
                isLocked = true,
                remainingAttempts = 0,
                remainingLockMillis = lockUntil - now
            )
        }

        if (lockUntil != 0L) {
            prefs.edit()
                .remove("${key}_lock")
                .remove("${key}_attempts")
                .apply()
        }

        val attempts = prefs.getInt("${key}_attempts", 0)

        return AttemptStatus(
            isLocked = false,
            remainingAttempts = (MAX_ATTEMPTS - attempts).coerceAtLeast(0),
            remainingLockMillis = 0L
        )
    }

    @Synchronized
    fun recordFailure(
        context: Context,
        userId: Long
    ): AttemptStatus {
        val prefs = preferences(context)
        val key = userId.toString()

        val currentStatus = getStatus(context, userId)

        if (currentStatus.isLocked) {
            return currentStatus
        }

        val attempts = prefs.getInt("${key}_attempts", 0) + 1

        if (attempts >= MAX_ATTEMPTS) {
            val lockUntil = System.currentTimeMillis() + LOCK_DURATION

            prefs.edit()
                .putLong("${key}_lock", lockUntil)
                .remove("${key}_attempts")
                .apply()

            return AttemptStatus(
                isLocked = true,
                remainingAttempts = 0,
                remainingLockMillis = LOCK_DURATION
            )
        }

        prefs.edit()
            .putInt("${key}_attempts", attempts)
            .apply()

        return AttemptStatus(
            isLocked = false,
            remainingAttempts = MAX_ATTEMPTS - attempts,
            remainingLockMillis = 0L
        )
    }

    @Synchronized
    fun reset(
        context: Context,
        userId: Long
    ) {
        val key = userId.toString()

        preferences(context).edit()
            .remove("${key}_attempts")
            .remove("${key}_lock")
            .apply()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
}
