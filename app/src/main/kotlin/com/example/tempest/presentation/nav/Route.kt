package com.example.tempest.presentation.nav

import kotlinx.serialization.Serializable

/**
 * Minimal graph — three real destinations, not one per transient game state. Paused / Warping /
 * GameOver / initials-entry are GameState.status overlays inside Route.Game, not routes of their
 * own (spec.md §8.1) — modeling them as destinations would mean passing the whole GameState
 * through navigation arguments, which is exactly the "complex objects through navigation"
 * anti-pattern this route model avoids.
 */
sealed interface Route {
    @Serializable
    data object Splash : Route

    @Serializable
    data object Menu : Route

    /** startLevel is the only argument passed through navigation — an identifier, not an object. */
    @Serializable
    data class Game(val startLevel: Int) : Route
}
