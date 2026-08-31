# Progress

Status snapshot for the Tempest Kotlin/Compose project. Companion to `README.md`, `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`. Update this after each phase lands.

**Last updated:** 2026-08-31 · **Repo:** published at
[cpinan/Tempest-Jetpack-Compose](https://github.com/cpinan/Tempest-Jetpack-Compose), MIT, builds
green (`./gradlew build` passing, 163 JVM + 8 instrumented tests) · **Tutorial:** 21/21 chapters
written (00-20) · **Released:** [v1.0.0](https://github.com/cpinan/Tempest-Jetpack-Compose/releases/tag/v1.0.0),
signed APK `10000-1.0.0-release.apk`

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

| 15 | Perspective, shapes & controls -- re-scoped again from direct play feedback ("this feels 2D", "the player looks too big", "some levels do not look great", "the movement is odd", "the submit button is not working"), plus the user supplying the arcade's canonical 16-shape roster and colour-set progression. **(a) Pseudo-3D tube:** `TubeRenderer` rewritten around a real 1/z projection -- a small far ring near a vanishing point, a large near rim, and lane lines as the tube's *walls* between them, replacing the flat everything-converges-on-one-point pinwheel it had drawn since Ch3. **(b) Lane-as-wedge:** lane `i` is now the quad between vertex `i` and `i+1`; the claw straddles a whole wedge and Flippers are X's drawn across one, matching the references -- zero reducer changes, since gameplay has been lane-*index* based since Ch4. **(c) 16 real geometries:** new `outlineWeb(corners, lanes)` samples any outline into a chosen lane count by arc length, replacing `circleWeb(sides = 4)`-style shapes that produced literal 4- and 3-lane webs (root cause of BOTH "levels look bad" and "player too big", since entity size scales with lane width). Roster is now the arcade's documented order: Circle, Square, Plus, Bow-tie, Cross, Triangle, Clover, V, Steps, U, Flat line, Heart, Star, W, Fan, Figure-8 -- 10 closed tubes, 6 open fields; curved ones via a `polarCorners` helper. **(d) Colour sets + invisible levels:** `TubePalette` is now blue/red/yellow/cyan/(invisible)/green per 16-level set, and `LevelFactory.isInvisibleLevel(level)` (65-80) makes `TubeRenderer` skip the web entirely while every gameplay rule and every other entity still renders. **(e) Controls:** new `RotaryJoystick` replaces drag-anywhere -- a *velocity* control like the cabinet's spinner (hold to keep rotating), tracking the finger's absolute position after an accumulating first version felt wrong, with dead-zone ring, lit direction chevrons and a speed arc for feedback. **(f) Missing scoring:** spec §13's level-clear bonus (1000xlevel), both superzapper bonuses (50/enemy, flat 100) and extra-life-every-10k-capped-at-6 were specified in Ch1 and never implemented; all four added, extra lives counted by threshold *crossings* so a 9,900 -> 20,100 jump awards 2 and no tick double-awards, suppressed on a game-ending tick. 8 new scoring tests + 3 rewritten roster tests (135 total) | **Sonnet** (not delegated) | Rebuilt after every sub-part, 135/135 green. Verified on a real **physical Pixel 10 Pro XL**, not an emulator: tube reads as a genuine tunnel, claw straddles one wedge and steers via the stick, Flipper X's / lane-width shot dashes / spiral Spikers all read correctly, and levels render as recognisable square / cross / clover / heart silhouettes at proper lane density. Two bugs found by *playing*, not by tests: the HUD drew under the system status bar (fixed via `statusBarsPadding()`/`navigationBarsPadding()`), and initials `SUBMIT` silently no-opped unless exactly 3 chars were typed into a field that was invisible until first keystroke and never auto-focused (now 1-3 chars, placeholder slots, autofocus, IME Done). Correctly distinguished the two failing tests after the roster change: Ch12's `(closed, vertexCount)` signature test *should* fail now (uniform ~16 lanes is the whole point) so its expectation was rewritten around real vertex geometry, and two new guards added encoding the lane-count and closed/open-mix invariants |

| 15b | Menu navigation, enemy introduction levels, wave indicator, and the first *run* of the instrumented tests. **(a) Hub-and-spoke navigation** (implemented from a published UI-system artifact): `Route` gains 5 argument-free spokes -- HighScores, Settings, HowToPlay, Codex, Credits -- each a leaf pushed from Menu so back always returns to the hub and no `popUpTo` shaping is needed. New shared `ScreenScaffold` (title / scrollable body / BACK) keeps every spoke free of `NavController` per spec §8.2. Codex mirrors `scoreFor()` exactly; Settings deliberately shows read-only notes rather than toggles that would forget themselves. **(b) Pause:** `GameStatus.Paused` had existed since Phase 9a and correctly gated `Tick`, but nothing could produce it -- added `TogglePause` intent, HUD control and overlay; resuming clears `lastFrameTimeNanos` so the first tick back doesn't apply the entire paused duration as one `dt`. **(c) Enemy introduction levels:** spawns gated on the arcade schedule (Flipper 1, Flipper-tanker 3, Spiker 4, Fuseball 11, Pulsar 17), and `cargoFor` re-keyed from difficulty *tier* to *level* so Fuseball-tankers unlock at 33 and Pulsar-tankers at 41; a blocked spawn does not spend the wave budget. **(d) Wave indicator:** HUD progress bar + "N LEFT" readout (enemies still to spawn + enemies alive), answering "how do I know when the level ends"; new `waveTotalThisLevel` gives the bar a denominator that stays correct even when Tanker splits add enemies the budget never counted. **(e) Instrumented tests actually executed** for the first time -- see the verified column, this is the substantive part | **Sonnet** (not delegated) | 139 JVM tests green throughout (4 new pause tests, 3 tier-based cargo tests replaced with level-unlock tests, 1 new gating guard). **The instrumented tests had been written, compiled, and never run** -- running them exposed three real problems, none of which any JVM test could have caught: (1) `GameScreenTest` still asserted the drag-anywhere legend, stale since steering became a joystick; (2) espresso-core 3.6.1 cannot run at all on Android 17 (`NoSuchMethodException: InputManager.getInstance`), killing all 8 tests before any assertion -- bumped to 3.7.0 / test-ext-junit 1.3.0; (3) **this screen can never be idle**, since the game loop is an endless `withFrameNanos` loop, so Compose's auto-advancing clock never idles and every waiting assertion died with `ComposeNotIdleException`. Both test classes now own the clock (`mainClock.autoAdvance = false`) and advance it explicitly, which also makes progress deterministic -- the game-over path is an exact 30s of game time instead of a hopeful timeout. 8/8 instrumented tests now pass on a physical Pixel 10 Pro XL, alongside a hand-driven pass over the hub, the Codex spoke, back navigation and the pause overlay |

| 16 | Reference comparison against the Tempest 2000 disassembly (`mwenge/tempest2k`; the other candidate repo turned out to be a Flippers-only toy and was reported as unusable rather than mined). Caveat carried through every finding: that source is T2K (1994), not the 1981 ROM, so its *behaviour* was adopted and its *tuning numbers* were not. **(a) Enemies shoot back:** new `EnemyBullet` travelling outward (depth increasing -- the opposite sense to the player's `Projectile`, so the two close head-on and either can destroy the other). Constrained as the reference constrains it: one shared fire timer for the whole enemy side rather than per-enemy cooldowns, Flippers/Spikers only, never from the near 38% of the tube, concurrency cap `min(3, level/8)+1`. Deliberate deviation: enemies hold fire until level 3 (reference allows level 1; playing that ended at score 0 in ~6s, and every other threat here is introduced by level). **(b) The warp became playable:** was a dead timer; is now the dive -- full lane control retained (the `Warping` guard on `Drag` was inverted to block only `GameOver`/`Paused`), spikes the sole hazard, struck via an edge-triggered crossing test reading both new and previous depth so it fires exactly once regardless of frame rate. Deleted the old instant spike-on-clear penalty, which took a life with no possible response. `WARP_DURATION_SEC` 1.2s→2.2s. **(c) Enemy behaviour pass:** Flippers climb without deviating and flip only *at the rim*, invulnerable mid-flip (drawn dimmed); Fuseballs ride lane boundaries and are shootable only during the middle 60% of a crossing (drawn faint on a rail, bright mid-crossing); Pulsars climb and take their state from one shared phase clock in `GameState` instead of per-enemy timers, so they flash in unison. Also: one Spiker at a time, enemy speeds scale with tier. One finding needed no work -- spikes already absorbed shots, reported as already-correct rather than quietly claimed | **Sonnet** (not delegated) | 149 JVM + 8 instrumented tests green on a physical Pixel 10 Pro XL. 13 reducer tests encoding previous behaviour were rewritten (9 enemy, 4 warp) -- expectation rewritten, not code repaired, since the behaviour legitimately changed. **The instrumented tests were executed for the first time here** and found three problems no JVM test could: they were already stale (asserted the drag-anywhere legend, dead since the joystick landed); espresso-core 3.6.1 cannot run on Android 17 at all (`NoSuchMethodException: InputManager.getInstance`) so all 8 died before any assertion, fixed by bumping to 3.7.0/1.3.0; and **`GameScreen` can never be idle** (endless `withFrameNanos` loop) so Compose's auto-advancing clock never idles -- both classes now set `mainClock.autoAdvance = false` and advance deliberately, which also made the game-over path an exact 30s of *game* time instead of a flakeable wall-clock timeout. Also fixed a nav test that passed for the wrong reason: it asserted a hardcoded SkillStep level, i.e. leftover DataStore state. A first fix deleting the DataStore file in `@Before` passed once then failed again (DataStore caches in memory and rewrites it); the fix that holds reads the level the Menu displays and asserts Game received *that*. **Difficulty balance is explicitly not claimed as verified** -- the enemy-fire intro level was tuned from one observation of a stationary player dying, not a play session |

| 17 | Controls + opening-difficulty pass, and the first public release. Scoped entirely from play feedback ("it's hard to use the joystick", "let's start the first levels with slow movement for the enemies"). **(a) The joystick had a real frame-rate bug:** `RotaryJoystick`'s loop called `withFrameNanos { }` and *discarded* the frame time, applying a fixed `MAX_DEG_PER_FRAME = 4.5f` per callback. Steering speed was therefore a function of display refresh rate -- 270 deg/sec on a 60Hz panel and **540 deg/sec on the 120Hz Pixel 10 Pro XL this was played on**, roughly 24 lanes per second. Replaced with `MAX_DEG_PER_SEC = 240f` integrated against real `dt` (clamped at 50ms), the same treatment `Tick` has had since Chapter 5. **(b) Anchored deflection:** the stick measured the finger's absolute position in the pad, so touching down near an edge snapped to near-maximum rotation before the finger moved at all. Deflection is now measured from where each gesture *started*, clamped to the pad's middle band so both directions stay reachable -- still a position control (no accumulator drift, which is what the absolute version was introduced to fix), but every touch now starts from a standstill. **(c) Response curve** `scaled * (0.35 + 0.65*scaled)` so small pushes are genuinely slow, applied to the arc/halo drawing too so the readout reports rotation speed rather than raw finger offset; dead zone 0.10→0.08, pad 132→148dp. **(d) Opening speed ramp:** `speedScaleFor` gained `openingSpeedScaleFor(level)` -- level 1 runs the whole cast at 0.55x, ramping linearly to 1.0 at level 9, then the pre-existing +15%/tier scale takes over and the two compose. Movement only; spawn intervals, fire rate and wave size are untouched, so the opening is slower without being emptier. **(e) Codex text corrected** -- it still described pre-Chapter-16 behaviour (Flipper "flips lane to lane", Pulsar "sits still", Fuseball "rolls along the rim") and pre-15b cargo-by-tier; now describes rim-only flips, climbing Pulsars, rail-riding Fuseballs, the by-level intro schedule and enemy fire. **(f) Published:** MIT `LICENSE` (with an explicit trademark note), README rewritten with 4 real screenshots, a hosted tutorial link, a contributing section and a proper Atari credit | **Sonnet** (not delegated) | 152 JVM tests green. 10 existing movement tests failed after the ramp landed -- correctly, since level 1 legitimately moves slower now. Rather than baking `0.55f` into ten assertions, each was pinned to a new `FULL_SPEED_LEVEL` constant so it still asserts the *nominal* per-type speed, and the ramp got 3 dedicated tests of its own (level 1 = 0.55x nominal; monotonic 1 → 5 → 9 reaching exactly nominal; level 17 = nominal x 1.15, proving the opening ramp and the tier scale compose rather than one clobbering the other). Screenshots captured from a real running build on the Pixel 8 Pro API 33 emulator (`$ANDROID_HOME/emulator/emulator` directly -- the `tools/emulator` path is still broken), including a level-35 shot that shows both a non-circle geometry and the second colour set. **The two control changes are not play-verified** -- they were derived from reading the input path, and the frame-rate bug is arithmetic rather than taste, but whether 240 deg/sec and the new curve actually *feel* right needs the same play session everything else here needs |

| 18 | Deferred visual polish (the "Remaining #4" list Phase 14 never came back to) plus the two stretch goals worth doing. **(a) Particles and shake, with zero new `GameState` fields:** `GameEffect` gains `Burst(lane, depth, kind)` and `Shake(intensity)`, emitted from the same points that already emitted a sound -- enemy destroyed, spike shot, every life lost across all four death paths. Decorative state lives in a `VisualFxState` held in the composition, never in `GameState`, because everything in `GameState` is load-bearing (reduced deterministically, asserted, capable of changing whether the player lives) and debris is none of those. `Shake.intensity` is deliberately a 0..1 severity rather than a pixel count -- pixels are a rendering decision the pure domain layer has no business holding. Shards are *derived* from the burst id rather than stored or randomised, so the renderer stays a pure function of what it is handed and only one float per burst crosses a frame boundary. Bursts project through the same `TubeProjection` as everything else, so far-end debris is automatically small and correctly placed. Shake is a `graphicsLayer` transform on the tube alone -- HUD and controls stay nailed down, which is what makes it read as impact rather than as a rendering glitch. **(b) Real bloom on API 31+:** the scene is hoisted into one `@Composable (Modifier) -> Unit` and drawn twice, once through a `BlurEffect` underlay and once crisp, so the two passes cannot drift apart. Below API 31 the Chapter 2 layered-stroke glow is unchanged -- an enhancement, not a second code path. **(c) Warp streaks** stretch from the near rim outward during the dive. **(d) Generated levels past 99** (spec §19): `randomWeb(level)` sums three sine harmonics with a clamped radius, seeded by the level number *alone* so it stays a pure function like every other shape -- level 137 draws the same tube on every device and in every test. The harmonic family is narrow enough that it cannot emit a degenerate outline. **(e) Gamepad/keyboard input:** D-pad steers, A/space fires (press-and-hold), B/X zaps, Start pauses -- routed through the *existing* intents, so there is no second path into the reducer and touch and gamepad cannot diverge. A held direction is integrated in the game loop at the same `MAX_DEG_PER_SEC` the stick uses, not stepped per key event, since auto-repeat rates vary by device and stepping would have reintroduced Chapter 17's bug through a different door. 10 new tests (162 total: 4 on the new effect emissions, 6 on generated shapes) | **Sonnet** (not delegated) | 162 JVM tests green, and **the 8 instrumented tests were run and pass** -- closing the verification debt Phase 17 left open, on a build whose `GameScreen` had changed substantially since. Adding two `GameEffect` variants made the effect `when` non-exhaustive and the compiler named the one site needing an update. The visual work was **measured, not eyeballed**: bloom by comparing haloed vs. crisp captures of the same level, the player-death burst by locating magenta shards radiating from the claw in a recorded frame, and shake by measuring the tube's centroid across a real recorded death -- **15.9px vertical / 21.0px horizontal displacement, against 0.49px / 0.16px over a quiet stretch of the same recording**. Three earlier capture attempts failed and are worth recording rather than hiding: `screencap` round-trips at ~1s while an enemy burst lives 0.45s, so single screenshots can never catch one; an amber-pixel detector counted Flippers as well as debris; and two recordings caught a Game Over screen because a stationary player at level 35 dies before the recorder starts. `screenrecord` at 60fps plus a transient-spike detector is the approach that worked. **Analog gamepad sticks are not handled** -- they arrive as generic `MotionEvent`s rather than key events, and that is stated as a gap rather than glossed |

| 19 | Portrait lock and a bug pass, triggered by installing on a **Motorola Razr 50 Ultra** (Android 16 / SDK 36, 165Hz, 2640x1080 inner display) -- the first non-Pixel, non-emulator device this project has ever run on, and it surfaced problems in minutes that no emulator had in nineteen phases. **(a) Portrait lock:** `screenOrientation="portrait"` plus `configChanges` for fold/unfold, so a fold does not recreate the Activity and lose the in-flight `GameState` (which is persisted nowhere). Comment records that API 36 ignores orientation locks on large screens, so a future targetSdk bump has to solve landscape properly rather than trust that line. **(b) `MenuScreen` never scrolled** -- it centred a fixed-height column, and on the Razr's landscape inner display SETTINGS and CREDITS were simply off screen and unreachable. Every *spoke* has scrolled via `ScreenScaffold` since 15b; the hub was the one screen that never did. A large accessibility font scale reproduces it on an ordinary portrait phone. Fixed with `verticalScroll` + `safeDrawingPadding`, which in turn exposed a latent gesture conflict: the SkillStep picker used `detectDragGestures` (fires on *any* direction) and then read only `dragAmount.x`, harmless until something else wanted vertical drags -- now `detectHorizontalDragGestures`, so the two axes cannot fight. **(c) System bars invisible in light mode:** `enableEdgeToEdge()` with no arguments uses `SystemBarStyle.auto`, which picks icon colour from the *system* light/dark setting. This app is deliberately single-theme dark and draws near-black regardless, so on any phone in light mode the status and navigation icons were dark-on-black. Forced to `SystemBarStyle.dark` for both bars. **(d) Stuck gamepad input:** if focus moved mid-press -- a notification, a fold, or the initials field grabbing focus the instant the player dies -- the matching key-up went elsewhere and never arrived, leaving the claw spinning forever or the fire button held into the next run. Released on focus loss, with gamepad firing tracked separately from the reducer's `isFiring` so releasing a stuck pad button can never cancel a fire the on-screen button still holds. **(e) Two effect-lifetime bugs:** debris survived a warp into a web where its lane index means a different place (or does not exist), now cleared on level change; and effects animated behind the pause overlay, so a run resumed to a screen that had silently changed. **(f) Stale player-facing text, again:** `HOW TO PLAY` still told players "a fully grown spike costs a life" when the tube warps -- the instant penalty Chapter 16 *deleted*, replacing it with a steerable dive. The reducer's own step-9 comment header still described the deleted behaviour while the code directly beneath it said the opposite. Both corrected, plus new sections for enemy fire, the playable warp and controller support, and a trademark disclaimer added to Credits now the repo is public | **Sonnet** (not delegated) | 162 JVM + 8 instrumented tests green; the instrumented suite was re-run specifically because `MenuScreen`'s structure changed and a nav test reads its text. Run on the emulator rather than the phone, since the user had asked for no further installs to their device. **Checked rather than assumed on two counts worth recording:** the "multiple DataStore instances for one file" crash was suspected because several screens each construct their own `HighScoreDataStoreImpl`, but the implementation uses the `by preferencesDataStore` Context delegate, which is a correct per-Context singleton -- no bug; and the stale `HOW TO PLAY` warp text was verified against the actual warp-trigger code before being rewritten, rather than trusted from a changelog. **Two fixes confirmed on the Razr after the pass**: the inner display now renders portrait at 1080x2640 instead of landscape, and all five menu entries including the previously-unreachable SETTINGS and CREDITS are present. The rest are **not** device-confirmed -- the light-mode system-bar fix can only be shown on a phone actually set to light mode, and the stuck-key release needs a gamepad plus a deliberate focus change mid-press |
| 20 | **Code review + first release.** A full read of ~7,300 lines under a green suite, then the plumbing to ship it. **(a) Phantom lane on every open field:** the renderer draws lane `i` as the wedge between vertex `i` and `i+1`, while the domain took its lane count from `vertices.size` -- true only on a closed web, since an open run of n vertices bounds n-1 wedges. So on all six open shapes (V, steps, U, flat line, W, fan) the last two lanes rendered as the same place: steering between them moved nothing and an enemy on the phantom lane drew on top of one on the real lane. Fixed with a derived `WebShape.laneCount`, read by both reducer and renderer, plus `outlineWeb` sampling an open outline at `lanes + 1` vertices so its parameter means lanes in both topologies. **Two tests had asserted the bug** (a 4-vertex open fixture commented "4 lanes"), which is exactly why 162 green tests missed it; they now assert the invariant -- every lane has a wedge -- across every shape the game can produce. **(b) Two rules for one hazard:** Chapter 16 moved spike death into the warp dive but never gated the Chapter 7 rim rule on status, so steering onto a spiked lane mid-dive killed on lane entry at depth 0.99, above the spike, on a different threshold (>= 0.95) than the dive used (any length). **(c) An effect nothing could emit:** `HapticPattern.Zapper`'s only reference was the `when` branch mapping it to a duration; the buzz was hand-rolled at the call site. The superzapper also cleared the whole field with no `Burst` effects, while `VisualFx.kt` documented the burst storm it never received -- the third "comment describes behaviour the code does not have" this project has caught. **(d) Dead code kept alive by tests:** `starWeb`/`openArcWeb`, superseded by `outlineWeb` in Chapter 12, still had four passing tests. **(e) Lint, first look since Chapter 0:** zero errors, 36 warnings -> 32; fixed two per-frame `mutableStateOf` calls on primitives, a misplaced `modifier` parameter, a `-v26` qualifier redundant since minSdk 26, and a missing `<monochrome>` icon layer. **(f) Release:** versionCode 10000 / versionName 1.0.0, signing read from a git-ignored `keystore.properties` that, when absent, creates no signing config at all so a fresh clone still builds every variant; artefacts named `<versionCode>-<versionName>-<buildType>.apk`; R8 left off deliberately | **Opus** (not delegated) | 163 JVM tests green after a clean build. APK signature verified with `apksigner verify` (APK Signature Scheme v2) and `aapt2 dump badging` confirms versionCode 10000 / versionName 1.0.0 / targetSdk 35. Published to GitHub Releases; the uploaded asset's SHA-256 matches the local build. **Not verified: the instrumented suite was not re-run (no device attached), and none of the four fixes has been played on hardware** -- the lane fix changes what six levels look like and rests on the tests and the geometry alone |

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

Every numbered phase (0-19) is done and all 20 tutorial chapters are written. What follows is
deliberately-deferred work, ranked. Nothing here blocks anything else.

### 1. Movement polish — **named by a real play session**, top of the list

A play session reaching level 88 / 7,450 points returned one piece of feedback: *"we still need to
polish the movements."* That promotes movement from guesswork to the single confirmed defect. The
open question is **which layer**:

| Candidate | Where | Note |
|---|---|---|
| Lane-snap is discrete, the stick is continuous | `GameReducer.Drag`, `dragAccumulatorDeg` | **Strongest suspect.** A slow push produces *no* motion until a full lane's worth of angle accumulates, so gentle corrections feel dead. Unquestioned since Chapter 4, and never revisited when the stick became a velocity control in Chapter 15. |
| Turn rate | `MAX_DEG_PER_SEC = 240f` (`RotaryJoystick.kt`) | Chosen by reasoning in Chapter 17, never measured. |
| Response curve / dead zone | `responseCurve`, `DEAD_ZONE = 0.08f` | Same. |
| No visual interpolation between lanes | `TubeRenderer` | The claw jumps a whole wedge at a time; even with perfect input handling that *reads* as coarse. |

**Ask which one before changing any of them** — they want different fixes, two sit in different
layers, and guessing would repeat Chapter 17's documented mistake.

### 1a. Remaining balance — played through without complaint, still unmeasured

"Ok for now" is weak positive evidence, not a tuning pass. These constants were all encountered in a
real session and drew no comment, which is worth something but is not verification:

- `OPENING_SPEED_SCALE = 0.55f` / `FULL_SPEED_LEVEL = 9` (`GameReducer.kt`). Levels 1-8 were played
  and drew no "too slow" complaint, but were never compared against an alternative.
- The steering constants are listed under **1** above, since movement is the named defect.
- `ENEMY_FIRE_INTRO_LEVEL = 3` was chosen from **one** observation of a stationary player dying at
  score 0 in ~6s. It is a guess, not a tuned value.
- `ENEMY_FIRE_INTERVAL_SEC = 1.6f`, `ENEMY_BULLET_SPEED = 1.4f`, and the `min(3, level/8)+1`
  concurrency cap are the reference's shape with our numbers.
- Fuseball rail-invulnerability (shootable only during the middle 60% of a crossing) is authentic.
  Fuseballs appear from level 11 and a session reached 88, so this *was* played against without
  complaint -- the strongest "probably fine" on this list.
- `WARP_DURATION_SEC = 2.2f` — is it enough time to react during the dive?
- `waveSizeFor(tier) = min(8 + 3*tier, 30)` was invented, not sourced.
- The per-tier `+15%` speed scale, capped at tier 4. Arbitrary.

### 1b. Verification debt

- ~~The 8 instrumented tests have not been run since Phase 17.~~ **Closed in Phase 18** — run and
  green on the emulator, against a substantially changed `GameScreen`.
- **The steering fix has never been confirmed on real 120Hz hardware.** The bug only exists above
  60Hz, so no emulator can demonstrate it fixed — it needs the physical Pixel 10 Pro XL. Still open.
- **Phase 20's four fixes are test-covered but unplayed.** No device was attached for that session,
  so the instrumented suite was not re-run either. The phantom-lane fix is the one that matters
  here: it changes the geometry of six levels (V, steps, U, flat line, W, fan), and "the tests and
  the maths agree" is not the same claim as "the tube looks right on a phone". Load a run at
  level 8, 9, 10, 11, 14 or 15 and steer across the last two lanes — before the fix they were the
  same place on screen. Newly open.

### 2. Remaining reference findings (source: `mwenge/tempest2k` disassembly)

| Finding | Where | Effort |
|---|---|---|
| Flipper **grabs and drags** the player down the tube before the life is lost, rather than an instant loss | `gotu` :11320, `take_me_to_your_leader` :12857 | Moderate — needs a death-animation state in the reducer |
| **Per-level tuning tables** — the reference indexes eight tables by level (climb speeds, spawn periods, flip pauses, wave composition). We use one coarse tier-based speed scale | :8700-8862, :23568-23614, `_nw1`.._nw100 :19184 | Trivial-to-moderate |
| Superzapper awards **normal enemy points**; we pay a flat 50/enemy and flat 100 | :16366 | Trivial |

**Two of our rules are inventions, not spec** — these need a decision, not just code:
`LEVEL_CLEAR_SCORE_PER_LEVEL` (1000×level) and `EXTRA_LIFE_SCORE_THRESHOLD`/`MAX_LIVES` (10k, cap 6).
The reference has **no** level-clear bonus at all, and grants an extra life every 20,000 uncapped.
Ours may well be better for a mobile session; the point is that they were never sourced.

### 3. Unbuilt screens from the published navigation proposal

The five spokes and Pause shipped. Still only mockups in the artifact:

- **Attract mode** — self-playing demo on the title screen.
- **Settings that persist** — currently honest read-only notes; each toggle needs a DataStore key
  plus a small ViewModel (the read-only spokes deliberately have none).
- **Top-ten high score table** — a DataStore schema change; `HighScoresScreen` is already shaped
  for it and says so.

### 4. Phase 14's original polish scope — **done in Phase 18**

`RenderEffect` glow for API 31+, particle bursts on enemy/player death, screen shake, richer warp
visuals. All four landed; see the Phase 18 row.

### 5. Phase 16 stretch goals (spec §19)

- ~~Random shapes beyond level 99~~ — **done in Phase 18** (`LevelFactory.randomWeb`).
- ~~External controller input~~ — **partly done in Phase 18.** D-pad and buttons work. **Analog
  sticks do not**: they arrive as generic `MotionEvent`s rather than key events, so they need either
  `Activity.onGenericMotionEvent` or a `pointerInteropFilter`, neither of which fits the current
  "screens own no Android plumbing" arrangement cleanly. Genuinely open.
- **Hilt migration** — deliberately not done. Manual DI via `GameViewModel.factory` is ~20 lines and
  works; the migration is a large refactor with no user-visible change. Reconsider only if the
  dependency graph grows.
- **OpenGL ES experiment** — deliberately not done. spec §7.1 is explicit that this is only
  justified if device profiling shows Canvas is the bottleneck, and no such profiling has been done.
  Doing it speculatively would be building against the project's own stated rule.
- Invisible levels 65-80 were already done in Phase 15.

### 6. Open-source hygiene — new, since the repo went public

- **No CI.** A GitHub Actions workflow running `./gradlew build` on push/PR is ~20 lines and would
  stop a broken main from ever landing.
- Screenshots in the README are emulator captures; physical-device shots would look better.
- No issue/PR templates, no tagged release, no downloadable APK.

---

## Notes worth not rediscovering

- **Package is `com.carlospinan.tempest.atari`** (renamed from the `com.example.*` placeholder,
  which Google Play rejects outright). DataStore keys its files by package, so that rename reset
  every saved high score -- worth knowing before anyone hunts for "lost" scores. The app label is
  still `Tempest`; note that is Atari's trademark, fine for this demonstration build but it would
  need a distinct name before any public release.

- **`GameScreen` can never be idle.** Its game loop is an endless `withFrameNanos` loop, so any new
  Compose UI test must set `composeTestRule.mainClock.autoAdvance = false` and advance the clock
  explicitly. The default auto-advancing clock hangs and fails with `ComposeNotIdleException`. Both
  existing instrumented test classes do this and are the reference to copy.
- **Don't assert persisted values in instrumented tests.** DataStore survives between runs and
  caches in memory, so deleting its file in `@Before` is not reliable. Assert the contract instead
  (see `TempestNavHostTest.startTapNavigatesToGameWithTheSelectedStartLevel`).
- **The reference disassembly is Tempest 2000 (1994), not the 1981 ROM.** Treat its behaviour as
  evidence and its constants as suspect.
- **Test on a device that isn't a Pixel.** Nineteen phases ran on Pixel hardware and emulators. The
  first install on a Motorola Razr 50 Ultra found four real bugs inside ten minutes: an unscrollable
  menu, invisible system-bar icons in light mode, no portrait lock, and a foldable that recreates
  the Activity mid-run. Different aspect ratio, different OEM skin, different default system theme.
- **`enableEdgeToEdge()` with no arguments follows the *system* theme, not yours.** For a
  single-theme app it will pick the wrong system-bar icon colour on half of all devices. Pass an
  explicit `SystemBarStyle`.
- **Anything driven by `withFrameNanos` must integrate against real `dt`.** The game loop always
  did; `RotaryJoystick` did not until Phase 17, and applied a fixed per-frame rotation instead --
  which silently doubled steering speed on a 120Hz phone. Check any new per-frame code for the same
  mistake; it is invisible on a 60Hz emulator.
- Run both suites before calling anything done: `./gradlew build` (152 JVM tests) **and**
  `./gradlew connectedDebugAndroidTest` (8 instrumented, needs a device).

Everything in `app/`, `spec.md`, `development_plan.md`, `delegation_plan.md`, `tutorial.html` and
this file is committed — `git status` should be clean.

---

## Next action — resume here

**State:** phases 0-20 done, all 21 tutorial chapters written, working tree clean, published
publicly at [cpinan/Tempest-Jetpack-Compose](https://github.com/cpinan/Tempest-Jetpack-Compose)
under MIT with GitHub Pages serving the tutorial, and **released as
[v1.0.0](https://github.com/cpinan/Tempest-Jetpack-Compose/releases/tag/v1.0.0)** — a signed
`10000-1.0.0-release.apk` anyone can sideload. 163 JVM tests green; the 8 instrumented tests were
last run in Phase 19. Installed and running as `com.carlospinan.tempest.atari` on a physical
**Motorola Razr 50 Ultra** (Android 16, 165Hz) as well as the Pixel 8 Pro API 33 emulator.

**Signing key:** `~/keystores/tempest-release.jks`, alias `tempest`, credentials in the git-ignored
`keystore.properties` at the repo root. Lose it and no future build can update an installed v1.0.0.
Back it up with the `keystore-backup` skill alongside this machine's other release keys.

**Real play has happened, and there is real feedback.** The Razr's saved state read
`HIGH SCORE: 7450` / `SKILLSTEP LEVEL: 88`, and the verdict was:

> "so far is good, I think we still need to polish the movements, but for now is ok"

Two things follow from that, and they should not be blurred together:

1. **Movement is the confirmed next piece of work.** It is no longer a guess on a list -- it is the
   one thing a real play session named. What is *not* known is which part: the stick's rate
   (`MAX_DEG_PER_SEC = 240f`), its response curve, the dead zone, the lane-snap accumulator in the
   reducer's `Drag` handler, or the fact that steering is lane-*discrete* while the stick is
   continuous, so a slow push produces no motion at all until a whole lane's worth of angle
   accumulates. That last one is the strongest suspect and has never been questioned since
   Chapter 4.
2. **Everything else is "ok for now"** -- explicitly not "correct". Enemy fire, Fuseball
   vulnerability, warp duration and wave size were all played through without complaint, which is
   weak positive evidence, not a tuning pass.

**Next action, in order:**

1. **Play v1.0.0 on the Razr and look at an open-field level** (8, 9, 10, 11, 14 or 15). Phase 20
   changed the lane count on those six shapes and nothing has confirmed it on hardware. This is
   cheap, and it is the only outstanding claim in the project that a single install settles.
2. **Then ask which part of the movement feels wrong before changing anything.** The four
   candidates below want different fixes and two of them are in different layers. Guessing would
   repeat exactly the mistake Chapter 17 documented -- a plausible number chosen without
   measurement.

### Ask about these specifically

Each is a constant chosen by guess, not measurement. The top two are **new in Phase 17 and have
never been played** — they fixed a genuine frame-rate bug, but the resulting numbers are still
untested by hand. File and line given so the next session can change one thing at a time:

| Question | Constant | Where |
|---|---|---|
| Does the stick turn at the right rate now? (was frame-rate dependent, and twice this on a 120Hz phone) | `MAX_DEG_PER_SEC = 240f` | `RotaryJoystick.kt` |
| Is the response curve right — fine near center, fast at full push? | `responseCurve`, `DEAD_ZONE = 0.08f` | `RotaryJoystick.kt` |
| Are levels 1–8 now too slow, or about right? | `OPENING_SPEED_SCALE = 0.55f`, `FULL_SPEED_LEVEL = 9` | `GameReducer.kt` |
| Is it too hard once enemies start shooting? | `ENEMY_FIRE_INTRO_LEVEL = 3`, `ENEMY_FIRE_INTERVAL_SEC = 1.6f`, `ENEMY_BULLET_SPEED = 1.4f` | `GameReducer.kt`, `GameContract.kt` |
| Do Fuseballs feel unfair? (shootable only mid-crossing — authentic, never played against) | `FUSEBALL_VULNERABLE_FROM/TO = 0.2f/0.8f` | `GameReducer.kt` |
| Is 2.2s enough to react during the warp dive? | `WARP_DURATION_SEC = 2.2f` | `GameContract.kt` |

Also unmeasured: `waveSizeFor(tier) = min(8 + 3*tier, 30)` and the per-tier `+15%` speed scale
(capped at tier 4), both in `GameReducer.kt`.

### If the answer is "balance is fine, do something else"

Work the ranked list in **Remaining** above, in order: outstanding reference findings (Flipper
grab-and-drag death, per-level tuning tables, superzapper scoring) → unbuilt navigation screens
(attract mode, persisting Settings, top-ten scores) → Phase 14's deferred visual polish → Phase 16
stretch goals.

### Before starting anything

Read `README.md` for the architecture rules, then **Remaining** and **Notes worth not
rediscovering** in this file. The notes section will save a wasted afternoon on the Compose test
clock. Then run both suites to confirm a green baseline:

```
./gradlew build                        # 149 JVM tests
./gradlew connectedDebugAndroidTest    # 8 instrumented, needs a device
```
