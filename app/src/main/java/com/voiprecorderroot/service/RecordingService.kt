package com.voiprecorderroot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.app.Activity
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.voiprecorderroot.capture.CallStateMonitor
import com.voiprecorderroot.capture.MediaProjectionController
import com.voiprecorderroot.capture.UplinkAudioCapturer
import com.voiprecorderroot.capture.WavWriter
import com.voiprecorderroot.model.RecordingSession
import com.voiprecorderroot.nativebridge.RootBridge
import com.voiprecorderroot.storage.SecureRecordingStore
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class RecordingService : Service() {

    private val uplink = UplinkAudioCapturer()
    private val downlink = RootBridge()
    private var callStateMonitor: CallStateMonitor? = null
    private var projectionController: MediaProjectionController? = null
    private var secureStore: SecureRecordingStore? = null

    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var session: RecordingSession? = null

    override fun onCreate() {
        super.onCreate()
        try {
            callStateMonitor = CallStateMonitor(this)
            projectionController = MediaProjectionController(this)
            secureStore = SecureRecordingStore(this)
            secureStore?.applyRetentionPolicy(30)
            Log.d(TAG, "RecordingService created")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize service components", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingProjectionCode = intent?.getIntExtra(EXTRA_PROJECTION_RESULT_CODE, 0) ?: 0
        pendingProjectionData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_PROJECTION_DATA)
        }

        ensureChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Recorder active"))
        Log.d(TAG, "onStartCommand: action=${intent?.action}")

        val shouldStart = intent?.action == ACTION_START
        val shouldStop = intent?.action == ACTION_STOP

        when {
            shouldStart -> startCapture()
            shouldStop -> {
                stopCapture()
                stopSelf()
            }
            else -> Log.w(TAG, "Unknown action: ${intent?.action}")
        }

        return START_STICKY
    }

    private fun startCapture() {
        if (running.get()) {
            Log.w(TAG, "Capture already running")
            return
        }

        try {
            val monitor = callStateMonitor ?: run {
                Log.e(TAG, "CallStateMonitor not initialized")
                return
            }
            val projCtrl = projectionController ?: run {
                Log.e(TAG, "MediaProjectionController not initialized")
                return
            }
            val store = secureStore ?: run {
                Log.e(TAG, "SecureRecordingStore not initialized")
                return
            }

            val newSession = RecordingSession(
                sessionId = UUID.randomUUID().toString(),
                startedAtMs = System.currentTimeMillis(),
                sourceApp = monitor.detectActiveVoipSource() ?: "unknown",
                includeVideo = true,
                includeUplinkAudio = true,
                includeDownlinkAudio = downlink.isAvailable()
            )
            session = newSession
            Log.d(TAG, "New session created: ${newSession.sessionId}, source: ${newSession.sourceApp}")

            val projectionData = pendingProjectionData
            if (pendingProjectionCode == Activity.RESULT_OK && projectionData != null) {
                projCtrl.startWithConsentResult(
                    pendingProjectionCode,
                    projectionData
                )
                Log.d(TAG, "MediaProjection started")
            } else {
                Log.w(TAG, "No projection data available")
            }
            pendingProjectionCode = 0
            pendingProjectionData = null

            if (!uplink.start()) {
                Log.e(TAG, "Failed to start uplink audio capture")
                stopSelf()
                return
            }
            Log.d(TAG, "Uplink audio capture started")

            val downlinkStarted = if (newSession.includeDownlinkAudio) {
                downlink.start(sessionId = newSession.sessionId).also {
                    Log.d(TAG, "Downlink backend started: $it")
                }
            } else {
                Log.d(TAG, "Downlink disabled or not available")
                false
            }

            running.set(true)
            worker = Thread {
                runAudioLoop(newSession.sessionId, downlinkStarted)
            }.apply {
                name = "AudioCaptureWorker-${newSession.sessionId.take(8)}"
                start()
            }
            Log.d(TAG, "Audio capture worker thread started")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start capture", e)
            stopSelf()
        }
    }

    private fun stopCapture() {
        try {
            Log.d(TAG, "Stopping audio capture")
            running.set(false)
            worker?.join(1000)
            worker = null
            uplink.stop()
            downlink.stop()
            projectionController?.stop()
            Log.d(TAG, "Audio capture stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error during stopCapture", e)
        }
    }

    override fun onDestroy() {
        Log.d(TAG, "Service destroyed")
        stopCapture()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VoIP Recorder",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("VoipRecorderRoot")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    private fun runAudioLoop(sessionId: String, downlinkStarted: Boolean) {
        val store = secureStore ?: run {
            Log.e(TAG, "SecureRecordingStore not available in audio loop")
            return
        }

        val uplinkBuffer = ByteArray(uplink.recommendedBufferSize())
        val downlinkBuffer = ByteArray(uplinkBuffer.size)
        val interleaved = ByteArray(uplinkBuffer.size * 2)

        val wavFile = store.getWorkingWavFile(sessionId)
        val writer = WavWriter(
            outputFile = wavFile,
            sampleRate = 48000,
            channels = 2,
            bitsPerSample = 16
        )

        var frameCount = 0L
        var errorCount = 0
        val startTimeMs = System.currentTimeMillis()

        try {
            Log.d(TAG, "Audio loop started for session $sessionId")
            while (running.get()) {
                try {
                    val upRead = uplink.read(uplinkBuffer)
                    val downRead = if (downlinkStarted) downlink.read(downlinkBuffer) else 0

                    val effectiveDownRead = if (downRead > 0) downRead else upRead
                    val frameBytes = minOf(upRead, effectiveDownRead)
                    if (frameBytes <= 0) continue

                    interleaveMonoPcmToStereo(
                        left = uplinkBuffer,
                        right = downlinkBuffer,
                        inputLength = frameBytes,
                        out = interleaved
                    )
                    writer.writeInterleavedPcm(interleaved, frameBytes * 2)
                    frameCount++
                    errorCount = 0  // Reset error count on successful read
                } catch (e: Exception) {
                    errorCount++
                    if (errorCount <= 3) {
                        Log.w(TAG, "Audio frame read error (attempt $errorCount/3): ", e)
                    }
                    if (errorCount > 3) {
                        Log.e(TAG, "Too many audio read errors, stopping capture")
                        running.set(false)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fatal error in audio loop", e)
        } finally {
            val duration = System.currentTimeMillis() - startTimeMs
            try {
                writer.close()
                Log.d(TAG, "WAV writer closed. Frames written: $frameCount, Duration: ${duration}ms")
            } catch (e: Exception) {
                Log.e(TAG, "Error closing WAV writer", e)
            }
            try {
                store.sealRecording(sessionId, wavFile)
                Log.d(TAG, "Recording sealed successfully for session $sessionId")
            } catch (e: Exception) {
                Log.e(TAG, "Error sealing recording", e)
            }
        }
    }

    private fun interleaveMonoPcmToStereo(
        left: ByteArray,
        right: ByteArray,
        inputLength: Int,
        out: ByteArray
    ) {
        var inIndex = 0
        var outIndex = 0

        while (inIndex + 1 < inputLength && outIndex + 3 < out.size) {
            out[outIndex] = left[inIndex]
            out[outIndex + 1] = left[inIndex + 1]
            out[outIndex + 2] = right[inIndex]
            out[outIndex + 3] = right[inIndex + 1]

            inIndex += 2
            outIndex += 4
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.d(TAG, "Task removed")
        stopCapture()
        super.onTaskRemoved(rootIntent)
    }

    companion object {
        private const val TAG = "RecordingService"
        const val ACTION_START = "com.voiprecorderroot.action.START"
        const val ACTION_STOP = "com.voiprecorderroot.action.STOP"
        const val EXTRA_PROJECTION_RESULT_CODE = "projection_result_code"
        const val EXTRA_PROJECTION_DATA = "projection_data"

        private const val CHANNEL_ID = "voip-recorder"
        private const val NOTIFICATION_ID = 1001
    }

    private var pendingProjectionCode: Int = 0
    private var pendingProjectionData: Intent? = null
}
