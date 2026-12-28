package com.wadhakkir.update

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** One answer of the server for a file. [from] is the first byte it sends: 0 when it does not continue a broken download. */
class Piece(val from: Long, val body: InputStream)

/** Asks the update server. It sends no header about the phone, its user or its version. */
class UpdateServer(private val base: String, private val testBase: String?) {
    /** The newest version, null when there is none. An [IOException] means that the server was not reached. */
    fun latest(beta: Boolean): UpdateInfo? {
        val c = open("$base/app/latest?channel=" + if (beta) "test" else "all")
        try {
            return when (c.responseCode) {
                200 -> UpdateInfo.parse(c.inputStream.use { s -> s.readNBytesUpTo(64 * 1024) }.toString(Charsets.UTF_8))
                204, 404 -> null
                else -> throw IOException("HTTP ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    fun piece(url: String, from: Long): Piece {
        val c = open(url)
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        return when (c.responseCode) {
            206 -> Piece(from, c.inputStream)
            200 -> Piece(0, c.inputStream)
            else -> throw IOException("HTTP ${c.responseCode}")
        }
    }

    private fun open(url: String): HttpURLConnection {
        if (!UpdateRules.addressAllowed(url, testBase)) throw IOException("not https")
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "wadhakkir")
        }
    }

    private fun InputStream.readNBytesUpTo(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < max) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}

object UpdateDownload {
    /**
     * Brings [info] into [target] and returns the hash of the whole file. What an earlier try left in the «.part» file is
     * continued. When the connection breaks, the part stays for the next time and the [IOException] goes to the caller.
     */
    fun fetch(info: UpdateInfo, target: File, piece: (String, Long) -> Piece, onProgress: (Float) -> Unit = {}, stopped: () -> Boolean = { false }): String {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        if (part.length() > info.size) part.delete()
        if (part.length() < info.size) {
            val got = piece(info.url, part.length())
            RandomAccessFile(part, "rw").use { out ->
                out.setLength(got.from)
                out.seek(got.from)
                got.body.use { body ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (stopped()) throw IOException("stopped")
                        val n = body.read(buffer)
                        if (n < 0) break
                        if (out.filePointer + n > info.size) throw IOException("longer than promised")
                        out.write(buffer, 0, n)
                        onProgress(out.filePointer.toFloat() / info.size)
                    }
                }
            }
            if (part.length() < info.size) throw IOException("broken off at ${part.length()} of ${info.size}")
        }
        val hash = sha256(part)
        target.delete()
        if (!part.renameTo(target)) throw IOException("cannot keep the file")
        return hash
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
