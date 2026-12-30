package com.tevoc.app.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

/** Manages the user-approved shared-storage workspace: /storage/emulated/0/Tevoc. */
class TevocStorage(private val context: Context) {
    val root: File get() = File(Environment.getExternalStorageDirectory(), "Tevoc")
    val music: File get() = File(root, "Music")
    val output: File get() = File(root, "Output")

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    fun useWorkspace(): Result<File> = runCatching {
        check(hasAllFilesAccess()) { "All Files Access belum diberikan." }
        check(root.isDirectory) { "Folder Tevoc belum ada. Gunakan Make New Folder terlebih dahulu." }
        listOf(music, output).forEach { dir -> if (!dir.exists() && !dir.mkdirs()) error("Gagal membuat folder: ${dir.absolutePath}") }
        root
    }

    fun createWorkspace(): Result<File> = runCatching {
        check(hasAllFilesAccess()) { "All Files Access belum diberikan." }
        listOf(root, music, output).forEach { dir ->
            if (!dir.exists() && !dir.mkdirs()) error("Gagal membuat folder: ${dir.absolutePath}")
        }
        root
    }

    fun listMp3(): List<File> = if (music.exists()) {
        music.listFiles()?.filter { it.isFile && it.extension.equals("mp3", true) }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
    } else emptyList()

    fun importAudio(uri: Uri): Result<File> = runCatching {
        check(hasAllFilesAccess()) { "All Files Access belum diberikan." }
        createWorkspace().getOrThrow()
        val displayName = queryDisplayName(uri) ?: "audio-${System.currentTimeMillis()}.mp3"
        val safeName = safeFileName(displayName)
        require(safeName.endsWith(".mp3", true)) { "Versi 0.1.0 hanya mengimpor file MP3." }
        var destination = File(music, safeName)
        if (destination.exists()) destination = File(music, "${destination.nameWithoutExtension}-${System.currentTimeMillis()}.mp3")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "File sumber tidak dapat dibuka." }
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        destination
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
}
