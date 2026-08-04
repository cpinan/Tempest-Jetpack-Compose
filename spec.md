# Tempest Clone — Technical Specification

**Project:** personal practice project — Tempest (1981) mechanics, reimplemented for Android.
**Stack:** Kotlin, Jetpack Compose (Canvas rendering), Compose Navigation, MVVM + MVI, Coroutines/Flow.
**Status:** v0.2 draft — revised against [Wikipedia: Tempest (video game)](https://en.wikipedia.org/wiki/Tempest_(video_game)) for mechanical accuracy.

> **Naming note:** "Tempest" is an Atari trademark. Fine for a private learning project. If you
> ever publish it, rename it and move away from Atari's claw/vector-yellow trade dress first —
> not a blocker for building it.

---

## 1. Goals

- Learn/practice: Compose custom rendering, gesture input, coroutine-driven game loops, Compose
  Navigation, and a clean **MVVM + MVI** architecture applied to a real-time game.
- Recreate the *full* Tempest ruleset accurately (enemy roster, level topology, superzapper rule,
  SkillStep, spikes, warp transition) — not a simplified guess at it.
- Ship something playable end-to-end: attract/menu → SkillStep level pick → play → warp between
  levels → death → high score entry → menu.

### Non-goals (v1)
- Byte-exact ROM behavior (exact AI timing constants, exact original point values — not published
  in the source material used for this spec, so treated as tunable design data, §14).
- Multiplayer, backend/leaderboards, IAP, ads, iOS/KMP.
- Physical spinner/controller hardware (touch drag emulates it; controller mapping is stretch).

---

## 2. Reference mechanics (verified)

| Element | Behavior | Source detail |
|---|---|---|
| **Blaster (player)** | Claw-shaped ship at the near end of the field, moves lane-to-lane via rotary knob (drag, in our case), rapid-fires down the current lane. | |
| **Web / field** | 16 unique level shapes: geometric polygons, a flat open line, and an infinity-symbol shape. Some are **closed tubes** (wrap around), others have **definite left/right endpoints** (no wraparound). | Wikipedia |
| **Level cycle** | After level 16, shapes repeat with different colors and higher difficulty. | Wikipedia |
| **Superzapper** | **Once per level**: destroys all enemies currently on the field. **A second use in the same level** destroys **one random enemy** instead. Recharges fully at the start of every level (i.e. up to 2 charges/level, not 1 ever). | Wikipedia — corrects earlier draft's "1 per level, resets every 4 levels" guess |
| **Spikes** | After the early levels, **every lane** grows a short line of spikes at the far (center) end. Player must avoid or shoot them down; running into one during a lane transition destroys the ship and the warp must be retried. | Wikipedia |
| **Spiker enemy** | A spiral enemy that moves up/down a lane, actively laying spike segments as it goes (distinct from the passive per-level spikes above — Spikers add *more* spike in their lane). | Wikipedia |
| **Level transition ("warp")** | When all enemies on the field are destroyed, the player travels down the field into the space beyond it to reach the next level. | Wikipedia |
| **SkillStep** | Atari's term for **starting-level selection** on the menu — lets a skilled player begin further in, or continue near where a previous game ended. One of the first arcade games to do this. | Wikipedia |
| **Lives & extra lives** | Ship destroyed or captured by a Flipper → lose a life. Game over at 0 lives. Extra lives awarded at score thresholds, **capped at 6 held at once**. | Wikipedia |
| **High score** | Original arcade convention: 3-letter initials entry on a new high score. We replicate this for the Atari feel even though it's a single-device local score. | design choice, not sourced |

---

## 3. Enemy roster (full — all five types)

| Enemy | Shape/look | Behavior | Threat |
|---|---|---|---|
| **Flipper** | Pair of linked chevrons | Climbs a lane; near the rim, "attempts to catch the blaster" — flips toward the player's lane and, if it reaches the player, **drags the ship to the far end** (captures it) costing a life. | The baseline, always-present threat. |
| **Tanker** | Rhomboid | Slowly advances up one lane. **On destruction or on reaching the rim, splits into two Flippers.** Later/harder variants split into **two Fuseballs** or **two Pulsars** instead. | Not dangerous itself at range — dangerous for what it releases. |
| **Spiker** | Spiral | Moves up *and down* its lane, laying spike segments as it travels (spikes can be worn down by shooting). | Doesn't attack directly; the spike trail it leaves is the hazard, and it can retreat to safety, making it a nuisance to fully clear. |
| **Fuseball** | White sphere with tendrils | Jumps forward/back **unpredictably along the rim edges between lanes** — not a steady climb. **Destroys the player on contact** and is unsafe to be near even off your exact lane. | High, erratic — hard to predict/dodge. |
| **Pulsar** | Wavy line, fixed in one lane | Periodically **electrifies its lane**; if the player is in that lane when it pulses, instant death. Telegraphed by a flash/charge state before the pulse. | Timing-based — punishes camping a lane. |

```kotlin
sealed interface Enemy {
    val id: Long
    val lane: Int
    val depth: Float               // 0f = center (spawn), 1f = rim (danger)

    data class Flipper(
        override val id: Long, override val lane: Int, override val depth: Float,
        val flipCooldown: Float,
    ) : Enemy

    data class Tanker(
        override val id: Long, override val lane: Int, override val depth: Float,
        val cargo: TankerCargo,     // what it splits into
    ) : Enemy

    data class Spiker(
        override val id: Long, override val lane: Int, override val depth: Float,
        val direction: Int,        // +1 climbing, -1 retreating
    ) : Enemy

    data class Fuseball(
        override val id: Long, override val lane: Int, override val depth: Float,
        val jumpCooldown: Float,
    ) : Enemy

    data class Pulsar(
        override val id: Long, override val lane: Int, override val depth: Float,
        val pulseState: PulsarPulseState,   // Idle, Charging, Discharging
        val pulseTimer: Float,
    ) : Enemy
}

enum class TankerCargo { FLIPPERS, FUSEBALLS, PULSARS }
enum class PulsarPulseState { Idle, Charging, Discharging }
```

**Difficulty scaling:** Tanker `cargo` starts as `FLIPPERS` on early levels and is weighted toward
`FUSEBALLS`/`PULSARS` as `level` increases — this is the primary difficulty knob alongside spawn
rate, matching the "same shapes, harder" repeat-cycle behavior at level 17+.

---

## 4. Level shapes & topology

- **16 unique webs.** Each is a `WebShape`: an ordered list of rim vertices plus `closed: Boolean`.
  - `closed = true` → last lane wraps to lane 0 (tube/polygon shapes: circle, square, cross, star…).
  - `closed = false` → two "end" lanes with only one neighbor each — no wraparound (flat line,
    open horseshoe, the infinity-symbol shape's crossing point handled as a normal vertex).
- **v1 build order** (content task, not architecture — see `LevelFactory` in §9.2): start with 1
  closed shape (circle) to prove the loop, then add representative shapes covering both
  topologies before calling level-shape work "done": at minimum one more closed polygon, and one
  genuinely open shape, since open-web lane-boundary logic is easy to get wrong and won't be
  exercised at all until an open shape exists (flagged as a risk in the dev plan).
- **Repeat cycle:** level `n` uses `webShapes[(n - 1) % 16]`; every full pass through 16 bumps a
  `colorPalette` index and a `difficultyTier` used by the spawner/Tanker-cargo weighting. Full
  16-shape art content is a stretch-goal checklist item (§16), not a v1 blocker — the engine
  should support it from day one via the modulo above even while only 2–3 shapes exist.
- **Stretch, faithful-to-source extras:** levels 65–80 rendered "invisible" (black wireframe, only
  player/enemies/spikes visible); beyond level 99 the shape is picked randomly each level instead
  of following the fixed sequence. Both are pure content/config additions once the modulo-cycle
  scaffolding above exists.

---

## 5. Scope

### v1 — playable core
- Splash/Menu/Game navigation shell (§8), Atari-style vector UI (not Material defaults).
- 2–3 web shapes (≥1 closed, ≥1 open) to exercise both topologies.
- Player movement, continuous fire, Flipper enemy, per-lane spikes (passive, not yet Spiker-laid),
  warp transition between levels, lives, game over, 3-letter high-score entry, local persistence.
- Superzapper with the correct 2-charge rule (§2).
- SkillStep starting-level picker on the menu.

### v1.5 — full roster & content
- Tanker (with Flipper/Fuseball/Pulsar cargo variants), Spiker (active spike-laying).
- Fuseball, Pulsar.
- Remaining web shapes toward the full 16, difficulty-tier scaling on the repeat cycle.
- Sound effects + haptics.

### Stretch
- Invisible levels 65–80, random shapes beyond level 99.
- Full tunnel-flight warp *animation* (v1/v1.5 can use a simple wipe/zoom transition for "warp" —
  the *mechanic* of warping between levels is in scope from v1, per §2/§9; the elaborate flythrough
  *visual* is a polish item).
- Attract-mode idle demo loop on the menu.
- External controller input.
- Hilt DI, OpenGL ES rendering path (see §7.1 for why this is deferred, not default).

---

## 6. Tech stack

| Concern | Choice | Notes |
|---|---|---|
| Language | Kotlin | |
| UI | Jetpack Compose (`Canvas` for game rendering, standard Compose for menu/HUD) | See §7.1 for the Canvas-vs-OpenGL ES decision |
| Navigation | Compose Navigation (`NavHost`/`NavController`) | See §8 |
| Architecture | MVVM + MVI (unidirectional) | See §9 |
| Async | Coroutines + `StateFlow`/`SharedFlow`, game loop via `withFrameNanos` | |
| Persistence | Jetpack DataStore (Preferences) | High score, initials, last SkillStep level |
| Audio | `SoundPool` wrapped in a repository | |
| DI | Manual constructor injection (Hilt = stretch) | |
| Min SDK | 26 | The `DrawScope`-layered glow technique (§6.1) works down to this with no extra dependency |
| Testing | JUnit (reducer/domain — pure Kotlin), Compose UI test (screens, sparingly) | |

### 6.1 Rendering: Compose Canvas vs OpenGL ES — decision

| | Compose `Canvas` | OpenGL ES (`GLSurfaceView` via `AndroidView`) |
|---|---|---|
| Fits MVVM+MVI/Compose learning goal | Yes — stays inside the Compose mental model, `GameState` drives drawing directly | No — separate rendering pipeline, `GameState` has to be marshalled across an interop boundary every frame |
| Complexity for this scene | Low — a few dozen to low-hundreds of lines/frame, no textures, no 3D | High — shader setup, GL thread lifecycle, EGL context management, all for content Canvas already handles fine |
| Glow/bloom quality | Good enough via layered `DrawScope` strokes (all API levels, see below) or `RenderEffect` (API 31+) | Better (real shader bloom), but the gap is minor at this vertex count |
| Testability | Reducer stays pure Kotlin either way — rendering choice doesn't affect this | Same |
| Performance ceiling | High relative to what this game needs (Tempest's original hardware drew this at 60fps on 1981 vector CRT hardware) | Higher, but headroom that isn't needed here |

**Decision: Compose `Canvas` for the whole project, including the stretch-goal invisible/random
levels.** OpenGL ES would add a real architecture seam (a non-Compose rendering island) for a
performance ceiling this game never approaches. Revisit only if profiling on a real device shows
Canvas redraw is the bottleneck at max enemy/spike count — treat that as a stretch-goal
experiment (§16), not a default assumption.

**Glow implementation (corrected during Phase 2):** the originally-planned `BlurMaskFilter` /
`Paint().asFrameworkPaint()` bridge does not resolve against this project's Compose BOM
(2024.10.01) — `asFrameworkPaint` is an unresolved reference at that import path. The actual glow
technique, used in `VectorButton` and every glow effect since, is pure `DrawScope`: draw the same
shape 2–4 times with increasing `Stroke` width and decreasing color alpha (`drawRoundRect`,
`drawLine`, etc., all directly in a `Modifier.drawBehind` or `Canvas` block — no framework-Paint
interop, no extra imports). This works identically on every API level back to minSdk 26 and is
what Phase 3's tube renderer and every later phase's glow should use.

---

## 7. Architecture: MVVM + MVI

*(unchanged from v0.1 in substance — repeated here for completeness, extended in §8 for
navigation's relationship to the game's MVI loop)*

```
User input / frame tick
        │
        ▼
     Intent  ───────────────► GameViewModel.onIntent(intent)
                                    │
                                    ▼
                         reduce(currentState, intent)   ← pure function
                                    │
                        ┌───────────┴────────────┐
                        ▼                         ▼
                   new GameState            List<GameEffect>
                        │                         │
                        ▼                         ▼
              StateFlow<GameState>        SharedFlow<GameEffect>
                        │                         │
                        ▼                         ▼
              GameScreen recomposes      one-shot: play sound, vibrate,
              (Canvas redraw, HUD)        request nav-out-of-Game (see §8)
```

### 7.1 Contract (`GameContract.kt`)

```kotlin
sealed interface GameIntent {
    data class Drag(val deltaAngleDeg: Float) : GameIntent
    data object FireDown : GameIntent
    data object FireUp : GameIntent
    data object ZapperPressed : GameIntent          // reducer applies the 2-charge rule (§2)
    data object PauseToggle : GameIntent
    data class StartGame(val startLevel: Int) : GameIntent   // startLevel from SkillStep, §8
    data class Tick(val frameTimeNanos: Long) : GameIntent
    data class SubmitInitials(val initials: String) : GameIntent  // high score entry
}

data class GameState(
    val status: GameStatus = GameStatus.Playing,
    val web: WebShape = WebShape.EMPTY,
    val level: Int = 1,
    val colorPaletteIndex: Int = 0,      // level / 16, drives repeat-cycle recoloring (§4)
    val playerLane: Int = 0,
    val playerLaneOffset: Float = 0f,
    val isFiring: Boolean = false,
    val enemies: List<Enemy> = emptyList(),
    val projectiles: List<Projectile> = emptyList(),
    val spikes: Map<Int, Float> = emptyMap(),   // laneIndex -> length 0..1, ALL lanes eventually
    val score: Int = 0,
    val lives: Int = 3,
    val zapperCharges: Int = 1,          // 0, 1, or 2 — see §2
    val isNewHighScore: Boolean = false,
)

enum class GameStatus { Playing, Paused, Warping, GameOver }

sealed interface GameEffect {
    data class PlaySound(val id: SoundId) : GameEffect
    data class Vibrate(val pattern: HapticPattern) : GameEffect
    data object ZapperFiredAll : GameEffect
    data object ZapperFiredRandom : GameEffect
    data object RequestExitToMenu : GameEffect   // consumed by the nav host, §8.2
}
```

Note `GameStatus` no longer has `Menu`/`LevelClear` — those are now **navigation** and
**transient-status** concerns respectively (`Warping` is a `GameState.status` value the Game
screen renders as an overlay/animation, not a nav destination — see §8 for why).

### 7.2 Layers

```
presentation/   — Compose screens, ViewModels, navigation host, input handling, rendering
domain/         — pure Kotlin: GameState, GameReducer, CollisionResolver, EnemyAi, LevelFactory
data/           — DataStore repo (high score, initials, SkillStep continue-level), SoundPool wrapper
```

---

## 8. Navigation & screens

### 8.1 Route model

Minimal graph — **three real destinations**, not one-per-game-state:

```kotlin
sealed interface Route {
    @Serializable data object Splash : Route
    @Serializable data object Menu : Route
    @Serializable data class Game(val startLevel: Int) : Route
}
```

- `Splash` — brief vector logo/boot screen, auto-advances to `Menu` (also doubles as the
  attract-mode idle loop entry point, stretch §5).
- `Menu` — SkillStep level picker, high score display, Start.
- `Game(startLevel)` — the entire play session. `startLevel` is the **only** argument passed
  through navigation — a single `Int`, per the "pass identifiers, not objects" discipline. The
  Game screen/ViewModel owns everything else (score, lives, enemies) as its own `GameState`, not
  as nav arguments.

**Why Paused / Warping / GameOver / high-score-entry are *not* separate routes:** they're all
transient states of a single play session (`GameState.status`, plus a couple of local booleans
for the initials-entry overlay). Modeling them as nav destinations would mean passing the entire
`GameState` (score, lives, level) as navigation arguments to render a "Game Over" screen — exactly
the "complex objects through navigation" anti-pattern. Instead they render as **overlays inside
the `Game` composable**, driven directly by `GameState`, with zero navigation involved. Only the
final "back to Menu" action is a real nav event.

### 8.2 Ownership & event flow

- A single `TempestNavHost` (app shell) owns the `NavController`. It's the *only* thing that calls
  `navigate()`/`popBackStack()`.
- `MenuScreen` never sees `NavController` — it exposes `onStartGame(startLevel: Int)`, wired by
  the nav host to `navController.navigate(Route.Game(startLevel)) { launchSingleTop = true }`.
- `GameScreen`/`GameViewModel` never sees `NavController` either. When the player dismisses the
  Game Over overlay, the ViewModel emits `GameEffect.RequestExitToMenu`; the nav host collects
  that effect and calls
  `navController.navigate(Route.Menu) { popUpTo(Route.Menu) { inclusive = true }; launchSingleTop = true }`
  — clears `Game` off the back stack so system-back from `Menu` exits the app, not "un-dies."
- `Splash → Menu` is a `LaunchedEffect(Unit) { delay(...); onSplashDone() }`-style auto-advance,
  same event-up pattern.

### 8.3 Stack-shaping summary

| Transition | Options |
|---|---|
| Splash → Menu | `popUpTo(Splash) { inclusive = true }` (never come back to splash) |
| Menu → Game | `launchSingleTop = true` (prevent double-tap Start double-launching) |
| Game → Menu (after Game Over) | `popUpTo(Menu) { inclusive = true }`, `launchSingleTop = true` |

No `saveState`/`restoreState` needed — nothing here benefits from preserved parallel stacks
(no bottom-nav-style sibling destinations).

### 8.4 Deep links, adaptive shell

Not applicable — single-player local game, no external entry points, phone-portrait-only for v1
(landscape/tablet adaptive layout is a stretch UI pass, not a navigation concern per se).

### 8.5 Transitions (Atari feel)

Custom `AnimatedContentTransitionScope` transitions on the `NavHost` instead of default
slide/fade, to match the vector aesthetic:
- Menu → Game: fast radial scale-in ("zoom into the tube") rather than a slide.
- Game → Menu: quick fade-through-black (mimics a CRT power-cycle beat).
- Keep these short (150–250ms) — arcade UIs are snappy, not a design-app.

### 8.6 Screen UI proposal (Atari-style vector look)

Shared UI kit, all custom-drawn to avoid Material's filled-button/rounded-card look breaking the
vector aesthetic:

| Component | Look |
|---|---|
| `VectorButton` | Outlined glowing rectangle (thin stroke, layered-`DrawScope` glow per §6.1), label in a blocky/vector-style font, no fill — matches vector-CRT line art rather than a Material filled button. |
| `VectorPanel` | Same glow-outline treatment for dialog/overlay backgrounds (Game Over, initials entry, pause). |
| `BlinkingText` | Simple alpha-pulse composable for "PRESS START" / "GAME OVER" — an authentic arcade attract-mode cue. |
| Typography | A single blocky/monospace display font for scores and headers (bundle a suitable free font, e.g. a "Press Start"-style face) — avoid the default system font for anything game-facing. |
| Palette | Near-black background; saturated neon accents (cyan/magenta/yellow/green) cycling per `colorPaletteIndex` (§4) so the repeat-cycle's recoloring is visible in the UI too, not just the tube. |

**Menu screen layout:**
1. Vector wireframe logo/title (drawn on a small `Canvas`, not a raster image).
2. High score readout.
3. SkillStep picker — reuse the *same drag-rotation gesture* as in-game lane movement to choose
   the starting level (a themed, on-brand reuse of the spinner input rather than a generic
   dropdown/slider).
4. `VectorButton("START")`, blinking if idle > a few seconds (attract-mode cue, cheap version of
   full attract mode).

**In-game HUD (overlaid on the `Game` composable, not separate screens):**
- Score (top-left), lives as small ship glyphs (top-right), level number, zapper charge indicator
  (0/1/2 pips, per the corrected §2 rule).
- `Warping` status → brief animated transition drawn directly on the tube `Canvas` (simple version:
  radial zoom-to-center + flash; full flythrough is the §5 stretch item).
- `GameOver` status → `VectorPanel` overlay: final score, initials entry (3-letter, arcade-style,
  only shown if `isNewHighScore`), `VectorButton("MENU")` which triggers `RequestExitToMenu`.
- `Paused` status → simple dimmed overlay, resume on tap.

---

## 9. Core domain model

### 9.1 Web / lanes

```kotlin
data class WebShape(
    val vertices: List<Offset>,
    val closed: Boolean,
) {
    companion object { val EMPTY = WebShape(emptyList(), true) }
}
```

Lane `i` runs from `vertices[i]` (rim) to the shared center `(0, 0)`. `closed` gates wraparound
per §4.

### 9.2 Level factory (data-driven, drives §4's repeat cycle)

```kotlin
object LevelFactory {
    private val shapes: List<() -> WebShape> = listOf(
        { circleWeb(sides = 16) },
        { openLineWeb() },
        // append more shapes here as they're built — see spec §4 v1 build order
    )

    fun webFor(level: Int): WebShape = shapes[(level - 1) % shapes.size]()
    fun paletteIndexFor(level: Int): Int = (level - 1) / 16
    fun difficultyTierFor(level: Int): Int = (level - 1) / 16   // drives Tanker cargo weighting, §3
}
```

### 9.3 Player, enemies, projectiles, spikes

Enemy hierarchy is the full 5-type roster from §3. Player/projectile/spike models:

```kotlin
data class PlayerState(val lane: Int, val laneOffset: Float, val isFiring: Boolean)
data class Projectile(val id: Long, val lane: Int, val depth: Float)  // depth: 1f (rim) -> 0f (center)
```

Spikes: `GameState.spikes: Map<Int, Float>` — **every lane** gets an entry once the level's
baseline spike phase kicks in (per §2, "after the early levels"); `Spiker` enemies (§3) add to an
individual lane's length beyond the baseline.

**Depth convention:** `0f = center, 1f = rim` for enemies (increasing = climbing toward danger);
`1f = rim, 0f = center` for projectiles (decreasing = traveling toward enemies). Document this in
`Enemy.kt`/`Projectile.kt` directly — it's an easy source of sign-flip bugs (flagged in the dev
plan).

---

## 10. Input handling

*(unchanged from v0.1)* — drag gesture → `GameIntent.Drag`, tap-and-hold fire button →
`FireDown`/`FireUp`, dedicated zapper button → `ZapperPressed` (reducer now applies the §2
2-charge rule: 1st press this level clears the field, 2nd press kills one random enemy, 3rd+ press
is a no-op).

---

## 11. Game loop

*(unchanged from v0.1)* — `LaunchedEffect` + `withFrameNanos` inside the `Game` composable feeds
`GameIntent.Tick` to the ViewModel; reducer computes `dt`-scaled movement, frame-rate independent.

---

## 12. Level progression (warp transitions)

1. `LevelFactory.webFor(level)` sets the active web; `paletteIndexFor`/`difficultyTierFor` drive
   recoloring and Tanker-cargo/spawn-rate scaling (§4/§3).
2. Enemy spawner introduces enemies over time; rate/composition scales with `difficultyTierFor`.
3. All enemies cleared → `status = Warping`. Player must not be mid-transition into a spiked lane
   (§2 — hitting a spike during warp destroys the ship and the warp retries) — reducer checks the
   target lane's spike length before completing the warp.
4. Warp animation plays (simple v1 version: radial zoom, §8.6); `level += 1`, spikes/enemies reset
   for the new web, `zapperCharges` resets to the level's allotment (2, per §2), `status = Playing`.
5. Score thresholds award extra lives, capped at 6 held (§2) — keep thresholds in `ScoreRules`
   (§13) as tunable data.

---

## 13. Scoring

Not specified in the source material — treated as tunable design data, same as v0.1's approach.
Keep in one `ScoreRules.kt`:

| Event | Suggested points |
|---|---|
| Flipper destroyed | 150 |
| Tanker destroyed | 100 |
| Spiker destroyed | 50 |
| Fuseball destroyed | 50 |
| Pulsar destroyed | 200 |
| Spike segment shot | 10 |
| Level (warp) cleared | 1000 × level |
| Superzapper (full-clear use) | 50 × enemies cleared |
| Superzapper (random-kill use) | flat 100 |

Extra-life thresholds (e.g. every 10,000 pts, capped at 6 lives held) live here too.

---

## 14. Audio & haptics

*(unchanged from v0.1, extended)* — add `warp`, `superzapper_full`, `superzapper_random`,
`pulsar_charge`, `fuseball_jump` to the `SoundEngine` effect list from spec v0.1 §11. Triggered
exclusively via `GameEffect`, never called directly from the reducer or ViewModel outside that
effect boundary.

---

## 15. Persistence

DataStore (Preferences), keys: `high_score: Int`, `high_score_initials: String` (3 chars),
`last_skillstep_level: Int` (so "continue where you left off" from §2's SkillStep description
works across sessions). `HighScoreRepository` interface in `domain/`, DataStore impl in `data/`.

---

## 16. Package structure

```
com.example.tempest/
├── MainActivity.kt
├── domain/
│   ├── model/          GameState, Enemy(+variants), WebShape, Player, Projectile
│   ├── engine/          GameReducer, CollisionResolver, EnemyAi, LevelFactory, ScoreRules
│   └── repository/      HighScoreRepository (interface)
├── data/
│   ├── datastore/       HighScoreDataStoreImpl
│   └── audio/           SoundEngine
└── presentation/
    ├── nav/
    │   ├── Route.kt               (sealed Route: Splash/Menu/Game — a navigation concern, not a domain model)
    │   └── TempestNavHost.kt      (owns NavController, wires screen callbacks, §8)
    ├── splash/
    │   └── SplashScreen.kt
    ├── menu/
    │   └── MenuScreen.kt          (SkillStep picker, high score, Start)
    ├── game/
    │   ├── GameContract.kt        (Intent / State / Effect)
    │   ├── GameViewModel.kt
    │   ├── GameScreen.kt          (HUD + status overlays: Paused/Warping/GameOver)
    │   ├── TubeRenderer.kt        (Canvas draw + projection math)
    │   └── InputController.kt
    └── uikit/
        ├── VectorButton.kt
        ├── VectorPanel.kt
        ├── BlinkingText.kt
        └── TempestTheme.kt        (palette, vector font)
```

---

## 17. Testing strategy

*(unchanged core approach from v0.1)* — reducer is a pure function, unit-test it directly: lane
snapping at closed/open boundaries, all five enemy behaviors (including Tanker's cargo-dependent
split, Pulsar's charge/discharge timing, Fuseball's random-jump — seed/inject the RNG so this is
deterministic in tests), superzapper's 2-charge rule, spike-blocks-warp check, extra-life
threshold/cap. Add: nav-side testing is limited to "does `MenuScreen.onStartGame` get called with
the right `startLevel`" and "does `RequestExitToMenu` trigger the right `popUpTo`" — the nav host
itself is thin glue, not logic-heavy, per §8.

---

## 18. Performance considerations

*(unchanged from v0.1)* — Canvas redraw cost is trivial at this vertex/enemy count even with the
full 5-enemy roster and per-lane spikes; see §7.1 for why OpenGL ES is deliberately not the
default.

---

## 19. Stretch goals

From §5's stretch tier: invisible levels 65–80, random shapes beyond level 99, full tunnel-flight
warp flythrough animation, attract-mode idle loop (menu cycling through preview shapes), external
controller input, Hilt DI, OpenGL ES rendering experiment (only if profiling justifies it).
