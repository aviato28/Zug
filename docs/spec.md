# Zug — Product & Technical Spec

Zug is a personal Android chess trainer that takes a near-beginner (knows how the pieces move, check, mate) to a strong club level. Offline-first, minimal design, in-app updates. Open source (GPL-3.0, required by Stockfish).

---

## 1. Product

### 1.1 Learning model
Core loop: **Learn → Drill → Play → Review**, glued together by spaced repetition.

1. **Learn**: a short interactive lesson (3–8 min) where the user makes moves on the board, not just reads.
2. **Drill**: puzzles on the lesson's theme.
3. **Play**: games against the engine, set just above the user's level.
4. **Review**: engine analysis of each game. The user's blunders and missed tactics become personal puzzles in the spaced-repetition queue.

### 1.2 Daily session ("Today")
Default 30 min, with a "Quick 10" option. The app builds the session automatically; the user just taps Start.

| Block | Default | Quick 10 |
|---|---|---|
| Review (due spaced-repetition items) | 5 min | 3 min |
| Learn (next lesson) | 10 min | — |
| Drill (themed puzzles) | 15 min | 7 min |
| Play + review | suggested 3×/week, 15+10 | — |

Streak = days with at least a Quick 10 completed. No guilt mechanics, no push spam (one optional daily reminder).

### 1.3 Curriculum
Onboarding has a 5-minute **check-in quiz** (castling, en passant, promotion, stalemate, Q+K and R+K mates). Passed topics are marked complete.

| Stage | Units (each unit = 3–6 lessons + drill set) |
|---|---|
| 0 Foundations | Special moves · Stalemate vs mate · Basic mates (Q, R, 2R) · Piece values |
| 1 Beginner | Don't hang pieces · Counting attackers/defenders · Opening principles · Forks · Pins · Skewers · Mate in 1 patterns |
| 2 Improver | Discovered attacks · Double check · Deflection/decoy · Removing the defender · Back-rank & common mating nets · K+P endgames (opposition, square rule) · First repertoire (1 white opening, 2 black defences) |
| 3 Intermediate | Pawn structures · Good/bad pieces · Outposts · Open files · Planning · Rook endgames (Lucena, Philidor) · Calculation basics · Repertoire depth |
| 4 Advanced | Prophylaxis · Positional sacrifices · Initiative · Complex endgames · Annotated master games |

Lessons are authored by us (no copied book or website text), stored as JSON, and validated by unit tests (every move legal, every position valid).

### 1.4 Feature list

**Learn**
- Curriculum map (stages → units → lessons) with progress state
- Lesson player. Step types: `text`, `demo` (auto-played moves with arrows and highlights), `move` (user must find the move, with hint and retry), `quiz` (multiple choice on a position)

**Train**
- **Review queue**: spaced repetition over puzzles, own-mistake puzzles and opening lines
- **Themed puzzles**: pick a theme, rated by puzzle rating
- **Endgame drills**: convert a won position vs Stockfish (or hold a draw)
- **Opening trainer**: quiz the user's repertoire move by move (spaced repetition)
- **Board vision**: name-the-square, knight routes, blindfold mini-puzzles (later phase)

**Play**
- Vs engine: strength levels 1–10 (see §2.4), colour choice, time controls (none, 10+5, 15+10, 30+0)
- Takebacks and hints toggle (off in "rated" mode)
- Post-game review: eval graph, per-move classification (best / good / inaccuracy / mistake / blunder), key moments, "retry from here", AI coach summary

**Habit & safety features**
- **Think first (CCT)**: in early puzzles, the app sometimes asks "What does your opponent threaten?" or "List checks/captures" before you can move. Frequency fades as accuracy rises.
- **Training wheels** (levels 1–5, toggle): warns when your move hangs a piece ("Your knight on f3 is undefended. Play it anyway?"). Turns off automatically once you play well enough.
- **Move confirmation** toggle for slow games.
- **Own-game puzzles** carry a "From your game vs Bot L3" tag.
- **Weekly recap** card on Today: puzzles solved, accuracy trend, weakest theme, next week's focus.
- **Puzzle sprint**: 3-minute timed run.
- **Material balance** (captured pieces + score) on the play screen.

