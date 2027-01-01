package com.wadhakkir.core.notifications

import android.content.BroadcastReceiver
import android.util.Log
import com.wadhakkir.core.diagnostics.ProblemReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs [block]; a failure is logged and never closes the app. For work beside the screen, such as arming
 * alarms: if it fails, the app must still open. [LinkageError] is included because a call that the phone's
 * Android version does not have is an Error, not an Exception. Cancellation is always passed on.
 *
 * @return false when [block] failed.
 */
internal inline fun keepRunning(tag: String, what: String, block: () -> Unit): Boolean = try {
    block()
    true
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    failed(tag, what, e)
} catch (e: LinkageError) {
    failed(tag, what, e)
}

/** In the log of the phone, and in the report that the person may copy. */
internal fun failed(tag: String, what: String, e: Throwable): Boolean {
    Log.e(tag, "$what failed", e)
    ProblemReport.caught("$tag: $what", e)
    return false
}

/** For a scope of its own: what nobody caught is written down and does not close the app. */
internal fun keepRunningHandler(tag: String): CoroutineExceptionHandler = CoroutineExceptionHandler { _, e -> failed(tag, "background work", e) }

/**
 * The work of a receiver away from the main thread. A failure is logged, and the work ends before Android counts the receiver as not
 * answering.
 */
internal fun BroadcastReceiver.workInBackground(tag: String, what: String, block: suspend () -> Unit) {
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    receivers.launch {
        try {
            keepRunning(tag, what) { withTimeoutOrNull(RECEIVER_MS) { block() } }
        } finally {
            pending?.finish()
        }
    }
}

private const val RECEIVER_MS = 9_000L
private val receivers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
