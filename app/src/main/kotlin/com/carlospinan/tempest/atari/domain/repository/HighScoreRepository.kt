package com.carlospinan.tempest.atari.domain.repository

import kotlinx.coroutines.flow.Flow

/** DataStore-backed persistence for high score + SkillStep continue-level (spec.md §15). Pure
 * Kotlin interface -- domain/ stays free of android.* imports; the impl lives in data/. */
interface HighScoreRepository {
    val highScore: Flow<Int>
    val highScoreInitials: Flow<String>
    val lastSkillStepLevel: Flow<Int>

    /** Overwrites unconditionally -- callers (the reducer, via GameEffect.SaveHighScore) are
     * responsible for only triggering this when the score actually IS a new high score. */
    suspend fun submitHighScore(score: Int, initials: String)

    suspend fun saveLastSkillStepLevel(level: Int)
}
