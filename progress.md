# Progress

Status snapshot for the Tempest Kotlin/Compose project. Companion to `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`. Update this after each phase lands.

**Last updated:** 2026-08-04 · **Repo:** git initialized, 28 commits, builds green
(`./gradlew build` passing) · **Tutorial:** 15/17 chapters written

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

| 11 | Full enemy roster (biggest phase, 4 sub-delegations in dependency order: Spiker → Fuseball → Pulsar → Tanker, not dev-plan's listed order — Tanker's cargo-split needs Fuseball/Pulsar to exist first): `Enemy` sealed interface grows to 5 subtypes, `scoreFor()`/capture-`when` become exhaustive per-type dispatch (Flipper 150, Spiker 50 no-capture, Fuseball 50 + proximity-radius capture via new `laneDistance()` helper, Pulsar 200 never-removed lane-wide discharge, Tanker 100 splits into 2 cargo enemies). `Tick` gains an optional `randomSeed: Int = 0` (default keeps all 68 prior tests compiling unchanged) for Fuseball's jump direction and Tanker's cargo-tier weighting — same externalize-the-randomness pattern Phase 10 established, now proven for continuous per-frame AI, not just discrete player intents. Tanker's split required moving `nextEnemyId`'s declaration earlier and rewriting collision (step 6) from `.filter` to an explicit loop (destroying a Tanker adds 2 enemies, `.filter` can only remove). Each enemy has its own independent spawn timer (weighted-spawner consolidation turned out unnecessary — re-reading Phase 11's actual "Done when" showed only Tanker's cargo needed tier-weighting, not a rearchitecture of all 4 timers). 42 new/adjusted reducer tests across the 4 sub-phases (101 total) | Haiku (delegated, 4 calls) | 3 of 4 diffs were byte-for-byte matches on first review. Tanker's had a real deviation: split children spawned at depth 0 / a fixed depth instead of the Tanker's own lane/depth, the delegate's own summary citing "avoid premature capture" as unrequested game-feel reasoning it applied unilaterally instead of flagging. Reverted to spec; the fix then exposed a bug in my own test (asserted 2 Flippers survive a same-lane rim-split without ever checking `lives` — with the correct depth both are captured same-tick, an intended consequence per spec's "dangerous for what it releases"). Split into two corrected tests. Independently rebuilt after every sub-phase (68→79→89→101 tests, all green, zero regressions). On-device after each sub-phase confirmed the new enemy spawns and renders in its own distinct color; at one point captured all of Flipper/Spiker/Fuseball simultaneously on screen in one screenshot. Did not catch a live Pulsar telegraph cycle or Tanker split on-device (multi-second timers lose the race against fast stationary-player death, same friction since Chapter 7) — both rest on exact-match unit tests |

| 12 | Remaining web shapes + palette recoloring: `LevelFactory.shapes` grows 2→7 (Circle, Horseshoe, Square, Triangle, Star, Cross-like, narrow wedge) — `circleWeb(sides)` already generalized to any regular polygon and `openArcWeb(sides, spanDegrees)` to any span, so only one new generator (`starWeb(points, innerRadius)`, alternating outer/inner-radius vertices) was actually needed. Zero `GameReducer`/`GameContract` changes — gameplay has been lane-*index*-based since Chapter 4, never vertex-*position*-based, so it's already shape-agnostic; vertex positions only feed `TubeRenderer`. New `TempestColors.TubePalette` (`[Cyan, Violet, Orange, TealBright]`) recolors only the tube's own lines/border/center-dot per `paletteIndexFor(level)` (existed since Ch8, had no consumer until now) — spikes/projectiles/enemies/player keep their fixed per-type colors, deliberately not part of the level palette. New `LevelFactoryTest.kt` (6 tests) | Haiku (delegated) | Byte-for-byte match on all 5 files. Delegate correctly flagged rather than silently fixing a real conflict: a Chapter 8 test in `GameReducerTest.kt` hardcoded the old 2-shape assumption (level 3 wraps to `circleWeb(16)`) and now failed since level 3 is legitimately `circleWeb(4)`; it was told not to touch that file. Removed the stale test myself — superseded by the new `LevelFactoryTest`'s more thorough coverage of the same behavior, not a loss of coverage. Independently rebuilt, 106/106 green (100 `GameReducerTest` + 6 `LevelFactoryTest`). On-device: SkillStep-jumped to level 4, confirmed a real rendered triangle (not just 3 lanes on a circle); jumped to level 23 (tier 1), confirmed the tube rendered in Violet while spikes/player kept their normal colors — both halves of the phase visually confirmed, not just code-reviewed |

