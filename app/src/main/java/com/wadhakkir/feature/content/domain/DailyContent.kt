package com.wadhakkir.feature.content.domain

import com.wadhakkir.feature.content.data.AkhirahReflection
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.ContentCatalog

/**
 * Picks the ayah and reflection for a given local day. Pure and deterministic: the same
 * day always yields the same items (so Today is stable through the day), and consecutive
 * days step through the lists. The ayah and reflection advance at different rates so their
 * pairing varies. JVM-tested.
 */
object DailyContent {

    fun ayahFor(epochDay: Long, catalog: List<Ayah> = ContentCatalog.ayat): Ayah {
        require(catalog.isNotEmpty())
        return catalog[Math.floorMod(epochDay, catalog.size.toLong()).toInt()]
    }

    fun reflectionFor(epochDay: Long, catalog: List<AkhirahReflection> = ContentCatalog.reflections): AkhirahReflection {
        require(catalog.isNotEmpty())
        return catalog[Math.floorMod(epochDay, catalog.size.toLong()).toInt()]
    }
}
