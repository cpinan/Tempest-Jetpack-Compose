package com.carlospinan.tempest.atari.data.audio

import android.media.AudioManager
import android.media.ToneGenerator
import com.carlospinan.tempest.atari.presentation.game.SoundId

/**
 * Synthesizes short tones via ToneGenerator instead of loading audio assets -- this project has no
 * sourced/generated SFX files yet (spec.md §14 calls for real sound design, which needs actual
 * audio assets this environment doesn't have), so each SoundId maps to a distinct built-in tone as
 * genuinely-functioning placeholder feedback rather than a silent no-op. Swap for a SoundPool +
 * res/raw implementation once real assets exist -- every GameEffect.PlaySound call site stays
 * identical either way, only this class's internals change.
 *
 * ToneGenerator can only play one tone at a time per instance (a new tone cuts off whatever's
 * currently playing) -- acceptable here, most of these are short and rapid-fire events (e.g. Fire)
 * naturally read as a machine-gun stutter rather than an overlap bug.
 */
class SoundEngine {
    private val toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 80)

    fun play(id: SoundId) {
        val (tone, durationMs) = toneFor(id)
        toneGenerator.startTone(tone, durationMs)
    }

    private fun toneFor(id: SoundId): Pair<Int, Int> = when (id) {
        SoundId.Fire -> ToneGenerator.TONE_PROP_BEEP to 30
        SoundId.EnemyDestroyedFlipper -> ToneGenerator.TONE_DTMF_1 to 80
        SoundId.EnemyDestroyedSpiker -> ToneGenerator.TONE_DTMF_2 to 80
        SoundId.EnemyDestroyedFuseball -> ToneGenerator.TONE_DTMF_3 to 80
        SoundId.EnemyDestroyedPulsar -> ToneGenerator.TONE_DTMF_4 to 80
        SoundId.EnemyDestroyedTanker -> ToneGenerator.TONE_DTMF_5 to 80
        SoundId.SpikeHit -> ToneGenerator.TONE_PROP_ACK to 40
        SoundId.Warp -> ToneGenerator.TONE_DTMF_6 to 200
        SoundId.SuperzapperFull -> ToneGenerator.TONE_DTMF_7 to 250
        SoundId.SuperzapperRandom -> ToneGenerator.TONE_DTMF_8 to 150
        SoundId.PulsarCharge -> ToneGenerator.TONE_SUP_RINGTONE to 100
        SoundId.FuseballJump -> ToneGenerator.TONE_PROP_BEEP2 to 20
        SoundId.LevelClear -> ToneGenerator.TONE_DTMF_9 to 300
        SoundId.GameOver -> ToneGenerator.TONE_SUP_ERROR to 400
        SoundId.PlayerCapture -> ToneGenerator.TONE_PROP_NACK to 200
    }

    /** Releases the underlying native ToneGenerator. Call from the owning ViewModel's onCleared(). */
    fun release() {
        toneGenerator.release()
    }
}