| 13 | Audio + haptics: `GameEffect` gains `PlaySound(SoundId)`/`Vibrate(HapticPattern)` (spec.md §7.1's originally-specified shape, unused until now), emitted from ~10 points across the reducer (fire, per-type enemy destruction via new `soundFor()` mirroring `scoreFor()`'s exhaustive dispatch, spike hit, Fuseball jump, Pulsar charge telegraph, warp completion vs. level-clear as two distinct cues at two distinct moments, every life lost regardless of cause + an additional GameOver cue on the fatal hit) with zero changes to any gameplay math. No real audio assets exist in this environment, so `SoundEngine` synthesizes distinct tones via `android.media.ToneGenerator` instead of a silent stub — genuinely-functioning placeholder feedback, swappable for real `SoundPool` assets later without touching any call site (same category of pragmatic named-deviation as Ch2's glow-technique correction). Haptics scoped narrow per dev plan (capture/death + zapper use only) via `VibrationEffect` directly, gated by a new `VIBRATE` manifest permission. `GameViewModel` gains `SoundEngine` via the existing manual-DI factory, released in `onCleared()`. 12 new reducer tests (112 total) | Haiku (delegated) | Byte-for-byte match across every emission site in a genuinely large diff, plus the new `SoundEngine`/`GameViewModel`/`GameScreen` wiring and the manifest permission. One phrase in the delegate's own summary ("+ Vibrate if Tanker splits") looked like an undisclosed addition on first read — grepped the actual diff specifically for it and found nothing there, imprecise report wording, not a real deviation; checked rather than assumed. Independently rebuilt, 112/112 green. On-device: a real session exercising fire/zapper/capture/game-over-with-new-high-score in one run produced zero exceptions in logcat across any of those effect paths, and every pre-existing UI element still behaved correctly with the new effect plumbing layered in. Cannot literally confirm audible tones from a screenshot — stated as a real limit of this verification pass, not glossed over |

| 14 | Polish pass, re-scoped from user feedback rather than the dev plan's original bullet list ("glow upgrade, particles, screen shake"): playing the Chapter 13 build surfaced two UX gaps ("I do not understand how to move, shoot, play, the enemies are not like the game") and, from a closer read of Tempest's real rules, a genuine correctness bug ("I do not understand the constraints to move to the next level") — user explicitly chose to fold the bug fix into this phase rather than patch it standalone. **(a) Wave-cap fix:** the 5 independent per-type spawn timers (Ch11) ran forever in parallel with no shared cap, so the field could go momentarily empty between spawns but the level could never provably *clear* — new `waveEnemiesRemaining` budget (`waveSizeFor(tier) = min(8+3·tier, 30)`), set on `StartGame`/warp-completion, checked-and-decremented by all 5 spawn branches, required to hit 0 (not just `enemies.isEmpty()`) before the Ch8 warp trigger fires. **(b) Real HUD:** replaced the Ch1-era raw debug-text `Column` (`"status: Playing"`, `"frameCount: 4821"`) with score/level/lives-as-triangle-glyphs/labeled zapper pips, removed the dead debug `Start` button. **(c) Control legend:** `"(drag anywhere to steer)"` + `HOLD`/`TAP` captions above the FIRE/ZAP buttons — this app substitutes a drag gesture for the real cabinet's spinner, and nothing previously signaled that on screen. **(d) Distinct vector shapes:** all 6 entities (player + 5 enemy types) get a real silhouette instead of a colored `drawCircle` — claw (player), linked chevron pair (Flipper), wavy line (Pulsar), sphere+tendrils (Fuseball), spiral (Spiker), rhomboid (Tanker) — each drawn in a per-lane outward/perpendicular basis (`laneBasis()`, re-normalizing `web.vertices[lane]` since star-web inner spokes are intentionally shorter for *positioning* but wrong for *orienting* a shape). 6 new reducer tests targeting the wave-cap mechanic specifically (124 total: 118 reducer + 6 `LevelFactoryTest`) | **Sonnet** (not delegated, per plan) | Independently rebuilt after each of the 3 sub-parts, 124/124 green throughout, zero regressions. On-device on a real Pixel 8 Pro API 33 emulator (the project's usual `tools/emulator` launch path is broken in this SDK install — `Qt library not found`/wrong relative `qemu` path — worked around by launching `$ANDROID_HOME/emulator/emulator` directly instead): confirmed the new HUD and full control legend render correctly from Menu→Game, and visually confirmed 4 of the 6 new silhouettes distinctly on screen in one live session (player claw, Flipper chevron pair, Fuseball sphere+tendrils, an early-stage Spiker spiral) — genuinely different shapes, not just different colors. Pulsar (4s spawn timer) and Tanker (5s) didn't spawn before the player died in the same short session — same on-device capture friction documented since Chapter 7 — so those two rest on code review of the exhaustive per-`Enemy`-subtype `when` dispatch (a missing branch is a compile error, not a silent gap), the same evidentiary substitution Chapter 11 already made for these same two types. Caught one real near-miss while writing the wave-cap diff: computing `waveEnemiesRemaining` correctly in a local `var` every tick but forgetting to add it to the final `state.copy(...)` — would have type-checked and passed every existing test silently while doing nothing, caught by re-reading the diff against the plan rather than trusting compilation |

