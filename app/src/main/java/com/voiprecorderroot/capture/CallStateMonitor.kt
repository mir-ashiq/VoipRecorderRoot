package com.voiprecorderroot.capture

import android.app.ActivityManager
import android.content.Context
import android.util.Log

class CallStateMonitor(private val context: Context) {

    fun detectActiveVoipSource(): String? {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val processes = manager.runningAppProcesses ?: return null.also {
            Log.w(TAG, "No running processes available")
        }

        val knownTargets = setOf("com.whatsapp", "com.instagram.android")
        val active = processes.firstOrNull { process ->
            process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND &&
                process.pkgList.any { it in knownTargets }
        }

        if (active != null) {
            val source = active.pkgList.firstOrNull { it in knownTargets }
            Log.d(TAG, "Active VoIP app detected: $source")
            return source
        }

        Log.d(TAG, "No active VoIP app detected")
        return null
    }

    companion object {
        private const val TAG = "CallStateMonitor"
    }
}
