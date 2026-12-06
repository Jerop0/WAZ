package com.wadhakkir.feature.content.sync

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** SHA-256 helpers. The server (PHP) computes the identical value; CRC32 is never used for content. */
object ContentChecksum {

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /** Streaming digest so large media never has to fit in memory. */
    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            md.update(buffer, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    /**
     * Integrity value of a post revision: SHA-256 over `postId \n revision \n title \n body` (UTF-8).
     * Binding the revision stops a stale payload from being accepted as a newer one.
     */
    fun postChecksum(postId: String, revision: Int, title: String, body: String): String =
        sha256Hex("$postId\n$revision\n$title\n$body")
}
