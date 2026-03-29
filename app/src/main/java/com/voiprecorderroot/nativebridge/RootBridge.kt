package com.voiprecorderroot.nativebridge

import android.util.Log
import com.voiprecorderroot.capture.DownlinkCaptureBackend
import java.util.concurrent.atomic.AtomicBoolean

class RootBridge : DownlinkCaptureBackend {

    private val tag = "RootBridge"
    private val running = AtomicBoolean(false)
    private val nativeCapturer = NativeAudioCapturer()
    private var initialized = false

    override fun isAvailable(): Boolean {
        val process = runCatching {
            ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        }.getOrNull() ?: return false

        return runCatching {
            val code = process.waitFor()
            code == 0
        }.getOrDefault(false)
    }

    override fun start(sessionId: String): Boolean {
        try {
            Log.d(tag, "start() invoked with sessionId=$sessionId")
            
            // Initialize native capturer
            if (!initialized) {
                val initSuccess = nativeCapturer.initialize(sessionId)
                if (!initSuccess) {
                    Log.e(tag, "Failed to initialize native audio capturer")
                    return false
                }
                initialized = true
                Log.d(tag, "Native audio capturer initialized successfully")
            }
            
            // Start native capture
            val startSuccess = nativeCapturer.start()
            if (!startSuccess) {
                Log.e(tag, "Failed to start native audio capture")
                initialized = false
                return false
            }
            
            running.set(true)
            Log.d(tag, "Native audio capture started successfully")
            return true
        } catch (e: Exception) {
            Log.e(tag, "Exception in start(): ${e.message}", e)
            running.set(false)
            initialized = false
            return false
        }
    }

    override fun read(buffer: ByteArray): Int {
        if (!running.get()) {
            return 0
        }
        
        try {
            // Pull PCM frames from native downlink backend
            val bytesRead = nativeCapturer.readFrame(buffer)
            
            if (bytesRead < 0) {
                Log.e(tag, "Error reading frame from native capturer: $bytesRead")
                Log.e(tag, "Error message: ${nativeCapturer.getErrorMessage()}")
                return 0
            }
            
            return bytesRead
        } catch (e: Exception) {
            Log.e(tag, "Exception in read(): ${e.message}", e)
            return 0
        }
    }

    override fun stop() {
        try {
            Log.d(tag, "stop() invoked")
            
            if (running.get()) {
                nativeCapturer.stop()
                running.set(false)
                Log.d(tag, "Native audio capture stopped successfully")
            }
            
            if (initialized) {
                nativeCapturer.cleanup()
                initialized = false
                Log.d(tag, "Native audio capturer cleaned up")
            }
        } catch (e: Exception) {
            Log.e(tag, "Exception in stop(): ${e.message}", e)
            running.set(false)
            initialized = false
        }
    }

    override fun backendName(): String {
        return try {
            nativeCapturer.getBackendName()
        } catch (e: Exception) {
            Log.e(tag, "Exception in backendName(): ${e.message}", e)
            "root-native-error"
        }
    }
}
