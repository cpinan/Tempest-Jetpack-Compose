# Tempest Clone — Development Plan

Companion to `spec.md` (v0.2). Phased build order, each phase ends in something you can run and
look at. Estimates assume solo, part-time/hobby pace — ballpark, not a deadline.

Legend: **v1** = required for playable core loop, **v1.5** = full roster/content, **stretch** = optional.

---

## Phase 0 — Project setup
**Est: 1–2h**

- New Android Studio project, Empty Compose Activity, package `com.example.tempest`.
- Min SDK 26, target/compile latest stable.
- Dependencies: `androidx.lifecycle:lifecycle-viewmodel-compose`, `androidx.navigation:navigation-compose`,
  `androidx.datastore:datastore-preferences`, `kotlinx-coroutines-android`, `kotlinx-serialization-json`
  (for typed routes), test deps (`junit`, `androidx.compose.ui:ui-test-junit4`).
- Create the package skeleton from spec §16 (empty files/objects are fine).
- `.gitignore`, initial commit.

**Done when:** app builds, launches to a blank Compose screen, package structure exists.

---

## Phase 1 — MVI skeleton (no game yet)
**Est: 3–5h**

- `GameContract.kt`: start minimal (`status`, `StartGame`, `Tick`) and grow it as later phases
  need more (spec §7.1).
- Pure `GameReducer`, even if it only handles `StartGame` → `status = Playing` for now.
- `GameViewModel`: `StateFlow<GameState>`, `onIntent()` delegates to the reducer, effects via
  `Channel`/`SharedFlow`.
- Bare `GameScreen.kt` showing raw state as text — no rendering, no nav yet.
- **First unit test**: reducer test for `StartGame`. Prove the pure-function-testable claim
  (spec §17) before building on top of it.

**Done when:** a hardcoded call flips `GameStatus` and the screen text updates; one green reducer
test exists.

---

## Phase 2 — Navigation shell + Atari UI kit
**Est: 6–9h**

This is new relative to v0.1 of the plan — pulled forward because every later screen (menu,
HUD overlays, game over) depends on it, and getting the nav ownership pattern right early avoids
retrofitting it later.

- Typed `Route` sealed interface (spec §8.1): `Splash`, `Menu`, `Game(startLevel: Int)`.
- `TempestNavHost.kt`: owns the single `NavController`, wires `onStartGame`/`RequestExitToMenu`
  callbacks per spec §8.2 — **screens never receive `NavController` directly**, verify this as you
  write it, not after.
- Stack-shaping per spec §8.3 (`popUpTo`, `launchSingleTop` on each transition) — write it
  correctly from the start rather than "fix the back button behavior later."
- `SplashScreen.kt`: vector logo placeholder, auto-advances via `LaunchedEffect` + `delay`.
- `MenuScreen.kt`: placeholder content only (real SkillStep picker is Phase 11) — just prove
  Start → navigates to `Game(startLevel = 1)`.
- UI kit (`presentation/uikit/`): `VectorButton`, `VectorPanel`, `BlinkingText`, `TempestTheme`
  (palette + a bundled display font) per spec §8.6 — use these for Start/Menu now so later phases
  don't retrofit Material components into vector-style ones.
- Custom nav transitions (spec §8.5): radial scale-in Menu→Game, fade-through-black Game→Menu.

**Done when:** Splash auto-advances to Menu, Menu's Start button (a real `VectorButton`, not a
`Button`) navigates to Game with `startLevel` passed through, system-back from Menu exits the app
(not blank-screens), and there's no `NavController` reference anywhere below `TempestNavHost`.

---

## Phase 3 — Tube renderer, static
**Est: 4–6h**

- Lock down the `depth` convention from spec §9.3 (`0=center,1=rim` enemies, inverse for
  projectiles) as a comment in `WebShape.kt`/`Enemy.kt` before anything depends on it.
