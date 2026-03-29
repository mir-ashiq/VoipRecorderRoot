package com.voiprecorderroot.capture

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavWriter(
    private val outputFile: File,
    private val sampleRate: Int,
    private val channels: Short,
    private val bitsPerSample: Short
) {
    private val raf = RandomAccessFile(outputFile, "rw")
    private var dataBytesWritten: Long = 0

    init {
        writeHeaderPlaceholder()
    }

    fun writeInterleavedPcm(chunk: ByteArray, length: Int) {
        if (length <= 0) return
        raf.write(chunk, 0, length)
        dataBytesWritten += length
    }

    fun close() {
        raf.seek(0)
        writeHeader(
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            dataSize = dataBytesWritten
        )
        raf.close()
    }

    private fun writeHeaderPlaceholder() {
        repeat(44) { raf.write(0) }
    }

    private fun writeHeader(sampleRate: Int, channels: Short, bitsPerSample: Short, dataSize: Long) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val chunkSize = 36 + dataSize

        val buf = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray())
        buf.putInt(chunkSize.toInt())
        buf.put("WAVE".toByteArray())

        buf.put("fmt ".toByteArray())
        buf.putInt(16)  // subchunk1 size
        buf.putShort(1)  // AudioFormat (PCM)
        buf.putShort(channels)
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign)
        buf.putShort(bitsPerSample)

        buf.put("data".toByteArray())
        buf.putInt(dataSize.toInt())

        raf.write(buf.array())
    }
}
