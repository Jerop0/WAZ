package com.wadhakkir.feature.adhkar.domain

import kotlin.math.hypot
import kotlin.random.Random

/**
 * Pure game-rule logic for Dhikr Tap. No Android, no Compose, no persistence. The
 * platform layer feeds in a monotonic tap id and reads back the new session + whether
 * the target was just reached; the repository (on the Android side) persists the
 * increment via the existing dhikr counter.
 *
 * Deliberate rules:
 *  - Exactly one orb at a time (the ViewModel enforces spawning only after a successful tap).
 *  - Timing is an INTERNAL config (`DhikrTapConfig.spawnDelayMs = 100`), not exposed to the
 *    user — the brief forbids a speed selector.
 *  - Rapid-tap guard: a second tap with the same monotonic [tapId] is ignored (one tap, one
 *    increment, regardless of recomposition races).
 *  - Free mode never completes; Target mode completes exactly when `count == target`.
 */

data class DhikrTapConfig(
    /** Delay between a successful tap and the next orb spawn (initial technical setting). */
    val spawnDelayMs: Long = 100L,
    /** Visible orb radius, in play-area units (dp at the UI layer). */
    val orbRadius: Float = 48f,
    /** Safe margin from the play-area edges so the orb never clips. */
    val safeMargin: Float = 8f,
    /** Minimum distance between successive orb positions so the player must look. */
    val minMoveDistance: Float = 80f,
)

sealed interface DhikrTapMode {
    data object Free : DhikrTapMode
    data class Target(val target: Int) : DhikrTapMode {
        init { require(target > 0) { "target must be positive" } }
    }
}

/**
 * A tap-game session's rolling state. `lastTapId` is the id of the most recent accepted
 * tap, used to make repeated submissions of the same tap idempotent.
 */
data class DhikrTapSession(
    val mode: DhikrTapMode,
    val count: Int = 0,
    val paused: Boolean = false,
    val lastTapId: Long = Long.MIN_VALUE,
) {
    val target: Int? get() = (mode as? DhikrTapMode.Target)?.target
    val isComplete: Boolean get() = target?.let { count >= it } ?: false

    /**
     * Record a tap. If [tapId] equals [lastTapId], returns the current session unchanged
     * (duplicate-tap guard). Returns (nextSession, justCompleted?) where justCompleted is
     * true iff Target mode crossed the target on exactly this tap.
     */
    fun onTap(tapId: Long): Pair<DhikrTapSession, Boolean> {
        if (paused || isComplete) return this to false
        if (tapId == lastTapId) return this to false
        val next = copy(count = count + 1, lastTapId = tapId)
        val justCompleted = target?.let { count < it && next.count >= it } ?: false
        return next to justCompleted
    }

    fun paused(paused: Boolean): DhikrTapSession = copy(paused = paused)
}

/**
 * Picks a random orb position inside a play area with a safe margin, ensuring the new
 * position differs from the previous one by at least `config.minMoveDistance` when space
 * allows. The random source is injected so tests are deterministic.
 */
object OrbSpawn {

    data class Position(val x: Float, val y: Float)

    fun next(
        areaWidth: Float,
        areaHeight: Float,
        previous: Position?,
        config: DhikrTapConfig = DhikrTapConfig(),
        random: Random = Random.Default,
    ): Position {
        val inset = config.orbRadius + config.safeMargin
        // Collapse to a single safe point if the play area is smaller than the inset allows.
        val minX = inset
        val maxX = (areaWidth - inset).coerceAtLeast(inset)
        val minY = inset
        val maxY = (areaHeight - inset).coerceAtLeast(inset)

        // Up to a few tries to find a position far enough from the previous orb; fall back
        // to the last candidate so we never block spawning.
        var candidate = sample(minX, maxX, minY, maxY, random)
        if (previous != null) {
            repeat(6) {
                if (distance(candidate, previous) >= config.minMoveDistance) return candidate
                candidate = sample(minX, maxX, minY, maxY, random)
            }
        }
        return candidate
    }

    private fun sample(minX: Float, maxX: Float, minY: Float, maxY: Float, r: Random): Position {
        val x = if (maxX > minX) minX + r.nextFloat() * (maxX - minX) else minX
        val y = if (maxY > minY) minY + r.nextFloat() * (maxY - minY) else minY
        return Position(x, y)
    }

    fun distance(a: Position, b: Position): Float = hypot(a.x - b.x, a.y - b.y)

    /** True iff `p` lies within the safe area for the given play-area size and config. */
    fun inSafeArea(p: Position, areaWidth: Float, areaHeight: Float, config: DhikrTapConfig = DhikrTapConfig()): Boolean {
        val inset = config.orbRadius + config.safeMargin
        return p.x in inset..(areaWidth - inset).coerceAtLeast(inset) &&
            p.y in inset..(areaHeight - inset).coerceAtLeast(inset)
    }
}
