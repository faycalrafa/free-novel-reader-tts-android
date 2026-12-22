package com.novelarrow.reader.data.export

import com.novelarrow.reader.util.AppLogger
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Joins and measures WAV files with a plain 44-byte header. */
internal object WavFiles {

    private const val TAG = "WavFiles"

    fun concatenate(wavFiles: List<File>, outputFile: File) {
        if (wavFiles.isEmpty()) return
        if (wavFiles.size == 1) {
            wavFiles[0].copyTo(outputFile, overwrite = true)
            return
        }

        val firstFile = wavFiles[0]
        val headerBytes = ByteArray(44)
        FileInputStream(firstFile).use { it.read(headerBytes) }

        var totalPcmBytes = 0L
        FileOutputStream(outputFile).use { fos ->
            fos.write(headerBytes) // Placeholder header
            val buffer = ByteArray(16 * 1024)

            for (file in wavFiles) {
                FileInputStream(file).use { fis ->
                    fis.skip(44) // Skip WAV header
                    var bytesRead: Int
                    while (fis.read(buffer).also { bytesRead = it } != -1) {
                        fos.write(buffer, 0, bytesRead)
                        totalPcmBytes += bytesRead
                    }
                }
            }
        }

        // Correct WAV header chunk sizes in outputFile
        RandomAccessFile(outputFile, "rw").use { raf ->
            val totalFileSize = 44 + totalPcmBytes
            // Offset 4: ChunkSize (FileSize - 8)
            val chunkSize = (totalFileSize - 8).toInt()
            val chunkSizeBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(chunkSize).array()
            raf.seek(4)
            raf.write(chunkSizeBytes)

            // Offset 40: Subchunk2Size (total PCM bytes)
            val subchunk2Bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(totalPcmBytes.toInt()).array()
            raf.seek(40)
            raf.write(subchunk2Bytes)
        }
    }

    fun durationSeconds(wavFile: File): Double {
        return try {
            val header = ByteArray(44)
            FileInputStream(wavFile).use { it.read(header) }
            val byteRate = ByteBuffer.wrap(header, 28, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val pcmBytes = (wavFile.length() - 44).coerceAtLeast(0)
            if (byteRate > 0) pcmBytes.toDouble() / byteRate.toDouble() else 0.0
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed reading duration of ${wavFile.name}: ${e.message}", e)
            0.0
        }
    }
}
