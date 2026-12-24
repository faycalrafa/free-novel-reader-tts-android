package com.novelarrow.phonon.studio

import de.sciss.jump3r.Main
import java.io.File
import java.io.IOException

/** Encodes [wav] to [mp3] with the pure-Java LAME encoder. Throws if no audio came out. */
fun encodeMp3(wav: File, mp3: File) {
    mp3.delete()
    val result = Main().run(arrayOf("--silent", "-b", "128", wav.absolutePath, mp3.absolutePath))
    if (result != 0 || mp3.length() == 0L) {
        mp3.delete()
        throw IOException("MP3 encoding failed with code $result")
    }
}
