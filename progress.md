# Progress

Status snapshot for the Tempest Kotlin/Compose project. Companion to `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`. Update this after each phase lands.

**Last updated:** 2026-08-04 · **Repo:** git initialized, 12 commits, builds green
(`./gradlew build` passing) · **Tutorial:** 9/17 chapters written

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
| 7 | Spikes, baseline per-lane: `spikes: Map<Int,Float>` growing from center outward, lethal-lane-transition check in `Drag` (reuses Phase 6's lives/GameOver pattern), two more `Tick` steps (growth + shoot-to-shrink with explicit enemy-collision precedence), jagged `CyanDim` rendering, 8 more reducer tests (33 total, not 41 — see Phase 8 row, the 41-total figure in this row and in `tutorial.html`'s Chapter 7 was an off-by-8 error caught while writing Chapter 8) | Haiku (delegated) | Reviewed diff — clean, matched the specified algorithm exactly, correctly extended the existing 6-step pipeline rather than bolting on a parallel one. Independently rebuilt + installed; growth confirmed unambiguous across two screenshots ~9s apart; shoot-to-shrink confirmed via `score: 180` (consistent with one enemy kill + three spike hits) and a visibly "knocked back" center after firing, backed by an exact-match unit test for the precise shrink amount |
| 8 | Warp transition + second (open) web shape: `WARP_DURATION_SEC` const, `GameState.level`/`enemiesSpawnedThisLevel`/`warpTimerSec`, `Tick`'s `Warping` branch hard-gates the existing 8-step pipeline (countdown → level++/web reload/per-level state reset, score+lives preserved), warp trigger = field empty AND ≥1 enemy spawned this level (guards instant-warp-on-start), spike-on-warp check (lethal spike on player's lane costs a life, `GameOver` pre-empts `Warping`), `LevelFactory.openArcWeb` (unit-vector arc, `closed=false`) + generic `shapes`-list modulo cycle replacing the old always-`circleWeb(16)` placeholder, radial zoom-to-center render (`scale *= 1f - warpProgress`), 8 more reducer tests (41 total) | Haiku (delegated) | Reviewed diff line-for-line against the exact algorithm handed to the delegate — byte-for-byte match, zero deviations, zero out-of-scope edits across all 6 touched files. Independently rebuilt (`BUILD SUCCESSFUL`) and re-ran the full suite myself (41/41 green, not just trusting the delegate's report). Installed + launched on-device: `level: 1` renders correctly, normal play unaffected. Did **not** capture a live full warp on-device — clearing every Flipper across 16 lanes isn't practical via quick scripted taps — so the warp state machine's correctness rests on the reducer's exhaustive unit tests (incl. the real-`LevelFactory` open-web boundary test this phase exists to add), not a staged on-device recording. Incidentally reconfirmed the Chapter 6 "`Tick` not gated on `status==Playing`" gap live: a scripted attempt hit `GameOver` in ~2s, but `frameCount` read 3083 by the next screenshot — confirms the Phase 9 known-gap prediction, nothing new to fix |

Phase 0/1 tutorial chapters were written *before* implementation and matched the shipped code
exactly. Phases 2-7's chapters were written *after*, from the real (and reviewed/corrected) code.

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
belongs with that work, not bolted onto Phase 6 after the fact. **Reconfirmed live during Phase 8's
on-device pass:** a scripted attempt hit `GameOver` within ~2s of starting, but `frameCount` read
3083 by the next screenshot a few seconds later — the background simulation is still running,
exactly as predicted. Phase 8 deliberately added its own narrower `Warping`-only gate (`Tick`
short-circuits entirely while `status == Warping`) rather than generalizing it to also cover
`GameOver` — that generalization is still Phase 9's job, not pulled forward.

**Testing friction noted during Phase 7 (not a bug, just a fact about the current build):**
Phase 6's Flipper capture works well enough that a stationary, unattended player reliably dies
within a few seconds — repeatedly interrupted scripted verification (via `adb`, no drag input)
before a deliberate "wait for spike growth, then shoot" sequence could finish. Worked around by
restarting and firing immediately instead of waiting. Nothing to fix; a real player dodging
instead of sitting still won't hit this. **Same friction hit Phase 8's on-device pass** — camping
lane 0 and firing to try to trigger a live warp still lost to Flippers spawning on other lanes
before they could be shot down. Didn't chase a workaround this time; the reducer's unit tests
(including a real-`LevelFactory` open-web boundary test) are treated as sufficient evidence for
the warp state machine, same evidence-substitution call as Phase 7's spike-growth verification.

**Current wiring:** `MainActivity` → `TempestTheme { TempestNavHost() }` → Splash→Menu→Game live,
Game screen renders the tube + player + projectiles + Flipper enemies + growing per-lane spikes,
real game loop running via `withFrameNanos`. Levels now cycle between a closed 16-lane circle and
an open 10-lane arc (`LevelFactory`'s `shapes` list, generic modulo cycle), and clearing a level's
enemies triggers a real `Warping` transition (radial zoom-to-center) before advancing `level` and
resetting per-level state. First real enemy, first real collision/scoring, first real way to lose,
two independent ways to lose a life (capture, lethal lane-transition/lethal spike-at-warp), first
real level progression.

---

## Remaining

| Phase | What | Owner | Notes |
|---|---|---|---|
| 9 | Game over, high score, SkillStep picker | Haiku | Should also gate `Tick` on `status == Playing` (see known gap above) |
| 10 | Superzapper 2-charge rule | Haiku | Corrected rule per spec §2 (not "1/level, reset every 4") |
| 11 | Full enemy roster: Tanker (cargo variants), Spiker, Fuseball, Pulsar | Haiku, 4 sub-delegations | Largest phase — one enemy per agent call |
| 12 | Remaining web shapes toward 16 + palette recoloring | Haiku | |
| 13 | Audio + haptics | Haiku | |
| 14 | Polish pass: glow upgrade, particles, screen shake, fuller warp animation | **Sonnet** | Not delegated — feel isn't checklist-verifiable by a cheap model |
| 15 | Testing pass: backfill reducer/nav coverage | Haiku | |
| 16 | Stretch goals: invisible levels, random shapes post-99, controller input, Hilt, OpenGL ES experiment | à la carte | Only if profiling justifies it (esp. OpenGL ES) |

Tutorial chapters for phases 9–16 exist as placeholder stubs in `tutorial.html`'s sidebar; each
gets written for real once its phase is built and reviewed, per the workflow in `delegation_plan.md` §3.

---

## Next action — resume here

**Phase 9 (game over, high score, SkillStep picker), delegated to Haiku, not yet started.**

To resume this project in a fresh session: read this file, then `spec.md` §8.1/§8.2/§8.6 (Game Over
overlay, `RequestExitToMenu` nav effect, SkillStep picker), §15 (DataStore persistence schema), and
development_plan.md's Phase 9 section before writing the delegation prompt. This phase touches more
surface than most (`GameStatus.GameOver` overlay + initials entry, a real DataStore-backed
`HighScoreRepository`, `MenuScreen`'s real SkillStep picker reusing Chapter 4's drag-rotation
gesture, and the `RequestExitToMenu` effect wired through `TempestNavHost`) — consider whether it's
still one Haiku call or worth splitting (e.g. persistence layer separate from the UI/overlay work),
the way Phase 11 is already planned to split by enemy. Also explicitly in scope for this phase: gate
the `Tick` handler on `status == Playing` (or generalize Phase 8's `Warping`-only short-circuit to
also cover `GameOver`) — flagged since Phase 6, reconfirmed live during Phase 8 (`frameCount` still
climbing into the thousands well after death). Everything currently in `app/`, `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`, and this file is committed
(`git log --oneline` for history) — `git status` should be clean.
