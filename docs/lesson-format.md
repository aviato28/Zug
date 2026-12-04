# Lesson format (contract between content and code)

All lesson content lives in `app/src/main/assets/lessons/`. Moves are always **UCI** (`e2e4`, `e7e8q`). FENs are full 6-field FENs.

## curriculum.json
```json
{
  "stages": [
    { "stage": 0, "title": "Foundations", "units": ["special-moves", "mate-vs-stalemate", "basic-mates", "piece-values"] },
    { "stage": 1, "title": "Beginner", "units": ["hanging-pieces", "attackers-defenders", "opening-principles", "forks", "pins", "skewers", "mate-in-one"] },
    { "stage": 2, "title": "Improver", "units": ["discovered-attacks", "double-check", "deflection-decoy", "removing-defender", "mating-nets", "king-pawn-endgames", "first-repertoire"] }
  ]
}
```
Stages 3–4 are added later. A unit id maps to the file `s<stage>/<unit-id>.json`.

## Unit file `s<stage>/<unit-id>.json`
```json
{
  "id": "forks",
  "stage": 1,
  "title": "Forks",
  "summary": "One piece, two targets.",
  "drillThemes": ["fork"],
  "lessons": [ { ...lesson... } ]
}
```
- `drillThemes`: Lichess puzzle theme keys used for the Drill block after this unit's lessons. It may be empty, for example for opening units.
- Each unit has 3–6 lessons.

## Lesson
```json
{
  "id": "forks-knight",
  "title": "The knight fork",
  "minutes": 5,
  "steps": [ ...steps... ]
}
```
- Lesson ids are globally unique, `<unit-id>-<slug>`.
- A lesson has 4–10 steps and takes 3–8 minutes.

## Steps
Every step has `type` and `text`: 1–3 short sentences, plain English, encouraging, no jargon without explaining it. Board steps have `fen` and an optional `orientation` (`"white"`/`"black"`, default: the side to move).

| type | fields | behaviour |
|---|---|---|
| `text` | `text` | Text only, Next button. Use sparingly. |
| `demo` | `fen`, `moves` (UCI list, may be empty), `arrows` ([from,to] pairs), `highlights` (squares), `text` | Shows the position, auto-plays `moves` one by one (~900 ms each), and draws arrows/highlights on the final position. Next button. |
| `move` | `fen`, `line` (UCI list: user move, reply, user move, …), `accept` (optional list of alternative first moves that are equally correct), `hint`, `success`, `text` | The user must play `line[0]` (or any move in `accept`). Then the reply auto-plays and the user plays the next move, and so on. A wrong move shakes the board and shows `hint` after the 2nd miss. After 3 misses the solution plays. Finishing shows `success`. |
| `quiz` | `fen` (optional), `question`, `options` (2–4 strings), `answer` (index), `explain`, `text` (optional) | Multiple choice. A wrong answer shows `explain`; the user then continues. |

**Rules for content** (enforced by `tools/validate_lessons.py` and the Kotlin `LessonContentTest`):
- Every FEN is valid and legal. Every move in `moves`/`line`/`accept` is legal in sequence.
- In `move` steps, the user's moves must be genuinely best (or co-best) in the position. If the text claims "mate", the line must end in checkmate. If it claims a material win, it must win material.
- Arrows and highlights use valid squares. `answer` is in range.
- Each lesson includes at least two `move` steps, because users learn by doing.
- Write originally. Don't copy book or website text.

## Check-in quiz `checkin.json`
```json
{ "questions": [ { "unit": "special-moves", "step": { ...a move or quiz step... } } ] }
```
- 8–12 questions. Getting every question for a unit right marks that unit's lessons complete during onboarding.

## Code API (implemented in `core/learn`)
- `CurriculumRepository`:
  - `curriculum(): Curriculum` (stages → units → lessons, parsed and cached)
  - `lesson(id): Lesson?`
  - `unit(id): Unit?`
  - `observeProgress(): Flow<Map<String, LessonState>>` (NotStarted/Done)
  - `markDone(lessonId)`
  - `markUnitDone(unitId)`
  - `nextLesson(): Lesson?`: the first not-done lesson in curriculum order
  - `unitOf(lessonId): Unit`
- Navigation:
  - route `lesson/{lessonId}` → `LessonScreen(lessonId, onFinish: () -> Unit, onBack: () -> Unit)`
  - route `learn` → curriculum map
