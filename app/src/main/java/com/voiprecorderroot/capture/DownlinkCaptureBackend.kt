package com.voiprecorderroot.capture

interface DownlinkCaptureBackend {
    fun isAvailable(): Boolean
    fun start(sessionId: String): Boolean
    fun read(buffer: ByteArray): Int
    fun stop()
    fun backendName(): String
}
