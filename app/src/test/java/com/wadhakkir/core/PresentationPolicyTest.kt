package com.wadhakkir.core

import com.wadhakkir.core.notifications.DeliverVia
import com.wadhakkir.core.notifications.OverlayStatus
import com.wadhakkir.core.notifications.PresentationMode
import com.wadhakkir.core.notifications.PresentationPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class PresentationPolicyTest {

    @Test
    fun overlayIsUsedOnlyWhenChosenAndGranted() {
        assertEquals(DeliverVia.OVERLAY, PresentationPolicy.choose(PresentationMode.OVERLAY, overlayGranted = true))
    }

    @Test
    fun deniedOrRevokedOverlayFallsBackToTheOrdinaryNotification() {
        assertEquals(DeliverVia.NOTIFICATION, PresentationPolicy.choose(PresentationMode.OVERLAY, overlayGranted = false))
        assertEquals(DeliverVia.NOTIFICATION, PresentationPolicy.fallbackAfterOverlayFailure())
    }

    @Test
    fun grantedOverlayDoesNotChangeAUserWhoPrefersNotifications() {
        assertEquals(DeliverVia.NOTIFICATION, PresentationPolicy.choose(PresentationMode.NOTIFICATION, overlayGranted = true))
        assertEquals(DeliverVia.NOTIFICATION, PresentationPolicy.choose(PresentationMode.NOTIFICATION, overlayGranted = false))
    }

    @Test
    fun overlayStatusReportsTheRealStateIncludingRevocationAfterSetup() {
        assertEquals(OverlayStatus.ACTIVE, PresentationPolicy.overlayStatus(PresentationMode.OVERLAY, true))
        assertEquals(OverlayStatus.AVAILABLE, PresentationPolicy.overlayStatus(PresentationMode.NOTIFICATION, true))
        assertEquals(OverlayStatus.NOT_GRANTED, PresentationPolicy.overlayStatus(PresentationMode.NOTIFICATION, false))
        assertEquals(OverlayStatus.REVOKED_USING_NOTIFICATIONS, PresentationPolicy.overlayStatus(PresentationMode.OVERLAY, false))
    }
}
