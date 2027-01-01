package com.wadhakkir.core

import com.wadhakkir.core.diagnostics.ProblemReport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProblemReportTest {
    @Test
    fun itNamesTheErrorsAndThePlacesAndNotWhatThePersonWrote() {
        val text = ProblemReport.describe(IllegalStateException("هدفي: أن أحفظ البقرة", RuntimeException("mustafa 0100")))
        assertTrue(text, "java.lang.IllegalStateException" in text && "caused by java.lang.RuntimeException" in text && "ProblemReportTest" in text)
        assertFalse(text, "هدفي" in text || "mustafa" in text)
    }

    @Test
    fun aRingOfCausesEnds() {
        val a = RuntimeException()
        val b = IllegalStateException(a)
        a.initCause(b)
        assertTrue(ProblemReport.describe(a).lines().count { it.startsWith("caused by") } <= 3)
    }
}
