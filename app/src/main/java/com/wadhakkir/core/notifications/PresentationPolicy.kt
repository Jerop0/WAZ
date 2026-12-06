package com.wadhakkir.core.notifications

/** How the user wants reminders presented. */
enum class PresentationMode { NOTIFICATION, OVERLAY }

/** Where one reminder is actually delivered. */
enum class DeliverVia { OVERLAY, NOTIFICATION }

/**
 * Pure decision: floating card only when the user chose it AND the special access is currently
 * granted; otherwise the ordinary notification. A reminder is delivered through exactly one of them,
 * and a failed overlay (see [fallbackAfterOverlayFailure]) falls back to the notification.
 */
object PresentationPolicy {

    fun choose(preferred: PresentationMode, overlayGranted: Boolean): DeliverVia =
        if (preferred == PresentationMode.OVERLAY && overlayGranted) DeliverVia.OVERLAY else DeliverVia.NOTIFICATION

    /** The overlay could not be shown (permission revoked meanwhile, window refused): never lose the reminder. */
    fun fallbackAfterOverlayFailure(): DeliverVia = DeliverVia.NOTIFICATION

    /** What the settings screen should say about the overlay row. */
    fun overlayStatus(preferred: PresentationMode, overlayGranted: Boolean): OverlayStatus = when {
        overlayGranted && preferred == PresentationMode.OVERLAY -> OverlayStatus.ACTIVE
        overlayGranted -> OverlayStatus.AVAILABLE
        preferred == PresentationMode.OVERLAY -> OverlayStatus.REVOKED_USING_NOTIFICATIONS
        else -> OverlayStatus.NOT_GRANTED
    }
}

enum class OverlayStatus { ACTIVE, AVAILABLE, NOT_GRANTED, REVOKED_USING_NOTIFICATIONS }
