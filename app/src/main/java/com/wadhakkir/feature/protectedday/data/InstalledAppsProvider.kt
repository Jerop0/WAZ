package com.wadhakkir.feature.protectedday.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wrapper around [PackageManager] that lists installed launchable apps.
 *
 * Android 11+ requires a `<queries>` block in the manifest for launcher intents.
 * System non-launchable apps and the app's own package are excluded.
 */
class InstalledAppsProvider(private val context: Context) {

    data class AppInfo(
        val packageName: String,
        val label: String,
    )

    private val pm: PackageManager get() = context.packageManager

    /**
     * Returns all launchable apps sorted by localized label, excluding this app.
     * Safe to call from a coroutine; the PM query itself is executed on [Dispatchers.IO].
     */
    suspend fun loadLaunchableApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val ownPackage = context.packageName
        val activities: List<ResolveInfo> = try {
            pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        } catch (_: Throwable) {
            emptyList()
        }

        activities
            .mapNotNull { resolveInfo ->
                val info = resolveInfo.activityInfo?.applicationInfo ?: return@mapNotNull null
                val packageName = info.packageName
                if (packageName == ownPackage) return@mapNotNull null
                AppInfo(
                    packageName = packageName,
                    label = info.loadLabel(pm)?.toString() ?: packageName,
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /** Whether the given package is installed and launchable. */
    fun isLaunchable(packageName: String): Boolean {
        return try {
            pm.getApplicationInfo(packageName, 0).enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