**Coach (AI, optional, needs internet + API key)**
- "Why?" button on any move in review, lesson or puzzle → short explanation (Haiku)
- Post-game summary: 3 lessons from this game (Sonnet)
- Offline fallback: template explanations from engine data ("Nf6 hangs the knight to Bxf6", "missed mate in 2")

**Me**
- Puzzle rating (Glicko-2), estimated play rating, streak, time trained, per-theme accuracy
- Game history (PGN export)
- Settings: AI coach key, board and piece theme, sound, haptics, daily reminder, check for updates, about/licences

**Online-only extras**
- In-app updater
- AI coach
- Optional extra puzzle packs
- Later phase: Lichess game import for review

### 1.5 Non-goals (v1)
Online multiplayer, accounts or cloud sync, ads, iOS.

---

## 2. Technical

### 2.1 Stack
- Kotlin, Jetpack Compose, Material 3 (heavily customised to our design tokens)
- minSdk 30 (Android 11), target and compile SDK = latest stable
- Single `:app` module, packages by feature (`learn`, `train`, `play`, `review`, `coach`, `me`, `update`, `core/*`)
- MVVM + unidirectional state (ViewModel exposes `StateFlow<UiState>`)
- Hilt (DI), Room (DB), DataStore (prefs), Navigation Compose, kotlinx.serialization, OkHttp
- Chess rules: **chesslib** (bhlangonijr, Apache-2.0): move gen, FEN, SAN, PGN
- Tests: JUnit + Turbine for ViewModels; content validation tests over `assets/`

### 2.2 Board component
A custom Compose `ChessBoard` with:
- tap-tap and drag moves
- legal-move dots, last-move and check highlights
- arrows and square highlights (for lessons and review)
- promotion picker, flip, coordinates
- move animation (~150 ms)

Pieces are SVG vector drawables; the default set must be free-licensed (e.g. cburnett, CC BY-SA, with attribution in About).

### 2.3 Engine
- Stockfish (latest release), official **Android armv8** binary downloaded in CI and placed in `jniLibs/arm64-v8a/libstockfish.so`, so it extracts to `nativeLibraryDir` and is executable
- Run with `ProcessBuilder`; talk UCI over stdin/stdout from one `EngineService` (coroutine-based, single instance, cancellable `go` calls)
- APK size: the bundled NNUE net makes the binary large (~80 MB). Accepted. Fallback if it's a problem: a release with a smaller net.

### 2.4 Bot strength levels
| Level | Approx. rating | Method |
|---|---|---|
| 1–3 | 400–900 | Stockfish MultiPV 5–8 at low depth. Pick moves with weighted randomness, plus a set blunder probability (level-tuned) |
| 4–10 | 1000–2400 | `UCI_LimitStrength` + `UCI_Elo` (min ~1320; levels 4–5 also use the MultiPV-noise method) |

Bot "thinks" 0.5–2 s, randomised, so it feels human.

### 2.5 Analysis & move classification
- Review runs Stockfish at fixed depth (~16–18) per ply in the background
- Win-chance drop (Lichess-style formula from centipawns) → classification:
  - inaccuracy ≥ 10%
  - mistake ≥ 20%
  - blunder ≥ 30%
- Mistakes and blunders become `PersonalPuzzle` rows (FEN before the move, best line as solution)

### 2.6 Content data
- **Puzzles**: Lichess puzzle DB (CC0)
  - `tools/build_puzzles.py` filters (popularity > 80, plays > 500) and stratifies ~150k puzzles across rating 400–2400 and themes into a prepackaged SQLite `assets/puzzles.db`
  - Generated in CI (cached), not committed
- **Openings**: lichess-org/chess-openings TSVs (CC0) → `assets/openings.json` (ECO, name, moves). The repertoire is a curated subset.
- **Lessons**: `assets/lessons/<stage>/<unit>.json`. Schema in `docs/lesson-format.md` (task C1).

### 2.7 Spaced repetition & ratings
- Spaced repetition: SM-2 variant over `ReviewItem(type, refId, ease, interval, due)`. Types: puzzle, personal puzzle, opening line, lesson-checkpoint.
- Puzzle rating: Glicko-2 vs Lichess puzzle ratings. New puzzles served at about the user's rating ±100.
- Play rating estimate: Elo update vs bot level rating.

