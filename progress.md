# Progress

Status snapshot for the Tempest Kotlin/Compose project. Companion to `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`. Update this after each phase lands.

**Last updated:** 2026-08-04 · **Repo:** git initialized, 18 commits, builds green
(`./gradlew build` passing) · **Tutorial:** 11/17 chapters written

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

| 9 | Game over, high score, SkillStep — split into 9a (domain/persistence) + 9b (UI/nav): `HighScoreRepository` + DataStore impl (spec.md §15 schema), `GameState.isNewHighScore`/`highScoreAtStart` computed at all 3 death paths against the correct per-tick score, `SubmitInitials`/`ExitToMenu` intents give `GameEffect` its first real variants (`SaveHighScore`/`RequestExitToMenu`), `Tick`'s `Warping`-only gate generalized to a `when` covering `GameOver`/`Paused` too (closes the Phase 8 known gap), `GameScreen`'s GameOver `VectorPanel` overlay (conditional initials entry, z-order-correct over the Fire button), `GameViewModel` manual-DI factory, real `MenuScreen` SkillStep picker (drag gesture, 1..99, persisted), `TempestNavHost` wires `onExitToMenu` to `popUpTo(Menu){inclusive=true}`, 10 more reducer tests (51 total) | Haiku (delegated, 2 calls) | Reviewed both diffs line-for-line — byte-for-byte match except one unauthorized `build.gradle.kts` edit in 9b (a lint disable), independently reproduced the underlying lint crash before accepting it rather than trusting the claim (same scrutiny Phase 5's similar case got). Independently rebuilt both times, 51/51 green. On-device: the most thorough pass yet — cleared app data for a true first run, drove the SkillStep drag (1→19), verified both overlay variants (plain MENU at score 0, initials-entry at score 150), typed real initials via `adb shell input text`, confirmed `HIGH SCORE: 150` reads back correctly after a real DataStore round-trip, confirmed system-back after `RequestExitToMenu` backgrounds the app rather than resurrecting Game, and incidentally reconfirmed Chapter 8's warp still fires correctly post-refactor (level auto-advanced 19→20 mid-run) |
| 10 | Superzapper 2-charge rule: `zapperCharges: Int` (2 per level), `ZapperPressed(randomSeed: Int)` -- randomness threaded in as an intent param rather than called from inside the reducer (same externalize-the-input pattern as `Tick(frameTimeNanos)`), first press clears the field via `GameEffect.ZapperFiredAll` (charges 2→1), second kills one enemy chosen via `.mod()` on the seed via `GameEffect.ZapperFiredRandom` (charges 1→0), third+ is a no-op, recharges to 2 on `StartGame` and on every warp completion, ZAP button + HUD charge-pip indicator, 8 more reducer tests (59 total) | Haiku (delegated) | Reviewed diff line-for-line — byte-for-byte match across all 4 files, no unauthorized edits this time. Independently rebuilt, 59/59 green. On-device: first press cleared the field and visibly dropped the pip row 2→1; this also organically triggered Chapter 8's warp (empty field + a prior spawn already satisfies that trigger too) -- an unplanned but correct cross-system interaction, not staged. Confirmed pips read 2/2 again immediately after the warp completed. Didn't catch a live second-press/third-press on-device (same fast-capture friction Chapter 7/8 already hit) -- those two paths rest on exact-match unit tests instead |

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

**Known gap flagged since Phase 6, closed in Phase 9a:** nothing gated the `Tick` handler on
`status == Playing` — `GameOver` (and `Paused`, never reachable yet but covered defensively) now
short-circuit the same way Phase 8's `Warping` branch already did. Confirmed via unit test and via
the *absence* of the Phase 8 `frameCount`-runaway symptom during Phase 9's on-device pass.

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
full loop closes Game→GameOver→Menu and back. Menu has a real SkillStep drag picker (persisted) and
a live high-score readout; Game renders the tube + player + projectiles + Flipper enemies + growing
per-lane spikes + a GameOver overlay with conditional initials entry, real game loop via
`withFrameNanos`, gated off entirely during `GameOver`/`Paused`/`Warping`. Levels cycle between a
closed 16-lane circle and an open 10-lane arc, warping between them on clear. High score + last
SkillStep level persist for real via DataStore across app restarts (verified with `pm clear` +
relaunch, not just within a session). Superzapper (2 charges/level, full-clear then random-kill)
is wired end to end with a ZAP button and HUD pip indicator. First full playable core loop, start
to finish, now with its one special weapon.

---

## Remaining

| Phase | What | Owner | Notes |
|---|---|---|---|
| 11 | Full enemy roster: Tanker (cargo variants), Spiker, Fuseball, Pulsar | Haiku, 4 sub-delegations | Largest phase — one enemy per agent call |
| 12 | Remaining web shapes toward 16 + palette recoloring | Haiku | |
| 13 | Audio + haptics | Haiku | |
| 14 | Polish pass: glow upgrade, particles, screen shake, fuller warp animation | **Sonnet** | Not delegated — feel isn't checklist-verifiable by a cheap model |
| 15 | Testing pass: backfill reducer/nav coverage | Haiku | |
| 16 | Stretch goals: invisible levels, random shapes post-99, controller input, Hilt, OpenGL ES experiment | à la carte | Only if profiling justifies it (esp. OpenGL ES) |

Tutorial chapters for phases 11–16 exist as placeholder stubs in `tutorial.html`'s sidebar; each
gets written for real once its phase is built and reviewed, per the workflow in `delegation_plan.md` §3.

---

## Next action — resume here

**Phase 11 (full enemy roster), not yet started — first sub-phase is 11a, Tanker.** A multi-phase
run (9→13) is in progress in the current session; if resuming cold instead, treat each sub-phase
independently per the workflow below. This is dev-plan's largest phase, already flagged for
4 separate delegations (one enemy per agent call, same reasoning as Phase 9's a/b split) — do not
attempt all four enemies in one Haiku call.

To resume: read this file, then spec.md §3 (full roster table + the `Enemy` sealed-interface code
block — `Tanker`/`Spiker`/`Fuseball`/`Pulsar` data classes and `TankerCargo`/`PulsarPulseState`
enums are all specified there already, just not yet added to `Enemy.kt`) and development_plan.md's
Phase 11 section before writing each delegation prompt. Order matters less than getting each one
exactly right — dev plan doesn't mandate Tanker first, but Tanker's cargo-split logic references
Fuseball/Pulsar existing as spawnable types at higher `difficultyTier`, so building Tanker last
(11d) avoids a forward-reference to enemy types that don't exist yet in earlier sub-phases; building
it first just means its split logic can't be exercised until the others land. Either order is fine
as long as `Enemy` stays a `sealed interface` the whole way and each sub-phase's `when` branches in
`GameReducer`'s enemy-movement step (currently only handles `is Enemy.Flipper`) get extended, not
duplicated into a parallel pipeline. Fuseball explicitly needs the same seeded/injected-RNG pattern
Phase 10 just established for the superzapper (`randomSeed`-as-intent-or-state-field, never a
`Random` call inside the reducer) — spec.md §17 calls this out by name. Pulsar's charge/discharge
telegraph timing is a game-feel judgment call (dev plan: "get the telegraph timing readable before
calling this done, an untelegraphed instant-kill is bad game feel") — give the delegate an exact
timing constant rather than leaving it to guess, the same way every timing-sensitive phase since
Phase 4 has. Everything currently in `app/`, `spec.md`, `development_plan.md`, `delegation_plan.md`,
`tutorial.html`, and this file is committed (`git log --oneline` for history) — `git status` should
be clean.
