# Tempest — Kotlin / Jetpack Compose

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Compose-BOM%202024.10.01-4285F4.svg)](https://developer.android.com/jetpack/compose)
[![minSdk](https://img.shields.io/badge/minSdk-26-3DDC84.svg)](https://developer.android.com)
[![Release](https://img.shields.io/badge/release-v1.0.0-ff4fc0.svg)](https://github.com/cpinan/Tempest-Jetpack-Compose/releases/latest)

A study rebuild of Atari's **Tempest** (1981) for Android, written in Kotlin with Jetpack Compose.
The tube, the claw, the flipping enemies and the dive between levels are all drawn as vectors on a
`Canvas` and driven by a single pure function.

Open source under the [MIT licence](LICENSE).

## ▶️ Play it

**[Download the APK — v1.0.0](https://github.com/cpinan/Tempest-Jetpack-Compose/releases/latest)**
(`10000-1.0.0-release.apk`, 7.4 MB, Android 8.0+)

Sideloading an APK means allowing installs from your browser or file manager; Android will ask
once. The build is signed with the project's own release key, so a later update installs over it.
It is not on Google Play.

> **Demonstration project.** *Tempest* is Atari's trademark and this is not affiliated with,
> authorized by or endorsed by them. No original Atari code, ROM data or artwork is included here.
> See [`NOTICE.md`](NOTICE.md) and [Credits](#credits).

## 📖 Start with the tutorial

**➡️ [Read it online](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html)**

This repository exists to be *read*, not just run. The tutorial is a 21-chapter course that builds
the whole app from an empty Android Studio project — and every chapter was written from the real,
reviewed code **after** that phase actually shipped, so it documents what happened rather than what
was planned.

That distinction is the whole point. Most tutorials show you the finished path; this one keeps the
wrong turns in, because the wrong turns are where the transferable lessons are:

- **[A control bug you cannot see](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html#phase-17)** — steering that ran at double speed on a 120Hz phone and looked perfect on every emulator, because a `withFrameNanos` callback threw its frame time away.
- **[Where decorative state belongs](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html#phase-18)** — adding particles, screen shake and bloom without putting a single new field in `GameState`.
- **[One unfamiliar phone](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html#phase-19)** — nineteen phases on Pixels and emulators; ten minutes on a Motorola foldable found four real bugs.
- **[Reading a disassembly](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html#phase-16)** — finding the mechanics we had silently invented, and why its *behaviour* was worth copying but its *numbers* were not.
- **[The review before the release](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html#phase-20)** — a lane the game let you steer into that the renderer had nowhere to draw, sitting under 162 green tests because two of them asserted it.

Useful if you want to see MVI hold up under something harder than a list screen, or Compose `Canvas`
pushed past charts and progress bars into a 60-plus-fps game loop.

<details>
<summary><b>All 21 chapters</b></summary>

| # | Chapter | # | Chapter |
|---|---|---|---|
| 00 | Project setup | 09 | Game over, high score, SkillStep |
| 01 | MVI skeleton — no game yet | 10 | Superzapper (2-charge rule) |
| 02 | Navigation shell + Atari UI kit | 11 | Full enemy roster |
| 03 | Tube renderer, static | 12 | Remaining web shapes + recoloring |
| 04 | Player movement — the spinner feel | 13 | Audio & haptics |
| 05 | Shooting | 14 | Polish pass |
| 06 | Flipper enemy, collisions, HUD | 15 | Making it actually look like Tempest |
| 07 | Spikes (baseline, per-lane) | 16 | The tube shoots back |
| 08 | Warp transition + second web shape | 17 | The control bug you can't see |
| | | 18 | Making it feel like something |
| | | 19 | One unfamiliar phone |
| | | 20 | The review before the release |

</details>

_(GitHub renders `.html` as source, so the hosted link above is the readable one; the file
itself is [`tutorial.html`](tutorial.html).)_

---

## Screenshots

Captured on a physical Motorola Razr 50 Ultra, not an emulator.

| Level 1 — circle tube | Title screen |
|---|---|
| ![Gameplay on level 1](docs/screenshots/gameplay-level-1.png) | ![Menu](docs/screenshots/menu.png) |
| The claw (magenta) straddles a whole wedge, Flippers are amber X's, shots are lane-width dashes, and spikes grow out of the far ring | Hub-and-spoke menu with the SkillStep start-level picker |

| Level 88 — sixth colour set, mid-explosion | Enemy codex |
|---|---|
| ![Gameplay on level 88](docs/screenshots/gameplay-level-88.png) | ![Enemy codex](docs/screenshots/enemy-codex.png) |
| The tube recolours every 16 levels. Magenta shards on the left are a real death burst caught mid-flight | In-game reference, generated from the same per-enemy dispatch the reducer scores with |

---

## What's actually built

**Play loop** — Splash → Menu → Game, with Pause, the level warp, Game Over and 3-character
initials entry as overlays rather than navigation destinations.

**The tube** — a pseudo-3D projection with a small far ring near a vanishing point and a large near
rim, joined by lane walls. Depth uses `1/z` foreshortening, so enemies crawl while distant and rush
the last stretch. A lane is a *wedge* between two rim vertices: the claw straddles a whole wedge and
a Flipper is an X drawn across one.

**All 16 arcade geometries**, sampled to a consistent lane count rather than letting a shape's
corner count become its lane count: circle, square, plus, bow-tie, cross, triangle, clover, V,
steps, U, flat line, heart, star, W, fan, figure-8. Ten are closed tubes you can orbit forever; six
are open fields with hard ends that can corner you. The tube recolours every 16 levels, and levels
65–80 render with no web at all.

**Five enemies**, introduced on the arcade's schedule (Flipper 1, Flipper-tanker 3, Spiker 4,
Fuseball 11, Pulsar 17, Fuseball-tanker 33, Pulsar-tanker 41):

| Enemy | Behaviour | Score |
|---|---|---|
| Flipper | Climbs its lane without deviating, then works along the rim toward you. Invulnerable mid-flip. | 150 |
| Spiker | Rides its lane leaving a spike behind. Only one on the field at a time. | 50 |
| Fuseball | Rides lane boundaries; shootable only during the middle 60% of a crossing. | 50 |
| Pulsar | Climbs and electrifies its own lane, synchronised to one shared pulse clock. | 200 |
| Tanker | Slow and harmless itself; splits into two of its cargo when destroyed or at the rim. | 100 |

**Enemies shoot back** — one shared fire timer for the whole enemy side, Flippers and Spikers only,
never from the near part of the tube, and their shots can be shot down by yours.

**The warp is played, not watched** — you dive down the tube keeping full lane control, and spikes
are the only thing that can kill you on the way.

**Feedback that isn't state** — particle bursts on kills and deaths, camera shake on losing a life,
and a real `RenderEffect` bloom on API 31+. All of it is driven by *effect values* the reducer emits,
so nothing decorative lives in `GameState` and a dropped particle can never change a run's outcome.

**Levels don't run out** — past level 99 the tube is generated from a sine-harmonic curve seeded by
the level number alone, so level 137 draws the same shape on every device and in every test.

Plus: superzapper (2 charges/level), SkillStep start-level selection, persisted high score, a
spinner-style joystick, gamepad/keyboard support, sound and haptics.

---

## Architecture

MVI with a genuinely pure core.

```
domain/     ← zero android.* imports, enforced by convention and checked
  engine/     GameReducer  (state, intent) -> (state, effects)
  model/      Enemy, Projectile, EnemyBullet, WebShape
data/       DataStore persistence, ToneGenerator sound
presentation/
  game/       GameScreen, GameViewModel, GameContract, TubeRenderer
  menu/ nav/ splash/ uikit/
```

Three rules the codebase keeps:

- **The reducer is pure.** `GameReducer.reduce(state, intent)` returns the next state plus a list of
  *effect values*. It never plays a sound or touches a `Vibrator`; it names what happened and the UI
  layer decides what that sounds like.
- **Randomness and time are inputs, not calls.** `Tick(frameTimeNanos, randomSeed)` — the reducer
  never calls `Random` or `System.nanoTime()`, which is why every behaviour is exactly testable.
- **Only the nav host owns the `NavController`.** Screens expose callbacks (`onStartGame`,
  `onExitToMenu`, `onBack`); nothing below `TempestNavHost` can navigate.

Gameplay is lane-*index* based and has never known a vertex position, so the entire renderer rewrite
to pseudo-3D — and the 16-shape roster — needed no reducer changes at all.

---

## Build and run

```bash
git clone https://github.com/cpinan/Tempest-Jetpack-Compose.git
cd Tempest-Jetpack-Compose

./gradlew installDebug          # build + install to a connected device
./gradlew build                 # compile, lint, and 163 JVM tests
./gradlew connectedDebugAndroidTest   # 8 instrumented tests (needs a device)
./gradlew assembleRelease       # release APK -> app/build/outputs/apk/release/
```

`assembleRelease` works on a fresh clone and produces an **unsigned** APK: signing is read from a
git-ignored `keystore.properties` at the repo root, and when that file is absent no signing config
is created at all rather than failing configuration. To sign your own build, create one:

```properties
storeFile=/absolute/path/to/your.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Release artefacts are named `<versionCode>-<versionName>-<buildType>.apk`, so a folder of them
sorts and every file states the version code it carries.

Requires JDK 17. `minSdk 26`, `compileSdk`/`targetSdk 35`, AGP 8.7.2, Kotlin 2.0.21,
Compose BOM 2024.10.01.

### Testing note that will bite you

`GameScreen` **can never be idle** — its game loop is an endless `withFrameNanos` loop, so Compose's
auto-advancing test clock never reaches idle and every waiting assertion dies with
`ComposeNotIdleException`. Any new Compose UI test must take the clock:

```kotlin
composeTestRule.mainClock.autoAdvance = false
repeat(30_000 / 16) { composeTestRule.mainClock.advanceTimeBy(16L) }
```

Both existing instrumented test classes do this and are the reference to copy. As a bonus it makes
game progress deterministic instead of a race against wall-clock time.

## Other documentation

| File | What it is |
|---|---|
| [`docs/STATUS.md`](docs/STATUS.md) | **Read this first when picking the project up** — next action, what is in flight, what not to re-try |
| [`CHANGELOG.md`](CHANGELOG.md) | What changed in each release, and what each one still has not verified |
| [`spec.md`](spec.md) | The design spec — rules, scoring, navigation, rendering approach |
| [`development_plan.md`](development_plan.md) | The original phased build order (phases 0–16; 17–19 were scoped from play feedback and are recorded in `progress.md`) |
| [`progress.md`](progress.md) | Status, what each phase actually cost, and the ranked list of deferred work |
| [`delegation_plan.md`](delegation_plan.md) | How phases were split between models, and what got reviewed |

`docs/STATUS.md` is the one to read first when picking this up again. `progress.md` is the longer
archive behind it — what each phase actually cost, a ranked backlog, and a "notes worth not
rediscovering" section.

---

## Known gaps

Recorded honestly rather than quietly:

- **Difficulty is only partly tuned.** Levels 1–8 now run the cast at a deliberately reduced speed
  that ramps to nominal, and steering is frame-rate independent — both from play feedback. Beyond
  that, several constants (`ENEMY_FIRE_INTRO_LEVEL`, wave size, the per-tier speed scale) are still
  guesses rather than measured values.
- **Two scoring rules are inventions**, not sourced from any reference: the 1000×level clear bonus
  and the extra-life threshold/cap.
- **Audio is placeholder** — synthesised `ToneGenerator` tones, not real samples.
- **Settings don't persist yet.** The screen shows honest read-only notes instead of toggles that
  would silently forget themselves.
- **Gamepad analog sticks aren't handled.** The D-pad and buttons work; analog axes arrive as
  generic `MotionEvent`s rather than key events and need separate plumbing.
- **Portrait only.** The tube assumes a vertical vanishing point with the HUD above and controls
  below; landscape is locked out rather than laid out.
- Attract mode and a top-ten score table are unbuilt. See `progress.md`.
- **v1.0.0's four fixes are not device-confirmed.** The Chapter 20 review corrected a phantom lane
  on the six open-field shapes, a duplicated spike rule during the warp, a haptic pattern nothing
  could emit and a superzapper that cleared the field with no particles. All four are covered by
  tests; none has been played on hardware, and the lane fix changes what six levels look like.

---

## Contributing

Issues and pull requests are welcome — particularly on the one thing that can't be settled by
reading code: **balance**. If a level felt unfair, say which level and what killed you; the ranked
list of open questions is at the end of [`progress.md`](progress.md).

If you change gameplay, keep the two rules the codebase runs on: the reducer stays pure, and time
and randomness stay *inputs* rather than calls. Both suites should be green before a PR:

```bash
./gradlew build                       # 163 JVM tests
./gradlew connectedDebugAndroidTest   # 8 instrumented tests
```

---

## Credits

### Atari

*Tempest* was created by **Atari, Inc.** and released in **1981**, designed and programmed by
**Dave Theurer**, with the cabinet's colour vector display built on Atari's Quadrascan hardware.
Every idea this project is built on — the tube seen from its far end, the claw riding the rim, the
Flipper, the Fuseball, the Pulsar, the Spiker and its spikes, the superzapper, the SkillStep
start-level choice, the warp between levels — is theirs.

*Tempest* is a trademark of **Atari Interactive, Inc.** This project is an independent,
non-commercial reimplementation written from scratch for study. It is **not affiliated with,
authorized by, endorsed by or sponsored by Atari**, and contains no original Atari code, ROM data,
artwork or audio. If you want to play the real thing, buy it from Atari. Full statement:
[`NOTICE.md`](NOTICE.md).

### Reference

Enemy behaviour was cross-checked against the [`mwenge/tempest2k`](https://github.com/mwenge/tempest2k)
disassembly — which is *Tempest 2000* (1994), not the 1981 ROM, so its behaviour was treated as
evidence and its tuning constants were not.

### This implementation

Code and tutorial by **[Carlos Piñán](https://github.com/cpinan)**, written with
[Claude Code](https://claude.com/claude-code). Released under the [MIT licence](LICENSE) — the
licence covers this source only, not the trademark above.
