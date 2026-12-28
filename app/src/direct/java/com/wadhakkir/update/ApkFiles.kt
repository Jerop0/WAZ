package com.wadhakkir.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest

/** Who signed the app that runs, and who signed a file. */
object ApkFiles {
    fun installed(context: Context): ApkIdentity {
        val info = context.packageManager.getPackageInfo(context.packageName, flags())
        return ApkIdentity(info.packageName, PackageInfoCompat.getLongVersionCode(info), certificates(info))
    }

    /** Null when Android cannot read the file as an app. */
    fun read(context: Context, file: File): ApkIdentity? = runCatching {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(file.path, flags()) ?: return null
        var found = certificates(info)
        if (found.isEmpty()) {
            // Some versions of Android fill only the older field for a file that is not installed.
            @Suppress("DEPRECATION")
            found = hashes(pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)?.signatures)
        }
        ApkIdentity(info.packageName, PackageInfoCompat.getLongVersionCode(info), found)
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun flags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun certificates(info: PackageInfo): Set<String> =
        hashes(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else info.signatures)

    private fun hashes(signatures: Array<out Signature>?): Set<String> = signatures.orEmpty().map { s ->
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }.toSet()
}