### 2.8 AI coach
- Anthropic Messages API, direct from the app (OkHttp), user's key
- Key entered in Settings, stored encrypted using an Android Keystore-backed key. Never logged, never in the repo.
- Models: `claude-haiku-5-5` for per-move "why", `claude-sonnet-5-5` for game summaries. Prompt caching on the system prompt.
- Prompts are grounded with engine facts (FEN, played move, best move, eval swing, PV in SAN) to avoid hallucinated chess. The model explains the facts; it does not calculate.
- Build agents must load the `claude-api` skill before implementing this.

### 2.9 In-app updater
- Source: GitHub Releases of `aviato28/zug` (public, no auth)
- On launch (max once per 6 h) and from Settings: fetch latest release, compare tag `vX.Y.Z` with `BuildConfig.VERSION_NAME`
- If newer: a bottom sheet with the changelog (release body) and an Update button
  - Downloads `zug-X.Y.Z.apk` with progress
  - Installs via `PackageInstaller` session
  - Needs `REQUEST_INSTALL_PACKAGES`; guides the user to "Install unknown apps" the first time
- Release signing key must never change. It is stored in GitHub secrets.

### 2.10 CI/CD (GitHub Actions)
- `ci.yml` (push and PR): build debug, unit tests, lint
- `release.yml` (on push to main that changes `version.txt`; notes from `docs/release-notes/<ver>.md`; the workflow creates the tag + release):
  - build puzzles DB (cached) and fetch Stockfish
  - assemble a signed release APK
  - create a GitHub Release with the APK and changelog
- `versionCode` derived from version (`major*10000 + minor*100 + patch`)
- Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`

### 2.11 Data model (Room, initial)
- `LessonProgress(lessonId, state, completedAt)`
- `PuzzleAttempt(puzzleId, solved, timeMs, at)`
- `ReviewItem(id, type, refId, ease, intervalDays, dueAt, lapses)`
- `Game(id, pgn, result, botLevel, color, timeControl, playedAt, analysed)`
- `MoveAnalysis(gameId, ply, evalCp, bestMoveUci, classification)`
- `PersonalPuzzle(id, gameId, ply, fen, solutionUci)`
- `RatingState(kind, rating, rd, vol)`
- `DailyLog(date, minutes, blocksDone)`

---

## 3. Design language
- **Minimal, sleek, clean**: content first, almost no chrome, generous spacing, one accent colour.
- **Dark only for v1** (lime has poor contrast on light backgrounds). Tokens are named semantically so a light theme can be added later. Tokens:
  - background `#0E0E10`
  - surface `#17171B`
  - surface-2 `#202026`
  - text `#EDEDEF`
  - muted `#8A8A93`
  - hairline `#2A2A31`
- **Accent**: Lime `#C6F432` (locked), with dark text `#0E0E10` on lime fills. Use it sparingly: one lime primary action per screen, everything else greyscale.
- **Semantic colours**: good `#3DDC84`, inaccuracy `#F5C542`, mistake `#FF9F43`, blunder `#FF5C5C`
- **Board**: muted neutral squares (light `#CFCFD4` / dark `#7D7D88` default), with highlights in accent at ~35% alpha
- **Type**: Inter (UI) and JetBrains Mono (ratings, clocks, numbers). Sizes 12/14/16/20/28/40.
- **Shape**: 16 dp cards, 12 dp buttons, no shadows; elevation is shown by surface tone only
- **Motion**: 150–200 ms ease-out, subtle haptic tick on moves and captures
- **Navigation**: bottom bar with 4 tabs (Today · Learn · Train · Play). Me (stats + settings) is reached from an avatar in the top-right.
- **Layout**: on phones the board goes edge to edge. Tablets and landscape: board on the left, panel on the right.
- **Branding**: the name comes from *zugzwang*. Lowercase "zug" wordmark; app icon is a single lime square on black (adaptive + monochrome themed icon); matching splash screen. Final assets come from mock-up round 2.
- **User name**: entered during onboarding, used in the greeting (default for the owner: Naman).
- **Icons**: Material Symbols Outlined, 1.5 px feel
