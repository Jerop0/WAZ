package com.wadhakkir.core.notifications

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Helpers for the two background-reliability settings that live OUTSIDE the app's own controls:
 * Android battery optimization and (on some manufacturers) extra auto-start/background limits.
 *
 * Policy stance (see references/notifications-and-play-policy.md):
 *  - We only READ battery-optimization state (`PowerManager.isIgnoringBatteryOptimizations`), which
 *    needs no permission, and OPEN the user-controlled system settings. We never fire
 *    `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` / the `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
 *    permission — that is restricted by Google Play to narrow use cases this reminder app is not in.
 *  - For manufacturer auto-start limits we never launch undocumented OEM components (they crash or
 *    open unrelated screens). We show concise manual steps and open the app's own system settings
 *    page, from which every OEM exposes its battery/auto-start controls.
 *  - Opening a settings screen is never treated as "granted": status is always re-read on return.
 */
object BackgroundRestrictions {

    /** True when the app is exempt from battery optimization (more reliable background delivery). */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    /**
     * Open the system's battery-optimization list (documented, no special permission). This is the
     * settings screen the user controls — NOT the direct "allow" request dialog. Falls back to the
     * app's details page if the list activity is unavailable.
     */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(context, list) || openAppDetailsSettings(context)
    }

    /** Open this app's system settings page (battery / auto-start / background live under here on every OEM). */
    fun openAppDetailsSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(context, intent)
    }

    /** Manufacturer guidance for the current device, or null for OEMs with no extra known limits. */
    fun oemGuidance(): OemGuidance? = oemGuidanceFor(Build.MANUFACTURER)

    private fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent); true }.getOrDefault(false)

    /** Concise, device-specific manual steps shown alongside the generic app-settings shortcut. */
    data class OemGuidance(val label: String, val steps: List<String>)

    /**
     * Pure manufacturer → guidance mapping (JVM-testable). Covers the OEMs that are widely known to
     * apply aggressive auto-start/background limits; others return null and rely on the generic
     * battery-optimization control, which is the honest generic fallback.
     */
    fun oemGuidanceFor(manufacturer: String?): OemGuidance? {
        val m = manufacturer?.trim()?.lowercase() ?: return null
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> OemGuidance(
                "Xiaomi / Redmi / POCO (MIUI)",
                listOf(
                    "الإعدادات ← التطبيقات ← إدارة التطبيقات ← وَذَكِّر.",
                    "فعّل «التشغيل التلقائي» (Autostart).",
                    "في «توفير البطارية» اختر «بلا قيود» (No restrictions).",
                ),
            )
            m.contains("huawei") || m.contains("honor") -> OemGuidance(
                "Huawei / Honor (EMUI / MagicOS)",
                listOf(
                    "الإعدادات ← البطارية ← تشغيل التطبيقات (App launch).",
                    "أوقف الإدارة التلقائية لوَذَكِّر وأدِرها يدويًا.",
                    "فعّل «التشغيل التلقائي» و«التشغيل الثانوي» و«العمل في الخلفية».",
                ),
            )
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> OemGuidance(
                "OPPO / realme / OnePlus (ColorOS / OxygenOS)",
                listOf(
                    "الإعدادات ← البطارية ← استخدام البطارية في الخلفية ← وَذَكِّر ← «السماح بالنشاط في الخلفية».",
                    "فعّل «التشغيل التلقائي» (Auto-launch) لوَذَكِّر إن وُجد.",
                ),
            )
            m.contains("vivo") || m.contains("iqoo") -> OemGuidance(
                "vivo / iQOO (Funtouch / OriginOS)",
                listOf(
                    "الإعدادات ← البطارية ← استهلاك الطاقة العالي في الخلفية ← فعّل وَذَكِّر.",
                    "فعّل «التشغيل التلقائي» (Auto-start) لوَذَكِّر.",
                ),
            )
            m.contains("samsung") -> OemGuidance(
                "Samsung (One UI)",
                listOf(
                    "الإعدادات ← البطارية ← حدود استخدام الخلفية ← تأكد أن وَذَكِّر ليس ضمن «التطبيقات الخاملة».",
                    "في معلومات التطبيق ← البطارية اختر «غير مقيَّد» (Unrestricted).",
                ),
            )
            m.contains("meizu") || m.contains("asus") || m.contains("letv") ||
                m.contains("lenovo") || m.contains("tecno") || m.contains("infinix") ||
                m.contains("itel") -> OemGuidance(
                "جهازك قد يطبّق قيودًا إضافية على الخلفية",
                listOf(
                    "افتح إعدادات التطبيق ثم البطارية واسمح بالعمل في الخلفية دون قيود.",
                    "ابحث عن «التشغيل التلقائي» أو «إدارة بدء التشغيل» وفعّل وَذَكِّر.",
                ),
            )
            else -> null
        }
    }
}
