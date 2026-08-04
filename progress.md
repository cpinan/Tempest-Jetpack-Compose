# Progress

Status snapshot for the Tempest Kotlin/Compose project. Companion to `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`. Update this after each phase lands.

**Last updated:** 2026-08-03 · **Repo:** git initialized, 10 commits, builds green
(`./gradlew build` passing) · **Tutorial:** 7/17 chapters written

---

## Done

| Phase | What | Owner | Verified |
|---|---|---|---|
| 0 | Gradle Compose project scaffold: AGP 8.7.2 / Kotlin 2.0.21 / Compose BOM 2024.10.01, minSdk 26 / compileSdk+targetSdk 35, Nav Compose + DataStore + kotlinx-serialization deps wired, 8-package skeleton (`domain`/`data`/`presentation`), vector adaptive launcher icon | Sonnet | `./gradlew build` clean (assembleDebug + assembleRelease + lint + test) |
| 1 | MVI skeleton: `GameContract` (Intent/State/Effect), pure `GameReducer` (zero `android.*` imports, verified), `GameViewModel` (StateFlow + effect Channel, `onIntent()` sole entry point), throwaway `GameScreen`, 2 passing `GameReducerTest` unit tests | Haiku (delegated) | Reviewed diff against constraints, independently re-ran `./gradlew build` before accepting |
| 2 | Navigation shell + Atari UI kit: `Route` sealed interface (Splash/Menu/Game), `TempestNavHost` (sole `NavController` owner), custom zoom/fade transitions, `TempestTheme`/`VectorButton`/`VectorPanel`/`BlinkingText` | Sonnet | Installed + driven on emulator (Pixel 8 Pro API 33): Splash auto-advance, Start→Game with `startLevel`, back-stack behavior at both levels, `grep` confirms zero `NavController` leaks outside `presentation/nav/` |
| 3 | Tube renderer, static: `WebShape` (+ locked `depth` convention doc comment), `LevelFactory.circleWeb(16)`, `TubeRenderer` (Canvas projection + layered-`DrawScope` glow), wired into `GameScreen` as a background layer behind Chapter 1's debug UI | Haiku (delegated) | Reviewed diff, reverted one out-of-scope/unused change (see below), independently rebuilt + installed + screenshotted on-device |
| 4 | Player movement: `StartGame(startLevel)`, `Drag` intent, discrete lane-snap reducer algorithm (wraparound via `Int.mod`, open-web boundary clamp with accumulator reset), drag gesture wired in `GameScreen`, magenta player marker in `TubeRenderer`, 6 reducer tests | Haiku (delegated) | Reviewed diff (clean, matched the specified algorithm exactly), independently rebuilt + installed + ran a real `adb input swipe` — 400px drag landed at lane 8, matching the math exactly (400px × 0.5°/px ÷ 22.5°/lane ≈ 8.9, floored to 8) |
| 5 | Shooting: real `dt` computation in `Tick` (first-tick guard + clamp), `Projectile` model (depth 1f→0f, opposite of enemies), fire-rate-limited spawn/despawn, press-and-hold fire button, green projectile rendering, 6 more reducer tests (14 total) | Haiku (delegated), fixed on review | Two real fixes during review (below); after fixing, independently rebuilt + installed + drove a real held press via `adb input swipe` (same-point, with duration) — confirmed spawn (`projectiles: 2`, visible mid-lane) then despawn (`projectiles: 0`) with firing genuinely stopped after release |
| 6 | Flipper enemy: `Enemy` sealed interface (+ `Flipper`), deterministic flip-toward-player (`stepTowardPlayer`, no RNG), 6-step ordered `Tick` handler (move projectiles → move/flip enemies → spawn projectile → spawn enemy → collisions → captures), score/lives HUD, amber enemy rendering, 10 more reducer tests (25 total) | Haiku (delegated) | Reviewed diff — clean, matched the specified algorithm exactly, plus two legitimate unrequested fixes (`StartGame` now resets enemy/score/lives state, `lives` clamped ≥0) that were correct to keep. Independently rebuilt + installed; a real capture happened live on-device (`lives: 3→0`, `status→GameOver`) unprompted during a routine wait — stronger evidence than staging it deliberately would have been |

Phase 0/1 tutorial chapters were written *before* implementation and matched the shipped code
exactly. Phases 2-6's chapters were written *after*, from the real (and reviewed/corrected) code.

