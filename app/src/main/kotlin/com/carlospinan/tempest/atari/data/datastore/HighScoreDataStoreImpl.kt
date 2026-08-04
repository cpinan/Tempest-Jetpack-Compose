package com.carlospinan.tempest.atari.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.carlospinan.tempest.atari.domain.repository.HighScoreRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tempest_prefs")

private val HIGH_SCORE_KEY = intPreferencesKey("high_score")
private val HIGH_SCORE_INITIALS_KEY = stringPreferencesKey("high_score_initials")
private val LAST_SKILLSTEP_LEVEL_KEY = intPreferencesKey("last_skillstep_level")

class HighScoreDataStoreImpl(private val context: Context) : HighScoreRepository {
    override val highScore: Flow<Int> =
        context.dataStore.data.map { it[HIGH_SCORE_KEY] ?: 0 }

    override val highScoreInitials: Flow<String> =
        context.dataStore.data.map { it[HIGH_SCORE_INITIALS_KEY] ?: "" }

    override val lastSkillStepLevel: Flow<Int> =
        context.dataStore.data.map { it[LAST_SKILLSTEP_LEVEL_KEY] ?: 1 }

    override suspend fun submitHighScore(score: Int, initials: String) {
        context.dataStore.edit { prefs ->
            prefs[HIGH_SCORE_KEY] = score
            prefs[HIGH_SCORE_INITIALS_KEY] = initials
        }
    }

    override suspend fun saveLastSkillStepLevel(level: Int) {
        context.dataStore.edit { prefs -> prefs[LAST_SKILLSTEP_LEVEL_KEY] = level }
    }
}
