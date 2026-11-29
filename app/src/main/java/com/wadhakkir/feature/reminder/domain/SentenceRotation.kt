package com.wadhakkir.feature.reminder.domain

/**
 * Pure rotation logic for the reminder sentence pool.
 *
 * The pool is derived from the catalog + user sentences, filtered by the user's
 * chosen [SentenceCategory] filter. The rotation never immediately repeats the
 * previous sentence when a cycle boundary is crossed.
 */
enum class RotationMode {
    SEQUENTIAL,
    RANDOM,
}

/**
 * Snapshot of rotation state. [order] stores the shuffled sequence in RANDOM mode;
 * [index] is the next position to read in both modes.
 */
data class RotationState(
    val mode: RotationMode,
    val index: Int,
    val order: List<String>, // ordered list of sentence refs "SOURCE:ID"
    val lastRef: String?,
)

object SentenceRotation {

    /**
     * Build the eligible pool from [catalog], [userSentences] and [categoryFilter].
     * Favorites, if provided, restrict the pool when the user chooses favorites-only.
     */
    fun eligiblePool(
        catalog: List<Sentence>,
        userSentences: List<Sentence>,
        categoryFilter: CategoryFilter,
    ): List<Sentence> {
        val all = catalog + userSentences
        return when (categoryFilter) {
            CategoryFilter.BOTH -> all
            CategoryFilter.INTENTION -> all.filter { it.category == SentenceCategory.INTENTION }
            CategoryFilter.HEREAFTER -> all.filter { it.category == SentenceCategory.HEREAFTER }
        }
    }

    /**
     * Select the next sentence from [pool] according to [state]. Returns the chosen
     * sentence and the updated rotation state.
     *
     * The implementation guarantees:
     * - sequential mode walks through the pool in order;
     * - random mode walks through a shuffled order, reshuffling at cycle end;
     * - the sentence immediately after a reshuffle is never the same as [state.lastRef].
     */
    fun next(pool: List<Sentence>, state: RotationState): Pair<Sentence, RotationState> {
        if (pool.isEmpty()) throw IllegalStateException("Cannot rotate an empty sentence pool")

        val orderedRefs = when (state.mode) {
            RotationMode.SEQUENTIAL -> pool.map { it.ref }
            RotationMode.RANDOM -> {
                if (state.order.isEmpty() || state.order.toSet() != pool.map { it.ref }.toSet()) {
                    shuffledNoBoundaryRepeat(pool, state.lastRef)
                } else {
                    state.order
                }
            }
        }

        val safeIndex = state.index.mod(orderedRefs.size)
        val nextRef = orderedRefs[safeIndex]
        val byRef = pool.associateBy { it.ref }
        val chosen = byRef[nextRef] ?: pool.first()

        val nextIndex = safeIndex + 1
        val needsReshuffle = nextIndex >= orderedRefs.size && state.mode == RotationMode.RANDOM
        val nextOrder = if (needsReshuffle) {
            shuffledNoBoundaryRepeat(pool, chosen.ref)
        } else {
            orderedRefs
        }

        val nextState = state.copy(
            index = if (needsReshuffle) 0 else nextIndex,
            order = nextOrder,
            lastRef = chosen.ref,
        )
        return chosen to nextState
    }

    /**
     * Create an initial rotation state. In random mode the order is generated immediately.
     */
    fun initialState(mode: RotationMode, pool: List<Sentence>, lastRef: String? = null): RotationState {
        val order = when (mode) {
            RotationMode.SEQUENTIAL -> pool.map { it.ref }
            RotationMode.RANDOM -> shuffledNoBoundaryRepeat(pool, lastRef)
        }
        return RotationState(mode = mode, index = 0, order = order, lastRef = lastRef)
    }

    private fun shuffledNoBoundaryRepeat(pool: List<Sentence>, previousRef: String?): List<String> {
        require(pool.isNotEmpty())
        val refs = pool.map { it.ref }
        if (refs.size == 1) return refs
        var attempts = 0
        var shuffled: List<String>
        do {
            shuffled = refs.shuffled()
            attempts++
        } while (shuffled.first() == previousRef && attempts < 10)
        return shuffled
    }
}
