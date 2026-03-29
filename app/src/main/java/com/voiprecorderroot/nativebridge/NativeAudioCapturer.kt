package com.voiprecorderroot.nativebridge

import android.util.Log

/**
 * Kotlin wrapper for native audio capturer implemented in C++.
 * Provides interface to native downlink audio capture functionality via JNI.
 */
class NativeAudioCapturer {

    companion object {
        private const val TAG = "NativeAudioCapturer"
        private const val LIBRARY_NAME = "voip_downlink_capture"

        init {
            try {
                System.loadLibrary(LIBRARY_NAME)
                Log.d(TAG, "Native library loaded: $LIBRARY_NAME")
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "Failed to load native library: $LIBRARY_NAME", e)
            }
        }
    }

    private var sessionId: String = ""
    
    /**
     * Initialize the native audio capturer for a recording session.
     * Must be called before start().
     */
    fun initialize(sessionId: String): Boolean {
        this.sessionId = sessionId
        val result = nativeInitialize(sessionId)
        Log.d(TAG, "initialize(sessionId=$sessionId) -> $result")
        return result
    }

    /**
     * Start audio capture.
     * initialize() must be called first.
     */
    fun start(): Boolean {
        val result = nativeStart()
        Log.d(TAG, "start() -> $result")
        return result
    }

    /**
     * Read one audio frame from the capture buffer.
     * Returns number of bytes read, or 0 if no frame available, or -1 on error.
     */
    fun readFrame(buffer: ByteArray): Int {
        if (buffer.isEmpty()) {
            Log.w(TAG, "readFrame called with empty buffer")
            return 0
        }
        
        val bytesRead = nativeReadFrame(buffer)
        if (bytesRead < 0) {
            Log.e(TAG, "readFrame error: $bytesRead")
        } else if (bytesRead > 0) {
            Log.v(TAG, "readFrame read $bytesRead bytes")
        }
        return bytesRead
    }

    /**
     * Stop audio capture.
     * Must be called when done recording to free resources.
     */
    fun stop() {
        nativeStop()
        Log.d(TAG, "stop() called")
    }

    /**
     * Get the name of the backend implementation.
     */
    fun getBackendName(): String {
        val name = nativeGetBackendName()
        Log.d(TAG, "getBackendName() -> $name")
        return name
    }

    /**
     * Get the last error message from native code.
     */
    fun getErrorMessage(): String {
        return nativeGetErrorMessage()
    }

    /**
     * Check if capture is currently running.
     */
    fun isRunning(): Boolean {
        return nativeIsRunning()
    }

    /**
     * Cleanup and release all native resources.
     * Call this when completely done with the capturer.
     */
    fun cleanup() {
        nativeCleanup()
        Log.d(TAG, "cleanup() called")
    }

    // ============= JNI Native Methods =============
    // These methods are implemented in C++

    /**
     * Native initialization method.
     * @param sessionId Unique session identifier
     * @return true if successful, false otherwise
     */
    private external fun nativeInitialize(sessionId: String): Boolean

    /**
     * Native start method.
     * @return true if successful, false otherwise
     */
    private external fun nativeStart(): Boolean

    /**
     * Native read frame method.
     * @param buffer ByteArray to receive audio data
     * @return Number of bytes read, 0 if no frame available, -1 on error
     */
    private external fun nativeReadFrame(buffer: ByteArray): Int

    /**
     * Native stop method.
     */
    private external fun nativeStop()

    /**
     * Native get backend name method.
     * @return Backend implementation name
     */
    private external fun nativeGetBackendName(): String

    /**
     * Native get error message method.
     * @return Last error message or empty string
     */
    private external fun nativeGetErrorMessage(): String

    /**
     * Native is running check method.
     * @return true if capture is currently running
     */
    private external fun nativeIsRunning(): Boolean

    /**
     * Native cleanup method.
     */
    private external fun nativeCleanup()
}