- `circleWeb(sides = 16)` in `LevelFactory` (spec §9.2).
- `TubeRenderer.kt`: draw lanes + center point on `Canvas`, static, on `TempestTheme` colors.
- Glow: `BlurMaskFilter` first (broad API support); `RenderEffect` (API 31+) path deferred to
  polish (spec §7.1 — Canvas is the committed choice, no OpenGL ES work here).

**Done when:** the `Game` screen (reached via real navigation from Phase 2) shows a static glowing
16-lane circular web.

---

## Phase 4 — Player movement (the spinner feel)
**Est: 4–6h**

- `playerLane`/`playerLaneOffset` in `GameState`; drag gesture → `GameIntent.Drag` (spec §10).
- Reducer: angle delta → lane snap, wraparound on closed webs.
- Render the player at its lane on the rim (placeholder claw shape is fine).

**Done when:** dragging snaps the ship convincingly around the full circle, including wraparound.
**Most important feel-check in the project** — iterate on sensitivity/snap-threshold until it
doesn't feel laggy or overshoot-y before moving on.

---

## Phase 5 — Shooting
**Est: 3–4h**

- `FireDown`/`FireUp`, fire-rate-limited projectile spawn while held.
- `Projectile` movement (depth decreasing toward center each tick, per the locked convention).
- Render as short bright lines; despawn at center with no hit.

**Done when:** holding fire produces a steady stream of bolts down the current lane.

---

## Phase 6 — Flipper enemy, collisions, HUD
**Est: 5–7h**

- `Enemy.Flipper` model + spawner (timer-driven, one lane at a time to start).
- Movement: climb steadily; near the rim, flips toward the player's lane and **captures** (not
  just "touches") the ship if it connects — costs a life (spec §3, corrected from v0.1's generic
  "reaches the rim" wording).
- `CollisionResolver`: projectile-vs-enemy (same lane, depth tolerance) → remove both, award
  points (spec §13), `PlaySound` effect.
- HUD (spec §8.6): score top-left, lives top-right, reading only the `GameState` slices each
  composable needs (avoid full-tree recomposition churn on every `Tick`).

**Done when:** Flippers spawn, climb, flip toward the player, capture on contact, die for points.
First "actual game" milestone.

---

## Phase 7 — Spikes (baseline, per-lane)
**Est: 3–5h**

