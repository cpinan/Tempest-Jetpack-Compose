# Progress

Status snapshot for the Tempest Kotlin/Compose project. Companion to `spec.md`,
`development_plan.md`, `delegation_plan.md`, `tutorial.html`. Update this after each phase lands.

**Last updated:** 2026-08-03 · **Repo:** git initialized, 8 commits, builds green
(`./gradlew build` passing) · **Tutorial:** 5/17 chapters written

---

## Done

| Phase | What | Owner | Verified |
|---|---|---|---|
| 0 | Gradle Compose project scaffold: AGP 8.7.2 / Kotlin 2.0.21 / Compose BOM 2024.10.01, minSdk 26 / compileSdk+targetSdk 35, Nav Compose + DataStore + kotlinx-serialization deps wired, 8-package skeleton (`domain`/`data`/`presentation`), vector adaptive launcher icon | Sonnet | `./gradlew build` clean (assembleDebug + assembleRelease + lint + test) |
| 1 | MVI skeleton: `GameContract` (Intent/State/Effect), pure `GameReducer` (zero `android.*` imports, verified), `GameViewModel` (StateFlow + effect Channel, `onIntent()` sole entry point), throwaway `GameScreen`, 2 passing `GameReducerTest` unit tests | Haiku (delegated) | Reviewed diff against constraints, independently re-ran `./gradlew build` before accepting |
| 2 | Navigation shell + Atari UI kit: `Route` sealed interface (Splash/Menu/Game), `TempestNavHost` (sole `NavController` owner), custom zoom/fade transitions, `TempestTheme`/`VectorButton`/`VectorPanel`/`BlinkingText` | Sonnet | Installed + driven on emulator (Pixel 8 Pro API 33): Splash auto-advance, Start→Game with `startLevel`, back-stack behavior at both levels, `grep` confirms zero `NavController` leaks outside `presentation/nav/` |
| 3 | Tube renderer, static: `WebShape` (+ locked `depth` convention doc comment), `LevelFactory.circleWeb(16)`, `TubeRenderer` (Canvas projection + layered-`DrawScope` glow), wired into `GameScreen` as a background layer behind Chapter 1's debug UI | Haiku (delegated) | Reviewed diff, reverted one out-of-scope/unused change (see below), independently rebuilt + installed + screenshotted on-device |
| 4 | Player movement: `StartGame(startLevel)`, `Drag` intent, discrete lane-snap reducer algorithm (wraparound via `Int.mod`, open-web boundary clamp with accumulator reset), drag gesture wired in `GameScreen`, magenta player marker in `TubeRenderer`, 6 reducer tests | Haiku (delegated) | Reviewed diff (clean, matched the specified algorithm exactly), independently rebuilt + installed + ran a real `adb input swipe` — 400px drag landed at lane 8, matching the math exactly (400px × 0.5°/px ÷ 22.5°/lane ≈ 8.9, floored to 8) |

Phase 0/1 tutorial chapters were written *before* implementation and matched the shipped code
exactly. Phases 2-4's chapters were written *after*, from the real (and reviewed/corrected) code.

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

**Current wiring:** `MainActivity` → `TempestTheme { TempestNavHost() }` → Splash→Menu→Game live,
Game screen renders a static glowing 16-sided web behind the debug HUD.

---

## Remaining

| Phase | What | Owner | Notes |
|---|---|---|---|
| 5 | Shooting: fire-rate-limited projectiles | Haiku | |
| 6 | Flipper enemy, collisions, HUD | Haiku | First "actual game" milestone |
| 7 | Spikes, baseline per-lane (not random-single-lane) | Haiku | Corrected rule per spec §2 |
| 8 | Warp transition + second (open) web shape | Haiku | Open-web boundary logic untested until this phase — explicit test required |
| 9 | Game over, high score, SkillStep picker | Haiku | |
| 10 | Superzapper 2-charge rule | Haiku | Corrected rule per spec §2 (not "1/level, reset every 4") |
| 11 | Full enemy roster: Tanker (cargo variants), Spiker, Fuseball, Pulsar | Haiku, 4 sub-delegations | Largest phase — one enemy per agent call |
| 12 | Remaining web shapes toward 16 + palette recoloring | Haiku | |
| 13 | Audio + haptics | Haiku | |
| 14 | Polish pass: glow upgrade, particles, screen shake, fuller warp animation | **Sonnet** | Not delegated — feel isn't checklist-verifiable by a cheap model |
| 15 | Testing pass: backfill reducer/nav coverage | Haiku | |
| 16 | Stretch goals: invisible levels, random shapes post-99, controller input, Hilt, OpenGL ES experiment | à la carte | Only if profiling justifies it (esp. OpenGL ES) |

Tutorial chapters for phases 5–16 exist as placeholder stubs in `tutorial.html`'s sidebar; each
gets written for real once its phase is built and reviewed, per the workflow in `delegation_plan.md` §3.

---

## Next action

Phase 5 (shooting — fire-rate-limited projectiles), delegated to Haiku, not yet started.
