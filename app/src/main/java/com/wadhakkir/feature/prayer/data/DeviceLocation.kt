package com.wadhakkir.feature.prayer.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Why the phone gave no position, so the screen can offer the one step that solves it. */
enum class LocationProblem { DENIED, OFF, NO_FIX }

/** A position the phone already had: [ageMs] since it was measured, [accuracyM] its radius in metres. */
data class KnownFix(val lat: Double, val lon: Double, val ageMs: Long, val accuracyM: Float)

/**
 * One approximate position, only when the user asks for it, with the platform's own services (no Google
 * library). A phone may have several sources, and any one can be silent: indoors, without a network, or
 * switched off. So every usable source is asked at once and the first answer wins; when none answers, a
 * position from the last day is used, which is close enough for prayer times. A position whose own error is
 * tens of kilometres is no answer: it would move every prayer by minutes.
 */
object DeviceLocation {
    const val PERMISSION: String = Manifest.permission.ACCESS_COARSE_LOCATION
    /** New enough to use without asking the sensors again. */
    const val FRESH_MS = 2 * 60_000L
    /** Old, but better than no prayer times when no source answers. */
    const val USABLE_MS = 24 * 60 * 60_000L
    /** A wider circle than this can be another governorate; an approximate Android position is about 2 km. */
    const val MAX_ERROR_M = 20_000f
    private const val WAIT_MS = 35_000L
    private const val TAG = "WaLocation"

    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** The phone's location switch and at least one source this app may use. */
    fun isOn(context: Context): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(manager) && sources(manager).isNotEmpty()
    }

    /** The best of [fixes] not older than [maxAgeMs]: the newest, and the more precise of two equally old ones. */
    fun best(fixes: List<KnownFix>, maxAgeMs: Long): KnownFix? =
        fixes.filter { it.ageMs in 0..maxAgeMs && it.accuracyM <= MAX_ERROR_M }.minWithOrNull(compareBy({ it.ageMs / 60_000L }, { it.accuracyM }))

    /** Null when no source answered and nothing recent is known. Call only when [allowed] and [isOn]. */
    suspend fun read(context: Context): KnownFix? = withContext(Dispatchers.Main.immediate) {
        val manager = context.getSystemService(LocationManager::class.java) ?: return@withContext null
        val sources = sources(manager)
        val known = lastKnown(manager, sources)
        best(known, FRESH_MS)
            ?: withTimeoutOrNull(WAIT_MS) { firstAnswer(context, manager, sources) }
            ?: best(known, USABLE_MS)
    }

    /** Before Android 12 the GPS source needs the precise permission, which this app does not ask for. */
    private fun sources(manager: LocationManager): List<String> {
        val wanted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
        }
        return wanted.filter { name ->
            try {
                name in manager.allProviders && manager.isProviderEnabled(name)
            } catch (e: RuntimeException) { // some phones refuse the question instead of answering "no"
                Log.w(TAG, "$name cannot be used: ${e.javaClass.simpleName}")
                false
            }
        }
    }

    private fun Location.toFix() = KnownFix(
        latitude, longitude, (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000L,
        if (hasAccuracy()) accuracy else Float.MAX_VALUE,
    )

    @SuppressLint("MissingPermission") // the caller checks [allowed]; a refusal is handled below
    private fun lastKnown(manager: LocationManager, sources: List<String>): List<KnownFix> = sources.mapNotNull { name ->
        try {
            manager.getLastKnownLocation(name)?.toFix()
        } catch (e: RuntimeException) {
            Log.w(TAG, "$name has no last position: ${e.javaClass.simpleName}")
            null
        }
    }

    /** Asks every source together. Runs on the main thread, and so do the answers, so they never overlap. */
    @SuppressLint("MissingPermission")
    private suspend fun firstAnswer(context: Context, manager: LocationManager, sources: List<String>): KnownFix? =
        suspendCancellableCoroutine { waiting ->
            val signal = CancellationSignal()
            var left = sources.size
            fun answer(found: KnownFix?) {
                if (!waiting.isActive) return // another source was faster, or the user left
                val fix = found?.takeIf { it.accuracyM <= MAX_ERROR_M }
                left--
                if (fix == null && left > 0) return
                waiting.resume(fix)
                signal.cancel()
            }
            waiting.invokeOnCancellation { signal.cancel() }
            if (sources.isEmpty()) waiting.resume(null)
            for (name in sources) {
                if (!waiting.isActive) break
                try {
                    LocationManagerCompat.getCurrentLocation(manager, name, signal, ContextCompat.getMainExecutor(context)) { answer(it?.toFix()) }
                } catch (e: RuntimeException) {
                    Log.w(TAG, "$name refused: ${e.javaClass.simpleName}")
                    answer(null)
                }
            }
        }
}
