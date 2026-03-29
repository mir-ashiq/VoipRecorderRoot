package com.voiprecorderroot.consent

import android.content.Context

class ConsentManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("consent", Context.MODE_PRIVATE)

    fun hasUserAcknowledgedForSession(sessionId: String): Boolean {
        return prefs.getString("session_id", null) == sessionId &&
            prefs.getLong("session_time", 0L) > 0L
    }

    fun markAcknowledgedForSession(sessionId: String) {
        prefs.edit()
            .putString("session_id", sessionId)
            .putLong("session_time", System.currentTimeMillis())
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
