package com.wadhakkir.core.notifications

import android.util.Log
import kotlinx.coroutines.CancellationException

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
    Log.e(tag, "$what failed", e)
    false
} catch (e: LinkageError) {
    Log.e(tag, "$what failed", e)
    false
}
