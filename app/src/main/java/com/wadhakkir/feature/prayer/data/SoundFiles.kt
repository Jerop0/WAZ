package com.wadhakkir.feature.prayer.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.SoundChoice
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * «صوت من هاتفي»: a tone from the phone's list or a file the user picked. The app keeps a copy of its own in files/sounds, so
 * the sound still works when the original moves, and needs no storage permission: Android's own picker hands over the one file.
 */
object SoundFiles {
    private const val DIR = "sounds"
    private const val TAG = "WaSound"
    /** Longer than any Adhan at a good quality. */
    const val MAX_BYTES = 20L * 1024 * 1024
    /** The program that plays the sound of a notification channel must be allowed to read the copy. */
    private const val SYSTEM_UI = "com.android.systemui"

    sealed interface Import {
        data class Ready(val choice: SoundChoice) : Import
        data object TooLarge : Import
        data object Unplayable : Import
    }

    private fun dir(context: Context) = File(context.filesDir, DIR)
    fun file(context: Context, name: String): File = File(dir(context), name)

    /** The copy is there and is not empty. */
    fun isReady(context: Context, choice: SoundChoice): Boolean =
        choice.sound != AlertSound.DEVICE || choice.file?.let { file(context, it).length() > 0L } == true

    /** The address a channel plays; null when the copy is gone. */
    fun uri(context: Context, name: String): Uri? {
        val file = file(context, name).takeIf { it.length() > 0L } ?: return null
        return try {
            FileProvider.getUriForFile(context, context.packageName + ".sounds", file)
                .also { context.grantUriPermission(SYSTEM_UI, it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "the sound copy has no address", e)
            null
        } catch (e: SecurityException) {
            Log.e(TAG, "the sound copy cannot be shared with the system", e)
            null
        }
    }

    /** Copies [source], checks that it can be played, and gives the copy a name of its own. Nothing is kept when it cannot. */
    suspend fun import(context: Context, source: Uri): Import = withContext(Dispatchers.IO) {
        val title = titleOf(context, source)
        val partial = File(dir(context).apply { mkdirs() }, "import.tmp")
        try {
            val hash = copy(context, source, partial) ?: return@withContext Import.TooLarge
            if (!playable(partial)) return@withContext Import.Unplayable
            // The moment is part of the name: Android never changes the sound of a channel, so choosing a file again needs a new one.
            val name = hash.take(24) + System.currentTimeMillis().toString(36) + "." + extension(context, source)
            if (partial.renameTo(file(context, name))) Import.Ready(SoundChoice(AlertSound.DEVICE, name, title)) else Import.Unplayable
        } catch (e: IOException) {
            Log.w(TAG, "the chosen sound could not be read: ${e.javaClass.simpleName}")
            Import.Unplayable
        } catch (e: SecurityException) {
            Log.w(TAG, "the chosen sound may not be read")
            Import.Unplayable
        } finally {
            partial.delete()
        }
    }

    /** @return the SHA-256 of what was copied, or null when it is larger than [MAX_BYTES]. */
    private fun copy(context: Context, source: Uri, target: File): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("no stream")
        input.use { from ->
            target.outputStream().use { to ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = from.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) return null
                    digest.update(buffer, 0, read)
                    to.write(buffer, 0, read)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun playable(file: File): Boolean {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes" &&
                (reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) > 0L
        } catch (_: RuntimeException) { // how the reader reports a file it does not know
            false
        } finally {
            reader.release()
        }
    }

    private fun extension(context: Context, source: Uri): String = when (context.contentResolver.getType(source)?.lowercase()) {
        "audio/ogg", "application/ogg", "audio/vorbis", "audio/opus" -> "ogg"
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
        "audio/x-wav", "audio/wav" -> "wav"
        "audio/flac" -> "flac"
        else -> "bin"
    }

    /** The name the user sees. A line that separates the parts of a saved choice cannot be in it. */
    private fun titleOf(context: Context, source: Uri): String {
        val fileName = if (source.scheme != ContentResolver.SCHEME_CONTENT) null else runCatching {
            context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        val name = fileName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            ?: runCatching { RingtoneManager.getRingtone(context, source)?.getTitle(context) }.getOrNull()
        return name.orEmpty().replace('|', ' ').trim().take(60).ifBlank { AlertSound.DEVICE.labelAr }
    }

    /** Deletes the copies that no choice needs any more. A copy made a moment ago may not be chosen yet, so it waits. */
    fun keepOnly(context: Context, names: Set<String>, nowMs: Long = System.currentTimeMillis()) {
        dir(context).listFiles().orEmpty()
            .filter { it.name !in names && nowMs - it.lastModified() > GRACE_MS }
            .forEach { it.delete() }
    }

    private const val GRACE_MS = 10 * 60_000L
}
