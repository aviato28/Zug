# Zug — Task List

Status: `[ ]` todo · `[~]` in progress · `[x]` done
Model: **H** = Haiku (mechanical), **S** = Sonnet (logic/content). Opus plans only.
Each task should be completable in one agent session. Read `CLAUDE.md` + `docs/spec.md` first.

## Phase 0 — Design (current)
- [x] D1 Mock-up round 1: Today, Lesson, Puzzle, Play, Review, Curriculum map; 3 accent options (S)
- [x] D2 Mock-up round 2: fixes, Today tab, Think-first, training wheels, recap, board options, Me, updater sheet, tablet (S)
- [x] D4 Branding: wordmark, app icon (adaptive + monochrome), splash, type specimen; exported SVGs in `branding/` (S)
- [ ] D3 User: generate release keystore and add 4 GitHub secrets (user, guided)

## Phase 1 — Foundation
- [x] F1 Android project skeleton: Gradle KTS, version catalog, Hilt, Compose, nav with 4 tabs, package layout (S)
- [x] F2 Design system: theme tokens, typography, components (Card, Button, Chip, ProgressRing, BottomSheet) (S)
- [x] F3 `ci.yml`: build, unit tests, lint on push/PR (H)
- [x] F4 `release.yml`: signed APK + GitHub Release when `version.txt` changes on main (S)
- [x] F5 In-app updater: release check, bottom sheet, download, PackageInstaller install (S)
- [x] F6 Room DB + DataStore setup with initial entities (spec §2.11) (H)
- [x] F9 App icon, splash and wordmark from `branding/` into resources (H)
- [x] F7 ChessBoard composable: render, tap/drag, legal dots, highlights, arrows, promotion, flip, animation (S)
- [x] F8 Game model wrapper over chesslib (state, SAN history, undo, result detection, PGN) + tests (S)
- **Milestone M1: v0.1.0, installable app with a board you can move pieces on, self-updating**

## Phase 2 — Play
- [x] P1 Stockfish integration: CI fetch of the armv8 binary into jniLibs, `EngineService` UCI wrapper + tests (S)
- [x] P2 Bot levels 1–10 (spec §2.4) (S)
- [x] P3 Play setup screen + game screen (clocks, takeback, hint, resign, result sheet) (S)
- [x] P7 Training wheels (hanging-piece warning), move confirmation, material balance (S)
- [x] P4 Game persistence + history list + PGN export (H)
- [x] P5 Analysis worker: per-ply eval, classification, personal-puzzle extraction (S)
- [x] P6 Review screen: eval graph, move list with badges, key moments, retry-from-here (S)
- **Milestone M2: v0.2.0, play the engine and review games**

## Phase 3 — Train
- [x] T1 `tools/build_puzzles.py` + CI caching → `puzzles.db` asset (S)
- [x] T2 Puzzle screen: solve flow, wrong-move feedback, hint, solution playback (S)
- [x] T3 Glicko-2 puzzle rating + puzzle selection by rating/theme (S)
- [x] T4 Spaced-repetition engine (SM-2) + Review queue screen (S)
- [x] T5 Themed puzzle browser (H)
- [x] T6 Think-first (CCT) prompts with fading frequency (S)
- [x] T7 Puzzle sprint (3-min timed) (H)
- **Milestone M3: v0.3.0, puzzles + review queue**

## Phase 4 — Learn
- [ ] C1 Lesson JSON schema + `docs/lesson-format.md` + content validation test (S)
- [ ] C2 Lesson player (text, demo, move, quiz steps) (S)
- [ ] C3 Curriculum map screen + progress (H)
- [ ] C4 Onboarding: welcome, check-in quiz, optional API key (S)
- [ ] C5 Content: Stage 0 lessons (S)
- [ ] C6 Content: Stage 1 lessons (S)
- [ ] C7 Content: Stage 2 lessons (S)
- [ ] C8 Today screen: session builder (Review → Learn → Drill), Quick 10, streak, weekly recap card (S)
- **Milestone M4: v0.4.0, full daily loop for stages 0–2**

## Phase 5 — Coach
- [ ] A1 Secure key storage + Settings entry + connection test (S)
- [ ] A2 Coach client (Messages API, caching, grounded prompts) + offline template fallback (S)
- [ ] A3 "Why?" in review/puzzles/lessons + post-game summary (S)
- **Milestone M5: v0.5.0**

## Phase 6 — Depth
- [ ] X1 Opening trainer + repertoire builder (openings.json) (S)
- [ ] X2 Endgame drills vs engine (S)
- [ ] X8 Tablet/landscape layouts (S)
- [ ] X3 Me screen: stats, per-theme accuracy, charts (S)
- [ ] X4 Content: Stages 3–4 (S)
- [ ] X5 Board vision drills (H)
- [ ] X6 Daily reminder notification (H)
- [ ] X7 Lichess game import (optional) (S)
- **Milestone M6: v1.0.0**

## Release plan
The updater ships every milestone build to the phone as soon as it's ready, so features can be tried early. v1.0.0 = everything above.

## Ideas
- Add cburnett pieces credit (CC BY-SA 3.0, Colin M.L. Burnett) to ATTRIBUTION.md when pieces are added (F7)
- (done) Review: support games starting from a FEN header (needed for 'Retry from here' games) (P5 follow-up)
- Review: move numbering is off for games where Black moves first (FEN starts)