- `spikes: Map<Int, Float>` — per spec §2/§9.3, the *baseline* behavior is **every lane** grows a
  short spike after early levels, not a single random lane (this corrects v0.1's simplified
  placeholder design — build the real rule now, there's no cheap-version detour to take here).
- Player transitioning onto a lane with a spike at/near full length → death.
- Shooting a spike shrinks it (10pts/segment, spec §13).
- Render as a jagged line growing from center outward.

**Done when:** spikes appear per the real per-lane rule, block/kill on contact, shootable.

---

## Phase 8 — Warp transition + second web shape
**Est: 6–9h**

- `GameStatus.Warping` (spec §7.1/§12): all enemies cleared → check target lane isn't spiked →
  play warp animation (simple radial-zoom version, spec §8.6) → advance `level`, reset
  spikes/enemies, `status = Playing`.
- Add a **second, open (non-closed) web shape** now — spec §4/§9.2 explicitly calls out that
  open-web boundary logic (no wraparound, two dead-end lanes) won't be exercised at all until a
  non-circle shape exists. Test it explicitly (dev-plan risk list, below).
- `LevelFactory.webFor`/`paletteIndexFor` modulo-cycle wiring (spec §9.2), even with only 2 shapes.

**Done when:** clearing all Flippers triggers a visible warp, level increments, the web can be the
open shape (movement correctly stops at both ends, no wraparound), and re-clearing warps again.

---

## Phase 9 — Game over, high score, SkillStep
**Est: 6–8h**

- `GameStatus.GameOver` at `lives == 0`; `VectorPanel` overlay (spec §8.6) — **overlay inside
  `Game`, not a nav destination** (spec §8.1) — with final score.
- 3-letter initials entry overlay, shown only `if isNewHighScore`.
- `HighScoreRepository` + DataStore impl (spec §15): `high_score`, `high_score_initials`,
  `last_skillstep_level`.
- Real `MenuScreen` SkillStep picker (spec §8.6): reuse the drag-rotation gesture from Phase 4 to
  pick `startLevel`, prefilled from `last_skillstep_level`.
- `RequestExitToMenu` effect wiring from Phase 2's nav host (spec §8.2) — confirm `popUpTo(Menu){
  inclusive = true }` actually clears Game off the back stack (test via back-button after
  returning to Menu: should exit the app, not resurrect the dead run).

**Done when:** full loop closes — Menu (with real SkillStep) → Game → death → Game Over overlay →
initials entry on new high score → Menu, persisted across app restarts, back-stack verified clean.

---

## Phase 10 — Superzapper (2-charge rule)
**Est: 3–4h**

- `zapperCharges: Int` (0/1/2, spec §7.1); `ZapperPressed` reducer logic: 1st press this level →
  clear all enemies (`ZapperFiredAll`), 2nd press → kill one random enemy (`ZapperFiredRandom`),
  3rd+ → no-op. This is a correction from v0.1's plan (which had a single-use-per-level, reset-
  every-4-levels placeholder) — implement the real rule, don't carry the placeholder forward.
- Recharge to full (2) at the start of every level (Phase 8's warp transition).
- HUD charge-pip indicator (spec §8.6).

**Done when:** first zapper press clears the field, second press (same level) kills exactly one
random enemy, third press does nothing, and charges reset to 2 on warp.

---

## Phase 11 — Full enemy roster: Tanker, Spiker, Fuseball, Pulsar
**Est: 12–18h, largest single phase — consider splitting into 4 sub-PRs, one per enemy**

- **Tanker**: slow climb; on destruction *or* reaching the rim, splits into 2 Flippers (early
  levels) or 2 Fuseballs/Pulsars (higher `difficultyTier`, spec §3/§9.2) — implement `TankerCargo`
  weighting by tier, not just a hardcoded Flipper split.
- **Spiker**: moves up *and down* its lane (not one-directional like Flipper/Tanker), actively
  extends `spikes[lane]` while climbing — distinct from Phase 7's passive baseline spikes.
- **Fuseball**: unpredictable forward/back jumps *along the rim between lanes* (not a steady
  climb) — kills on contact, including when adjacent, not just exact-lane overlap. Seed/inject
  its RNG so tests are deterministic (spec §17).
- **Pulsar**: fixed lane, cycles Idle → Charging (telegraphed) → Discharging (kills if player in
  lane) → Idle. Get the telegraph timing readable before calling this done — an untelegraphed
  instant-kill is bad game feel, not just a missing feature.
- Difficulty-tier-weighted spawner: composition of the roster shifts as `difficultyTierFor(level)`
  increases (spec §3).

**Done when:** all 5 enemy types are spawnable, behave per spec §3, and difficulty tier visibly
shifts the mix (verify by jumping SkillStep to a high starting level and observing more
Fuseball/Pulsar-cargo Tankers).

---

## Phase 12 — Remaining web shapes + recoloring
**Est: 8–12h**

- Build out toward the full 16 `WebShape`s (spec §4) — closed polygons (square, triangle, cross,
  star…) and additional open shapes.
- `colorPaletteIndex`-driven recoloring (spec §8.6) so the level-17+ repeat cycle is visually
  distinct, not just numerically incremented.

**Done when:** cycling through 16 levels shows 16 distinct shapes; level 17 reuses level 1's shape
in a different palette.

---

## Phase 13 — Audio & haptics
**Est: 3–4h**

- Source/generate SFX for the full effect list (spec §14): fire, per-enemy-type explosion, spike
  hit, warp, superzapper (full + random variants), pulsar charge, fuseball jump, level clear,
  game over, player death/capture.
- `SoundEngine` (SoundPool wrapper) wired to `GameEffect`, no direct Android audio calls elsewhere.
- Haptics on death/capture + zapper use only.

**Done when:** every `GameEffect` variant produces sound/vibration; verified by triggering each
one at least once in a real play session.

---

## Phase 14 — Polish pass
**Est: 6–10h, open-ended**

- `RenderEffect` glow upgrade (API 31+) with `BlurMaskFilter` fallback.
- Particle burst on enemy/player death, screen shake on capture/death.
- Fuller warp flythrough animation (upgrade from Phase 8's simple radial zoom, spec §5).
- Attract-mode idle loop on Splash/Menu (stretch, spec §19).

**Done when:** it's fun to play for 5+ minutes, not just functionally correct.

---

## Phase 15 — Testing pass
**Est: 5–8h, can be done incrementally per-phase instead of batched here**

- Backfill reducer coverage: all 5 enemy behaviors (spec §17 — especially Tanker cargo weighting,
  Pulsar charge timing, Fuseball's seeded-RNG jump), superzapper 2-charge rule, spike-blocks-warp,
  extra-life threshold/cap, open-web boundary movement, initials-entry flow.
- Nav-level tests: `onStartGame` receives the right `startLevel`, `RequestExitToMenu` triggers the
  right `popUpTo` (spec §17 — keep this thin, the nav host has little logic to test).
- Compose UI tests: HUD reflects `GameState`, drag gesture dispatches expected intent. Skip Canvas
  pixel assertions.

**Done when:** reducer has coverage on every branch that isn't purely cosmetic; nav wiring has at
least a smoke test per transition in spec §8.3's table.

---

## Phase 16 — Stretch goals
**Est: open-ended, pick à la carte, roughly in order of effort**

From spec §19: invisible levels 65–80 (black wireframe, only player/enemies/spikes visible) →
random shapes beyond level 99 → external controller input → Hilt migration if manual DI starts
feeling cramped → OpenGL ES rendering experiment, **only if device profiling actually shows Canvas
is the bottleneck** (spec §7.1 — don't do this speculatively).

---

## Suggested workflow

- One branch per phase, merge to `main` when the phase's "Done when" is met.
- Commit at sub-steps within a phase, not just at the end.
- Re-run reducer tests before every merge (pure Kotlin, no emulator, no excuse to skip).
- Phase 11 (full roster) is the biggest — treat its 4 enemies as 4 separate branches/PRs even
  though they're one phase in this plan.

## Risks / things likely to bite

| Risk | Mitigation |
|---|---|
| Drag-to-lane-snap feels bad | Budget real iteration time in Phase 4, not just implementation — expect to revisit after Phase 6 once enemies add pressure. |
| `depth` convention drift | Lock it down in Phase 3 before Phase 5/6 code depends on it. |
| Reducer accretes Android dependencies (sound/haptics "just this once") | `GameEffect`-out discipline (spec §14) — if tempted to call `SoundPool` from the reducer, add an effect type instead. |
| Open-web logic untested until Phase 8 | Explicit test the day the first open shape is added — don't assume closed-web logic generalizes. |
| Superzapper/spike/SkillStep rules implemented from memory instead of spec §2 | These three were the ones corrected after fact-checking against source material — re-read spec §2 verification table before implementing Phases 7/9/10, don't rely on the v0.1-era placeholder versions. |
| Modeling Paused/Warping/GameOver as nav destinations "for consistency" | Don't — spec §8.1 explains why they're `GameState.status` overlays, not routes. Revisit that section if tempted. |
| `NavController` creeping into a leaf composable "just for this one case" | Treat any such urge as a design smell — add another event callback instead (spec §8.2). |
| Tanker cargo / difficulty tier never actually shifts visibly | Verify explicitly in Phase 11's "Done when" via a high-SkillStep-level playtest, not just a code read. |
