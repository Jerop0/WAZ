package com.wadhakkir.feature.prayer.data

import android.content.Context
import kotlinx.coroutines.flow.first

/**
 * Keeps an automatic place right without asking the user anything: when the app is opened, at most every
 * [EVERY_MS], the approximate position is read again and the prayer times follow it. It does nothing for a city
 * chosen by hand, without the permission, or while the phone's location is off, and never runs in the background.
 */
class AutoPlace(context: Context, private val prefs: PrayerLocationPrefs, private val cities: CityRepository) {
    private val appContext = context.applicationContext

    /** True when the saved place changed, so the caller recalculates the alarms. */
    suspend fun refreshIfDue(nowMs: Long): Boolean {
        val saved = prefs.location.first()
        val lat = saved.lat ?: return false
        val lon = saved.lon ?: return false
        if (!saved.fromDevice || nowMs - prefs.deviceFixAtMs() in 0 until EVERY_MS) return false
        if (!DeviceLocation.allowed(appContext) || !DeviceLocation.isOn(appContext)) return false
        val fix = DeviceLocation.read(appContext) ?: return false
        val all = cities.all()
        val place = Cities.fromFix(all, fix.lat, fix.lon)
        prefs.setCity(place, fromDevice = true, method = Cities.methodFor(all, place), atMs = nowMs)
        return Cities.distanceKm(lat, lon, place.lat, place.lon) >= MOVED_KM
    }

    private companion object {
        const val EVERY_MS = 6 * 60 * 60_000L
        /** Less than this changes a prayer by a few seconds. */
        const val MOVED_KM = 3.0
    }
}
