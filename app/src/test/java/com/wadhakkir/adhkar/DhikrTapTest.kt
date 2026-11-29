package com.wadhakkir.adhkar

import com.wadhakkir.feature.adhkar.domain.DhikrTapConfig
import com.wadhakkir.feature.adhkar.domain.DhikrTapMode
import com.wadhakkir.feature.adhkar.domain.DhikrTapSession
import com.wadhakkir.feature.adhkar.domain.OrbSpawn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DhikrTapTest {

    // --- Session ---------------------------------------------------------------------------

    @Test
    fun free_never_completes_counts_each_tap() {
        var s = DhikrTapSession(mode = DhikrTapMode.Free)
        repeat(50) { i ->
            val (next, done) = s.onTap(tapId = i.toLong())
            assertFalse("free must never complete", done)
            s = next
        }
        assertEquals(50, s.count)
        assertFalse(s.isComplete)
    }

    @Test
    fun target_completes_exactly_on_target_tap() {
        var s = DhikrTapSession(mode = DhikrTapMode.Target(5))
        val completions = mutableListOf<Int>()
        for (i in 1..7) {
            val (next, done) = s.onTap(tapId = i.toLong())
            if (done) completions += i
            s = next
        }
        // Exactly one "just completed" event, on tap #5; taps 6/7 are no-ops (already complete).
        assertEquals(listOf(5), completions)
        assertEquals(5, s.count)
        assertTrue(s.isComplete)
    }

    @Test
    fun duplicate_tapId_is_ignored() {
        var s = DhikrTapSession(mode = DhikrTapMode.Free)
        val (a, _) = s.onTap(tapId = 42L); s = a
        val (b, _) = s.onTap(tapId = 42L); s = b // same id → no-op
        val (c, _) = s.onTap(tapId = 43L); s = c
        assertEquals(2, s.count)
    }

    @Test
    fun paused_tap_is_ignored() {
        val s = DhikrTapSession(mode = DhikrTapMode.Free).paused(true)
        val (next, done) = s.onTap(tapId = 1L)
        assertEquals(0, next.count)
        assertFalse(done)
    }

    // --- OrbSpawn --------------------------------------------------------------------------

    @Test
    fun spawn_respects_safe_area_bounds() {
        val cfg = DhikrTapConfig(orbRadius = 40f, safeMargin = 10f)
        val inset = 50f
        repeat(200) { seed ->
            val p = OrbSpawn.next(500f, 800f, previous = null, config = cfg, random = Random(seed.toLong()))
            assertTrue("x=${p.x} must be inside [$inset, ${500 - inset}]", p.x in inset..(500f - inset))
            assertTrue("y=${p.y} must be inside [$inset, ${800 - inset}]", p.y in inset..(800f - inset))
            assertTrue(OrbSpawn.inSafeArea(p, 500f, 800f, cfg))
        }
    }

    @Test
    fun spawn_moves_far_from_previous_when_room_allows() {
        val cfg = DhikrTapConfig(orbRadius = 20f, safeMargin = 8f, minMoveDistance = 100f)
        val previous = OrbSpawn.Position(100f, 100f)
        val next = OrbSpawn.next(500f, 800f, previous = previous, config = cfg, random = Random(1234L))
        assertTrue(
            "distance ${OrbSpawn.distance(previous, next)} should be >= ${cfg.minMoveDistance}",
            OrbSpawn.distance(previous, next) >= cfg.minMoveDistance,
        )
        assertNotEquals(previous, next)
    }

    @Test
    fun spawn_falls_back_gracefully_when_area_is_tight() {
        val cfg = DhikrTapConfig(orbRadius = 48f, safeMargin = 8f, minMoveDistance = 500f)
        // A tiny play area where no two points can be 500 apart — must still return a
        // valid in-safe-area position rather than loop forever.
        val previous = OrbSpawn.Position(56f, 56f)
        val next = OrbSpawn.next(120f, 120f, previous = previous, config = cfg, random = Random(99L))
        assertTrue(OrbSpawn.inSafeArea(next, 120f, 120f, cfg))
    }
}
