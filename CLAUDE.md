# Zug — agent instructions

Android chess trainer. Read `docs/spec.md` (what and how) and `docs/tasks.md` (task list) before starting.

## Rules
- Do only the task you were given (task id from `docs/tasks.md`). Mark it `[x]` when done. Don't expand scope; note ideas at the bottom of `docs/tasks.md` under "Ideas".
- Kotlin + Compose, MVVM, Hilt, Room. Follow spec §2. minSdk 30.
- Use the design tokens in `ui/theme`. No hard-coded colours or sizes in screens.
- Never commit secrets, keystores or API keys. The AI coach key lives only in on-device encrypted storage.
- Don't run full release builds locally. CI builds APKs. Locally, run unit tests and `assembleDebug` at most.
- Lesson/content changes must pass the content validation tests.
- Keep commits small; message format: `<task-id>: <summary>`.
- License: GPL-3.0. Third-party assets need attribution in `ATTRIBUTION.md`.
