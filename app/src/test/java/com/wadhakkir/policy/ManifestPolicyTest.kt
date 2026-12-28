package com.wadhakkir.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps the source manifest in step with the permission inventory in
 * docs/GOOGLE_PLAY_ANDROID_POLICY.md. Adding a permission, exporting a component or widening the
 * accessibility service must be a deliberate change here AND in that document.
 */
class ManifestPolicyTest {

    private fun xml(path: String): Element {
        val file = listOf(File(path), File("app/$path")).first { it.isFile }
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.all(tag: String): List<Element> =
        getElementsByTagName(tag).let { n -> (0 until n.length).map { n.item(it) as Element } }

    private fun Element.a(name: String): String = getAttribute("android:$name")

    private val manifest = xml("src/main/AndroidManifest.xml")

    @Test
    fun declaredPermissionsMatchTheInventory() {
        val declared = manifest.all("uses-permission").map { it.a("name").removePrefix("android.permission.") }.toSet()
        assertEquals(INVENTORY, declared)
    }

    @Test
    fun restrictedPermissionsAreNeverDeclared() {
        val declared = manifest.all("uses-permission").map { it.a("name").removePrefix("android.permission.") }
        val forbidden = listOf(
            "USE_EXACT_ALARM", "ACCESS_FINE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "QUERY_ALL_PACKAGES",
            "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "REQUEST_INSTALL_PACKAGES", "FOREGROUND_SERVICE_SPECIAL_USE", "USE_FULL_SCREEN_INTENT", "READ_MEDIA_VIDEO", "SYSTEM_ALERT_WINDOW",
        )
        forbidden.forEach { assertFalse("$it must not be declared", it in declared) }
    }

    @Test
    fun onlyTheLauncherAndTheRecitationAreExported() {
        val exported = listOf("activity", "service", "receiver", "provider")
            .flatMap { manifest.all(it) }
            .filter { it.a("exported") == "true" }
        assertEquals(setOf(".MainActivity", ".feature.quran.voice.QuranVoiceService"), exported.map { it.a("name") }.toSet())
    }

    /** «عرض المنشور»: a window of its own over the current screen, with no overlay permission. */
    @Test
    fun theReadingWindowIsASeparateSeeThroughActivity() {
        val window = manifest.all("activity").single { it.a("name") == ".feature.notice.ui.NoticeActivity" }
        assertEquals("false", window.a("exported"))
        assertEquals("true", window.a("excludeFromRecents"))
        assertEquals("singleTask", window.a("launchMode"))
        assertTrue("closing it must not bring the app forward", window.a("taskAffinity").endsWith(".notice"))
        assertEquals("@style/Theme.WaDhakkir.Notice", window.a("theme"))
        val theme = xml("src/main/res/values/themes.xml").all("style").single { it.getAttribute("name") == "Theme.WaDhakkir.Notice" }
        assertEquals("true", theme.all("item").single { it.getAttribute("name") == "android:windowIsTranslucent" }.textContent)
        // Only the launcher shows over nothing else; a locked phone asks for the unlock first.
        assertTrue(manifest.all("activity").all { it.a("showWhenLocked").isEmpty() && it.a("turnScreenOn").isEmpty() })
    }

    /** The copy from us may install its own new versions; the one for Google Play may not (the build checks its merged manifest too). */
    @Test
    fun onlyTheDirectBuildMayInstallItsUpdates() {
        val direct = xml("src/direct/AndroidManifest.xml")
        assertEquals(
            setOf("REQUEST_INSTALL_PACKAGES", "UPDATE_PACKAGES_WITHOUT_USER_ACTION"),
            direct.all("uses-permission").map { it.a("name").removePrefix("android.permission.") }.toSet(),
        )
        assertTrue(direct.all("receiver").all { it.a("exported") == "false" })
        assertFalse(listOf("src/play/AndroidManifest.xml", "app/src/play/AndroidManifest.xml").any { File(it).exists() })
        val play = listOf(File("src/play"), File("app/src/play")).first { it.isDirectory }
        play.walkTopDown().filter { it.isFile }.forEach { assertFalse(it.name, "PackageInstaller" in it.readText()) }
    }

    /** Protected Day is not part of the app: no build asks for Usage Access or Accessibility. */
    @Test
    fun protectedDayIsNeverDeclared() {
        val main = manifest.all("uses-permission").map { it.a("name") } + listOf("activity", "service", "receiver").flatMap { manifest.all(it) }.map { it.a("name") }
        assertFalse(main.any { "protectedday" in it || it.endsWith("PACKAGE_USAGE_STATS") })
        assertTrue(manifest.all("queries").isEmpty())
        assertFalse(listOf("src/debug/AndroidManifest.xml", "app/src/debug/AndroidManifest.xml").any { File(it).exists() })
    }

    @Test
    fun everyForegroundServiceDeclaresItsTypeAndPermission() {
        val typed = manifest.all("service").filter { it.a("foregroundServiceType").isNotEmpty() }
        assertEquals(FOREGROUND_SERVICES, typed.associate { it.a("name").substringAfterLast('.') to it.a("foregroundServiceType") })
    }

    @Test
    fun accessibilityServiceCannotReadWindowContent() {
        val config = xml("src/main/res/xml/protected_day_accessibility_service_config.xml")
        assertEquals("false", config.a("canRetrieveWindowContent"))
        assertEquals("typeWindowStateChanged", config.a("accessibilityEventTypes"))
        listOf("canTakeScreenshot", "canRequestFilterKeyEvents", "canPerformGestures", "isAccessibilityTool").forEach {
            assertFalse("$it must stay off", config.a(it) == "true")
        }
    }

    @Test
    fun prayerLocationIsExcludedFromEveryBackupPath() {
        val application = manifest.all("application").single()
        assertEquals("@xml/waz_backup", application.a("fullBackupContent"))
        assertEquals("@xml/waz_extraction", application.a("dataExtractionRules"))

        val path = "datastore/prayer_location_prefs.preferences_pb"
        fun excludes(e: Element) = e.all("exclude").any { it.getAttribute("domain") == "file" && it.getAttribute("path") == path }
        assertTrue(excludes(xml("src/main/res/xml/waz_backup.xml")))
        val extraction = xml("src/main/res/xml/waz_extraction.xml")
        assertTrue(excludes(extraction.all("cloud-backup").single()))
        assertTrue(excludes(extraction.all("device-transfer").single()))
    }

    private companion object {
        val INVENTORY = setOf(
            "POST_NOTIFICATIONS", "INTERNET", "ACCESS_COARSE_LOCATION", "ACCESS_NETWORK_STATE",
            "SCHEDULE_EXACT_ALARM", "WAKE_LOCK", "RECEIVE_BOOT_COMPLETED",
            "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "VIBRATE",
        )
        val FOREGROUND_SERVICES = mapOf(
            "AdhanPlaybackService" to "mediaPlayback",
            "QuranVoiceService" to "mediaPlayback",
        )
    }
}
