package com.wadhakkir.core.data.prefs

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.wadhakkir.core.notifications.failed

/**
 * A file of settings that can no longer be read, after the phone went off while it was written. Without this the app could never open
 * again, because it reads its settings first; so this one file begins again, and everything else stays.
 */
internal fun startAgain(name: String): ReplaceFileCorruptionHandler<Preferences> = ReplaceFileCorruptionHandler { e ->
    failed("WaPrefs", "reading $name", e)
    emptyPreferences()
}
