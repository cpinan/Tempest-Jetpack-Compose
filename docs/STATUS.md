# STATUS — Tempest (Kotlin / Jetpack Compose)

_Last updated: 2026-08-31 · branch `main` · 0 uncommitted files_

## Next action

Install v1.0.0 on the Razr and steer across the last two lanes of an open-field level (8, 9, 10,
11, 14 or 15) — before this release they were the same place on screen, and nothing has confirmed
the fix on hardware.

## State

- **Released.** [v1.0.0](https://github.com/cpinan/Tempest-Jetpack-Compose/releases/tag/v1.0.0) is
  public: signed `10000-1.0.0-release.apk`, 7.4 MB, Android 8.0+. Not on Play, and not intended for
  it.
- **Playable and feature-complete against the spec.** All 16 arcade geometries, five enemies on the
  arcade's introduction schedule, enemy fire, playable warp dive, superzapper, SkillStep, persisted
  high score, particles/shake/bloom, gamepad and keyboard.
- **163 JVM tests green.** The 8 instrumented tests have not been run since Phase 19 — no device
  has been attached since.
- **21 tutorial chapters written**, served at
  [cpinan.github.io/Tempest-Jetpack-Compose](https://cpinan.github.io/Tempest-Jetpack-Compose/tutorial.html).
- **Deliberately not built:** persisted Settings toggles, top-ten score table, attract mode,
  gamepad analog sticks, landscape, real audio samples (placeholder `ToneGenerator` tones).
- **Balance is only partly tuned.** Opening-level speed ramp and frame-rate-independent steering
  came from play feedback; the rest of the constants are still guesses. The ranked list of which
  ones is at the end of `progress.md`.

## In flight

Nothing in flight — working tree clean, everything pushed.

Two loose ends that are not code:

- **`v1.0.0` tag is two commits behind `main`.** It sits at `b2b2172`; `progress.md` and
  `CHANGELOG.md` landed after it. Both are docs-only so the published APK still matches the tag's
  tree, but `git checkout v1.0.0` will not contain `CHANGELOG.md`. Retag or leave — a decision, not
  a defect.
- **Signing key has no backup.** `~/keystores/tempest-release.jks`, alias `tempest`, credentials in
  the git-ignored `keystore.properties` at the repo root. Lose it and no future build can update an
  installed v1.0.0. The `keystore-backup` skill stages it alongside this machine's other release
  keys.

## Verify

```bash
./gradlew build                       # compile, lint, 163 JVM tests
./gradlew connectedDebugAndroidTest   # 8 instrumented tests, needs a device
```

## Open questions

- **Which part of the movement feels wrong?** A play session on 2026-08-04 said "we still need to
  polish the movements" without naming which part. Four candidates in different layers —
  `MAX_DEG_PER_SEC = 240f` and the response curve in `RotaryJoystick.kt`, the dead zone, and the
  lane-*discrete* snap in the reducer's `Drag` handler (strongest suspect, unquestioned since
  Chapter 4). Ask before changing anything; guessing repeats the Chapter 17 mistake.
- **No `tools/verify.sh` exists.** The Gradle commands above are the whole verification story.
- Nothing is blocked on a third party. No store review, no key approval, no quota.

## Do not redo

- **Do not treat `web.vertices.size` as the lane count.** It is only correct on closed webs. Use
  `WebShape.laneCount`, which derives it from the topology. This was a real bug on six levels for
  eight chapters (Chapter 20).
- **Do not assert lane counts on `vertices.size` in tests.** Two tests did, which is precisely why
  162 green tests missed the bug above. Assert the invariant — every lane has a wedge.
- **Do not use `signingConfigs.getByName("release")`** in `app/build.gradle.kts`. It is
  `findByName`, deliberately: without `keystore.properties` the release variant must build unsigned
  rather than fail configuration, so a fresh clone can build every variant without owning the key.
- **Do not enable R8.** `isMinifyEnabled = false` is a decision, not an oversight — the tutorial
  quotes these classes by name and released stack traces should too.
- **Do not use `SystemBarStyle.auto`** (Chapter 19). This app is single-theme dark; `auto` picks
  icon colour from the *system* theme and draws dark-on-black on any phone in light mode.
- **Do not add a fixed `delay()` game loop or a per-frame steering constant** (Chapter 17). Time is
  an input: `withFrameNanos` → real `dt`, or steering speed becomes a function of refresh rate.
- **A suspected "multiple DataStore instances for one file" crash is not a bug.** Several screens
  each construct `HighScoreDataStoreImpl`, but the `by preferencesDataStore` Context delegate is a
  correct per-Context singleton. Verified in Chapter 19; do not re-investigate.
- **Do not create a second handoff file.** This is the one. `progress.md` is the per-phase archive
  and the ranked backlog; it points here for "what next".
