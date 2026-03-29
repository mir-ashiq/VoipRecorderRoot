package com.voiprecorderroot.model

data class RecordingSession(
    val sessionId: String,
    val startedAtMs: Long,
    val sourceApp: String,
    val includeVideo: Boolean,
    val includeUplinkAudio: Boolean,
    val includeDownlinkAudio: Boolean
)