This completes the 9→13 multi-phase session run: game over/high-score/SkillStep, superzapper, the
full 5-enemy roster, 7 web shapes with palette recoloring, and audio/haptics all landed in one
continuous session, each phase independently reviewed, rebuilt, and (where practical) verified
on-device before the next one started. 27 commits total across the whole project; reducer tests
grew from 41 (end of Phase 8) to 112 across this run alone.

**Phase 14 landed in a separate, later session**, triggered by user feedback after actually
playing the Chapter 13 build rather than by working down the dev-plan bullet list — see the Phase
14 row above for the full wave-cap-fix/HUD/control-legend/vector-shapes breakdown. Reducer tests
grew from 112 to 118 (124 total with `LevelFactoryTest`); 28 commits total across the whole
project.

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
is wired end to end with a ZAP button and HUD pip indicator. Full 5-enemy roster is live — Flipper,
Spiker, Fuseball, Pulsar, Tanker all spawnable, each with distinct movement/capture/scoring rules
and its own independent spawn timer, all 5 now sharing one tier-scaled `waveEnemiesRemaining`
budget per level so warp is actually reachable instead of the spawners running forever; Tanker's
cargo shifts with difficulty tier. 7 web shapes cycle (closed and open), and the tube recolors from
a 4-hue palette every 16 levels. Every `GameEffect` now produces real (if placeholder-tone) sound,
and capture/death/zapper produce haptics. The HUD is a real score/level/lives/zapper readout with a
persistent control legend (not a debug-text dump), and every entity — player + all 5 enemy types —
renders as its own distinct vector silhouette (claw/chevron-pair/wavy-line/sphere-with-tendrils/
spiral/rhomboid) instead of a colored circle. First full playable core loop, start to finish, with
its full intended cast of threats, visible level variety, audible/tactile feedback, a readable HUD,
and a genuinely clearable level structure throughout.

---

## Remaining

| Phase | What | Owner | Notes |
|---|---|---|---|
| 15 | Testing pass: backfill reducer/nav coverage | Haiku | |
| 16 | Stretch goals: invisible levels, random shapes post-99, controller input, Hilt, OpenGL ES experiment | à la carte | Only if profiling justifies it (esp. OpenGL ES) |

Phase 14's original scope (glow upgrade via `RenderEffect`, particle bursts, screen shake, a fuller
warp flythrough animation, attract-mode idle loop) did **not** get built — the phase was re-scoped
in-flight to a wave-cap correctness fix + HUD + control legend + vector shapes instead, driven by
direct user feedback after playing the build. That original glow/particles/shake scope is still
open and could become a Phase 16-style à la carte item later if revisited.

Tutorial chapters for phases 15–16 exist as placeholder stubs in `tutorial.html`'s sidebar; each
gets written for real once its phase is built and reviewed, per the workflow in `delegation_plan.md` §3.

---

## Next action — resume here

**Phase 15 (testing pass), not yet started.** Phase 14 (wave-cap fix + real HUD + control legend +
distinct vector shapes, re-scoped from user feedback rather than the original glow/particles/shake
bullet list) landed in its own session and is complete as of this update.

To resume: read this file, then spec.md's testing-pass section and development_plan.md's Phase 15
section. Scope is backfilling reducer/nav coverage across everything built so far — this is a good
candidate to actually delegate to Haiku per `delegation_plan.md` (unlike Phase 14, test-writing
against an already-correct, already-reviewed implementation is checklist-verifiable: does this
input produce this exact output). Worth a quick audit first of which behaviors currently have zero
or thin coverage (nav transitions, `GameViewModel`'s effect-collection wiring, and DataStore
persistence round-trips are the most likely gaps — the reducer itself already has 118 tests) rather
than assuming uniform gaps. Phase 14's original glow/particles/screen-shake/warp-flythrough scope
is still open and undone — see the Remaining table note above — and could be picked up later as its
own pass if revisited. Everything currently in `app/`, `spec.md`, `development_plan.md`,
`delegation_plan.md`, `tutorial.html`, and this file is committed (`git log --oneline` for history)
— `git status` should be clean.
