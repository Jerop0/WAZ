package com.wadhakkir.core

import com.wadhakkir.core.notifications.BackgroundRestrictions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure manufacturer → background-guidance mapping (the Android intent helpers are not unit-tested). */
class BackgroundRestrictionsTest {

    @Test fun `null or blank manufacturer has no OEM guidance`() {
        assertNull(BackgroundRestrictions.oemGuidanceFor(null))
        assertNull(BackgroundRestrictions.oemGuidanceFor(""))
        assertNull(BackgroundRestrictions.oemGuidanceFor("   "))
    }

    @Test fun `known aggressive OEMs return non-empty steps, case-insensitively`() {
        for (m in listOf("Xiaomi", "redmi", "POCO", "HUAWEI", "Honor", "OPPO", "realme", "OnePlus", "vivo", "iQOO", "samsung")) {
            val g = BackgroundRestrictions.oemGuidanceFor(m)
            assertNotNull("expected guidance for $m", g)
            assertTrue("expected steps for $m", g!!.steps.isNotEmpty())
            assertTrue("expected label for $m", g.label.isNotBlank())
        }
    }

    @Test fun `xiaomi family maps to the MIUI autostart guidance`() {
        val g = BackgroundRestrictions.oemGuidanceFor("Xiaomi")!!
        assertTrue(g.label.contains("MIUI"))
        assertTrue(g.steps.any { it.contains("التلقائي") })
    }

    @Test fun `unknown manufacturer falls back to generic (null OEM guidance)`() {
        assertNull(BackgroundRestrictions.oemGuidanceFor("Google"))
        assertNull(BackgroundRestrictions.oemGuidanceFor("SomeUnknownOem"))
    }

    @Test fun `substring match tolerates vendor suffixes`() {
        assertEquals(
            BackgroundRestrictions.oemGuidanceFor("Xiaomi")!!.label,
            BackgroundRestrictions.oemGuidanceFor("Xiaomi Communications Co., Ltd.")!!.label,
        )
    }
}
