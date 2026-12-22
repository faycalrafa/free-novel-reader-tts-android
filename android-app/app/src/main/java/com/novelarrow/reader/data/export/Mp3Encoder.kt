package com.novelarrow.reader.data.export

import com.novelarrow.reader.util.AppLogger
import de.sciss.jump3r.Main
import java.io.File

/** Encodes WAV files to MP3 with the pure-Java LAME encoder. */
internal object Mp3Encoder {

    private const val TAG = "Mp3Encoder"

    fun encode(wavFile: File, mp3File: File): Boolean {
        return try {
            val main = Main()
            val args = arrayOf("-b", "128", wavFile.absolutePath, mp3File.absolutePath)
            main.run(args)
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed encoding WAV to MP3: ${e.message}", e)
            false
        }
    }
}