**Bug found and fixed during Phase 2's on-device verification:** `GameScreen`'s status/frameCount
`Text` was invisible (black-on-black) because nothing established `LocalContentColor` — Material3
defaults to black outside a `Surface`, and `Button` masked the issue since buttons always supply
their own content color. This existed since Phase 1 and was caught by screenshotting the real
screen, not by the build/test pass (both stayed green throughout). Fixed by wrapping
`TempestTheme`'s content in a root `Surface(color = TempestColors.Background)`.

**Spec correction from that same pass:** `spec.md` originally called for `BlurMaskFilter`/
`Paint().asFrameworkPaint()` glow. That doesn't resolve against this project's Compose BOM
(2024.10.01) — real technique, used everywhere since, is layered `DrawScope` strokes (increasing
width, decreasing alpha). `spec.md` §6.1 corrected accordingly.

**Scope creep caught during Phase 3's review:** the delegated diff added an unused
`web: WebShape` field to `GameState` in `GameContract.kt` — outside its authorized file list and
dead code (nothing set or read it; `GameScreen` gets the web straight from
`LevelFactory.webFor(startLevel)`). Reverted before accepting.

**Two real fixes caught during Phase 5's review, both worth flagging:**
1. The delegated diff implemented the fire button as a **tap-to-toggle** (tap once, fires
   forever; tap again, stops) instead of the press-and-hold spec.md's "hold to fire" describes —
   routed through an extra `mutableStateOf(Boolean)` + a second `LaunchedEffect`. It also drove
   the game loop with `delay(16)` instead of `withFrameNanos` (spec.md §11's documented,
   frame-clock-synced technique). Both rewritten during review to match spec.
2. The diff also edited `app/build.gradle.kts` (outside its authorized file list) to add
   `lint { disable += "MutableCollectionMutableState" }` — an unexplained, seemingly-wrong-ID
   suppression. Reverted, then rebuilding with the corrected fire-button code exposed the *real*
   issue: Android Lint's own `MultipleAwaitPointerEventScopesDetector` crashes
   (`NoClassDefFoundError`) on this AGP/Compose-UI version when analyzing
   `awaitPointerEventScope`-based press-and-hold code — a bug in the lint tool itself, not a
   finding about the project. Lint's own crash output names the correct workaround
   (`disable += "MultipleAwaitPointerEventScopes"`), now applied with an explanatory comment.

**Known gap flagged for Phase 9 (not fixed now — deliberately adjacent, not this phase's job):**
nothing gates the `Tick` handler on `status == Playing`. After a real on-device capture set
`GameOver`, the emulator kept spawning/climbing enemies indefinitely in the background with no UI
to show for it. Phase 9 owns the `GameOver` transition's UI/effects — pausing the simulation
belongs with that work, not bolted onto Phase 6 after the fact.

**Current wiring:** `MainActivity` → `TempestTheme { TempestNavHost() }` → Splash→Menu→Game live,
Game screen renders the tube + player + projectiles + Flipper enemies, real game loop running via
`withFrameNanos`. First real enemy, first real collision/scoring, first real way to lose.

---

## Remaining

| Phase | What | Owner | Notes |
|---|---|---|---|
| 7 | Spikes, baseline per-lane (not random-single-lane) | Haiku | Corrected rule per spec §2 |
| 8 | Warp transition + second (open) web shape | Haiku | Open-web boundary logic untested until this phase — explicit test required |
| 9 | Game over, high score, SkillStep picker | Haiku | Should also gate `Tick` on `status == Playing` (see known gap above) |
| 10 | Superzapper 2-charge rule | Haiku | Corrected rule per spec §2 (not "1/level, reset every 4") |
| 11 | Full enemy roster: Tanker (cargo variants), Spiker, Fuseball, Pulsar | Haiku, 4 sub-delegations | Largest phase — one enemy per agent call |
| 12 | Remaining web shapes toward 16 + palette recoloring | Haiku | |
| 13 | Audio + haptics | Haiku | |
| 14 | Polish pass: glow upgrade, particles, screen shake, fuller warp animation | **Sonnet** | Not delegated — feel isn't checklist-verifiable by a cheap model |
| 15 | Testing pass: backfill reducer/nav coverage | Haiku | |
| 16 | Stretch goals: invisible levels, random shapes post-99, controller input, Hilt, OpenGL ES experiment | à la carte | Only if profiling justifies it (esp. OpenGL ES) |

Tutorial chapters for phases 7–16 exist as placeholder stubs in `tutorial.html`'s sidebar; each
gets written for real once its phase is built and reviewed, per the workflow in `delegation_plan.md` §3.

---

## Next action

Phase 7 (spikes, baseline per-lane), delegated to Haiku, not yet started.
