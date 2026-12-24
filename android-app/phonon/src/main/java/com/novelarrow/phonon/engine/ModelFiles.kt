package com.novelarrow.phonon.engine

import android.content.Context
import android.util.Log
import com.novelarrow.phonon.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** The runtime reads files, so the built-in model is copied out of the APK once per model. */
object ModelFiles {
    private const val TAG = "ModelFiles"
    private const val ASSETS = "model"
    private const val SPARE = 16L * 1024 * 1024

    @Synchronized
    fun prepare(context: Context): File {
        val assets = context.assets
        val id = assets.open("model-id.txt").bufferedReader().use { it.readText().trim() }
        val root = File(context.noBackupFilesDir, "models")
        val target = File(root, id)
        if (target.isDirectory) return target
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Cannot create the model folder")
        // Old models go first when a copy was interrupted, so they do not use up the space.
        root.listFiles()?.filter { it.name.endsWith(".partial") }?.forEach { delete(it) }

        val files = list(context, ASSETS)
        // An asset stream reports its whole length before anything is read.
        val needed = files.sumOf { path -> assets.open(path).use { it.available().toLong() } }
        if (root.usableSpace < needed + SPARE) throw UserError(R.string.not_enough_storage, "Not enough free storage")

        val partial = File(root, "$id.partial")
        for (path in files) {
            val out = File(partial, path.removePrefix("$ASSETS/"))
            val parent = out.parentFile
            if (parent != null && !parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create $parent")
            assets.open(path).use { input ->
                FileOutputStream(out).use { output ->
                    input.copyTo(output, 128 * 1024)
                    output.fd.sync()
                }
            }
        }
        if (!partial.renameTo(target)) throw IOException("Cannot save the model")
        root.listFiles()?.filter { it.name != id }?.forEach { delete(it) }
        return target
    }

    private fun list(context: Context, path: String): List<String> {
        val children = context.assets.list(path).orEmpty()
        return if (children.isEmpty()) listOf(path) else children.flatMap { list(context, "$path/$it") }
    }

    private fun delete(file: File) {
        if (!file.deleteRecursively()) Log.w(TAG, "Could not delete $file")
    }
}
