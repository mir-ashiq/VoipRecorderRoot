package com.voiprecorderroot.nativebridge

/**
 * Contract for vendor-specific root backend implementations.
 * Implementations are expected to be JNI-backed and provide PCM16 mono frames.
 */
interface NativeBackendContract {
    fun name(): String
    fun initialize(sessionId: String): Boolean
    fun readPcm(buffer: ByteArray): Int
    fun shutdown()
}
