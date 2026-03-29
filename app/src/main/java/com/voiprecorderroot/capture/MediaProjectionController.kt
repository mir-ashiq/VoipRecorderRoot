package com.voiprecorderroot.capture

import android.content.Context
import android.content.Intent
import android.app.Activity
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.Log

class MediaProjectionController(private val context: Context) {
    private val projectionManager =
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    private var projection: MediaProjection? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped via callback")
            projection = null
        }
    }

    fun createCaptureIntent(): Intent {
        Log.d(TAG, "Creating screen capture intent")
        return projectionManager.createScreenCaptureIntent()
    }

    fun startWithConsentResult(resultCode: Int, data: Intent?): Boolean {
        Log.d(TAG, "startWithConsentResult: resultCode=$resultCode, data=${data != null}")
        if (resultCode != Activity.RESULT_OK || data == null) {
            Log.e(TAG, "Invalid result code or data: code=$resultCode, data=${data != null}")
            return false
        }

        stop()
        val instance = projectionManager.getMediaProjection(resultCode, data)
        if (instance == null) {
            Log.e(TAG, "Failed to get MediaProjection instance")
            return false
        }
        projection = instance
        instance.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        Log.d(TAG, "MediaProjection started successfully")
        return true
    }

    fun isActive(): Boolean = projection != null

    fun stop() {
        try {
            projection?.unregisterCallback(projectionCallback)
            projection?.stop()
            Log.d(TAG, "MediaProjection stopped")
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping projection", e)
        }
        projection = null
    }

    companion object {
        private const val TAG = "MediaProjectionController"
    }
}
