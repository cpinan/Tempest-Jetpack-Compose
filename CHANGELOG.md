# Changelog

All notable changes to this project are recorded here. Format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Version codes are derived from the name — `MAJOR*10000 + MINOR*100 + PATCH`, so `1.0.0` is `10000`.

This file starts at the first public release. The twenty phases that built the app before it are
documented per-phase in [`progress.md`](progress.md), and narratively in the 21-chapter
[tutorial](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html).

## [Unreleased]

Nothing yet.

## [1.0.0] — 2026-08-31

First public release. A signed `10000-1.0.0-release.apk` (7.4 MB, Android 8.0+ / API 26),
downloadable from [the release page](https://github.com/cpinan/Tempest-Jetpack-Compose/releases/tag/v1.0.0).

Not on Google Play.

### Added

- **Release signing** read from a git-ignored `keystore.properties` pointing at a keystore held
  outside the repository. When that file is absent no signing config is created at all, so the
  release variant builds *unsigned* rather than failing configuration — a fresh clone can build
  every variant without owning the key.
- **Deterministic artefact naming**: `<versionCode>-<versionName>-<buildType>.apk`. Gradle's
  default `app-release.apk` is identical for every build ever made, and the version code — the one
  value that must be correct and may only ever increase — is the one thing that name does not carry.
- `./gradlew assembleRelease` documented in the README, including how to sign your own build.
- **Tutorial Chapter 20, "The review before the release"** — the four defects below, why 162 green
  tests did not catch the first of them, and the release plumbing itself.
- `<monochrome>` layer on the adaptive launcher icon, so it participates in Android 13's themed
  icons.
- Particle bursts on superzapper kills. Every other kill in the game emitted a
  `GameEffect.Burst`; the superzapper cleared the entire field and emitted nothing, so enemies
  vanished between frames.

### Fixed

- **A lane the renderer had nowhere to draw.** The renderer draws lane `i` as the wedge between
  vertex `i` and vertex `i+1`, while the domain took its lane count from `vertices.size` — true
  only on a closed web, since an open run of *n* vertices bounds *n−1* wedges, not *n*. On all six
  open-field shapes (V, steps, U, flat line, W, fan) the game therefore had one lane more than
  there was geometry for: the last two lanes rendered as the same place on screen, steering between
  them moved nothing, and an enemy on the phantom lane drew directly on top of one on the real
  lane. Lane count is now derived from the topology by `WebShape.laneCount`, read by both the
  reducer and the renderer, and `LevelFactory.outlineWeb` samples an open outline at `lanes + 1`
  vertices so its `lanes` parameter means lanes in both topologies.
- **Two rules for one hazard.** Spike death moved into the warp dive in Chapter 16, but the rim
  rule from Chapter 7 was never gated on game status, so both ran during a warp. Steering onto a
  spiked lane mid-dive killed on *lane entry* at depth 0.99 — above the spike, on a line the player
  might still have cleared, and on a different threshold (`>= 0.95`) than the dive's own test (any
  length at all). The rim rule now applies only while `status == Playing`.
- **A haptic pattern nothing could emit.** `HapticPattern.Zapper`'s only reference in the codebase
  was the `when` branch mapping it to a duration; the zapper's buzz was hand-rolled at the call
  site with a duplicated constant. The reducer now emits it, and the UI no longer special-cases it.
- Two per-frame `mutableStateOf` calls on primitives in `MenuScreen`, which boxed on every write
  during a drag, are now `mutableIntStateOf` / `mutableFloatStateOf`.
- `TubeRenderer`'s `modifier` parameter is now the first optional parameter, per the Compose API
  guideline.

### Changed

- `versionCode` `1` → `10000`, `versionName` `"0.1"` → `"1.0.0"`.
- `mipmap-anydpi-v26` → `mipmap-anydpi`; the `-v26` qualifier has been redundant since `minSdk`
  became 26.
- Two open-web movement tests were asserting the phantom lane as correct — a four-vertex fixture
  commented *"4 lanes"* — which is why the suite stayed green. They now assert the invariant
  directly: every lane the reducer admits has a wedge of its own, across every shape the game can
  produce.
- R8 remains deliberately off (`isMinifyEnabled = false`). This repository is read at least as much
  as it is run, the tutorial quotes these classes by name, and a stack trace from a released build
  should name the real one.

### Removed

- `LevelFactory.starWeb` and `LevelFactory.openArcWeb`, superseded by `outlineWeb` in Chapter 12
  and referenced by no shape in the roster since — but kept compiling by four passing tests.
  Coverage of code the game never runs reads exactly like coverage of code it does.

### Known gaps

- **None of the four fixes above has been confirmed by playing it on hardware**, and the 8
  instrumented tests were not re-run — no device was attached for that session. The lane fix in
  particular changes what six levels look like, and that claim rests on the 163 JVM tests and the
  geometry alone.
- Balance is only partly tuned; several constants remain guesses rather than measured values.
- Audio is placeholder `ToneGenerator` tones, not samples.
- Settings are read-only notes rather than persisted toggles.
- Gamepad analog sticks are not read; the D-pad and buttons are.
- Portrait only.

[Unreleased]: https://github.com/cpinan/Tempest-Jetpack-Compose/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/cpinan/Tempest-Jetpack-Compose/releases/tag/v1.0.0
