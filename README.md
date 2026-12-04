# Zug

Zug is a personal Android chess trainer that takes a near-beginner to strong club level. It is offline-first, dark-only and minimal, with interactive lessons, puzzles with spaced repetition, games against Stockfish and post-game review. The name comes from *zugzwang*.

- Kotlin, Jetpack Compose, MVVM, Hilt, Room. minSdk 30.
- Docs: [`docs/spec.md`](docs/spec.md) (product and technical spec), [`docs/tasks.md`](docs/tasks.md) (task list).
- Build: `./gradlew assembleDebug testDebugUnitTest lintDebug` (needs the Android SDK; set `sdk.dir` in `local.properties`).
- Licence: GPL-3.0. Third-party assets are credited in [`ATTRIBUTION.md`](ATTRIBUTION.md).
