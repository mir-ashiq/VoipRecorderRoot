package com.voiprecorderroot.capture

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.util.Log

class UplinkAudioCapturer {
    private var recorder: AudioRecord? = null
    private var bufferSize: Int = 0

    fun start(): Boolean {
        if (recorder != null) {
            Log.w(TAG, "Recorder already started")
            return true
        }

        val sampleRate = 48000
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minBuffer <= 0) {
            Log.e(TAG, "Invalid minBuffer size: $minBuffer")
            return false
        }
        bufferSize = minBuffer * 2
        Log.d(TAG, "Buffer size: $bufferSize bytes")

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException creating AudioRecord (permission denied?)", e)
            return false
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "IllegalArgumentException creating AudioRecord (invalid config?)", e)
            return false
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord initialization failed, state=${record.state}")
            record.release()
            return false
        }

        recorder = record
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        recorder?.startRecording()
        val isRecording = recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING
        Log.d(TAG, "AudioRecord started, recordingState=$isRecording")
        return isRecording
    }

    fun read(buffer: ByteArray): Int {
        val active = recorder ?: return 0
        return active.read(buffer, 0, buffer.size)
    }

    fun recommendedBufferSize(): Int = if (bufferSize > 0) bufferSize else 4096

    fun stop() {
        try {
            recorder?.stop()
            Log.d(TAG, "AudioRecord stopped")
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping recorder", e)
        }
        recorder?.release()
        recorder = null
        Log.d(TAG, "AudioRecord released")
    }

    companion object {
        private const val TAG = "UplinkAudioCapturer"
    }
}
