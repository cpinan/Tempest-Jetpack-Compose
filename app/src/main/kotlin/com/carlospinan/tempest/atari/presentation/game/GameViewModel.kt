package com.carlospinan.tempest.atari.presentation.game

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.carlospinan.tempest.atari.data.audio.SoundEngine
import com.carlospinan.tempest.atari.data.datastore.HighScoreDataStoreImpl
import com.carlospinan.tempest.atari.domain.engine.GameReducer
import com.carlospinan.tempest.atari.domain.repository.HighScoreRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class GameViewModel(
    val highScoreRepository: HighScoreRepository,
    val soundEngine: SoundEngine,
) : ViewModel() {
    private val _state = MutableStateFlow(GameState())
    val state: StateFlow<GameState> = _state

    private val _effects = Channel<GameEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    fun onIntent(intent: GameIntent) {
        val (nextState, effects) = GameReducer.reduce(_state.value, intent)
        _state.value = nextState
        effects.forEach { effect ->
            viewModelScope.launch { _effects.send(effect) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }

    companion object {
        /** Manual constructor injection (spec.md §6 -- no Hilt). Constructs the DataStore-backed
         * repository from an Application context so the ViewModel itself never holds a short-lived
         * Activity reference. */
        fun factory(context: Context) = viewModelFactory {
            initializer {
                GameViewModel(
                    HighScoreDataStoreImpl(context.applicationContext),
                    SoundEngine(),
                )
            }
        }
    }
}
