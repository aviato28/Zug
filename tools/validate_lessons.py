#!/usr/bin/env python3
"""Validate Zug lesson content against docs/lesson-format.md.

Usage:  tools/validate_lessons.py [--lessons DIR] [--depth 18] [--tol 30] [--no-engine]
                                  [--stockfish PATH]

Needs `pip install chess`. Engine checks need Stockfish (PATH or /usr/games/stockfish);
without it they are skipped with a warning. Dev tool, not run in CI.
Exits non-zero if any error is found.
"""
import argparse
import json
import re
import shutil
import sys
from pathlib import Path

import chess
import chess.engine

ROOT = Path(__file__).resolve().parent.parent
VALUES = {chess.PAWN: 1, chess.KNIGHT: 3, chess.BISHOP: 3, chess.ROOK: 5, chess.QUEEN: 9}
STEP_TYPES = {"text", "demo", "move", "quiz"}
MATE_RE = re.compile(r"\b(checkmate|mate|mates)\b", re.I)
WIN_RE = re.compile(
    r"\b(win|wins|winning|grab|grabs)\b[^.!?]*\b(pawn|knight|bishop|rook|queen|piece|material|exchange)\b",
    re.I)

errors, warnings = [], []


def err(where, msg):
    errors.append(f"ERROR {where}: {msg}")


def warn(where, msg):
    warnings.append(f"WARN  {where}: {msg}")


def material(board, color):
    return sum(VALUES.get(p.piece_type, 0) for p in board.piece_map().values() if p.color == color)


class Engine:
    def __init__(self, path, depth, tol):
        self.depth = depth
        self.tol = tol
        self.cache = {}
        self.eng = chess.engine.SimpleEngine.popen_uci(path) if path else None
        if self.eng:
            try:
                self.eng.configure({"Hash": 128})
            except Exception:
                pass

    def score(self, board, move=None):
        """Centipawns from the side to move's view (mate -> +-100000-ply)."""
        key = (board.fen(), move.uci() if move else None)
        if key not in self.cache:
            kw = {"root_moves": [move]} if move else {}
            info = self.eng.analyse(board, chess.engine.Limit(depth=self.depth), **kw)
            self.cache[key] = info["score"].pov(board.turn).score(mate_score=100000)
        return self.cache[key]

    def close(self):
        if self.eng:
            self.eng.quit()


def parse_fen(where, fen):
    if not isinstance(fen, str) or len(fen.split()) != 6:
        err(where, f"FEN must have 6 fields: {fen!r}")
        return None
    try:
        b = chess.Board(fen)
    except ValueError as e:
        err(where, f"bad FEN {fen!r}: {e}")
        return None
    st = b.status()
    if st != chess.STATUS_VALID:
        err(where, f"illegal position {fen!r}: {st!r}")
        return None
    return b


def play(where, board, moves, label):
    """Play UCI moves on a copy; return the final board or None."""
    b = board.copy()
    for i, u in enumerate(moves):
        try:
            m = chess.Move.from_uci(u)
        except ValueError:
            err(where, f"{label}[{i}] not UCI: {u!r}")
            return None
        if m not in b.legal_moves:
            err(where, f"{label}[{i}] illegal: {u} in {b.fen()}")
            return None
        b.push(m)
    return b


def check_squares(where, items, what, pairs=False):
    if not isinstance(items, list):
        err(where, f"{what} must be a list")
        return
    for it in items:
        if pairs and not (isinstance(it, list) and len(it) == 2):
            err(where, f"{what} entry must be a [from,to] pair: {it!r}")
            continue
        for s in (it if pairs else [it]):
            try:
                chess.parse_square(s)
            except Exception:
                err(where, f"invalid square in {what}: {s!r}")


def sentences(text):
    return len([s for s in re.split(r"(?<=[.!?])\s+", text.strip()) if s])


def check_move_step(where, step, board, eng):
    line, accept = step.get("line"), step.get("accept", [])
    if not isinstance(line, list) or not line:
        err(where, "move step needs a non-empty line")
        return
    if len(line) % 2 == 0:
        warn(where, "line ends on an opponent reply (usually it should end on the user's move)")
    final = play(where, board, line, "line")
    for a in accept:
        if play(where, board, [a], "accept") is None:
            return
    for k in ("hint", "success"):
        if not step.get(k):
            err(where, f"move step missing {k}")
    if final is None:
        return
    user = board.turn
    claim = " ".join([step.get("text", ""), step.get("success", "")])
    if MATE_RE.search(claim) and not final.is_checkmate():
        err(where, "text claims mate but the line does not end in checkmate")
    if WIN_RE.search(claim):
        gain = (material(final, user) - material(final, not user)) - (
            material(board, user) - material(board, not user))
        if gain < 1:
            err(where, f"text claims a material win but net gain at end of line is {gain}")
    if not eng.eng:
        return
    b = board.copy()
    for i, u in enumerate(line):
        m = chess.Move.from_uci(u)
        best = eng.score(b)
        if i % 2 == 0:
            cands = [m] + ([chess.Move.from_uci(x) for x in accept] if i == 0 else [])
            for c in cands:
                s = eng.score(b, c)
                # Both clearly winning (>= 8 pawns, or mating) counts as fine.
                if not (best - s <= eng.tol or (best >= 800 and s >= 800)):
                    err(where, f"move {c.uci()} (ply {i}) scores {s} vs best {best} in {b.fen()}")
        else:
            s = eng.score(b, m)
            if best - s > 100 and not (best >= 800 and s >= 800):
                warn(where, f"reply {u} (ply {i}) is not the best defence ({s} vs {best})")
        b.push(m)


def check_step(where, step, eng, ctx):
    if not isinstance(step, dict):
        err(where, "step must be an object")
        return
    t = step.get("type")
    if t not in STEP_TYPES:
        err(where, f"unknown step type {t!r}")
        return
    if t != "quiz" and not step.get("text"):
        err(where, "missing text")
    for k in ("text", "success", "explain", "hint"):
        if step.get(k) and sentences(step[k]) > 3:
            warn(where, f"{k} is longer than 3 sentences")
    if step.get("orientation") not in (None, "white", "black"):
        err(where, "bad orientation")
    board = None
    if t in ("demo", "move") or step.get("fen"):
        board = parse_fen(where, step.get("fen"))
        if board is None:
            return
    if t == "demo":
        if "moves" not in step:
            err(where, "demo needs moves")
        else:
            play(where, board, step["moves"], "moves")
        check_squares(where, step.get("arrows", []), "arrows", pairs=True)
        check_squares(where, step.get("highlights", []), "highlights")
    elif t == "move":
        ctx["moves"] += 1
        check_move_step(where, step, board, eng)
    elif t == "quiz":
        opts = step.get("options")
        if not step.get("question"):
            err(where, "quiz needs question")
        if not isinstance(opts, list) or not 2 <= len(opts) <= 4:
            err(where, "quiz needs 2-4 options")
        elif not isinstance(step.get("answer"), int) or not 0 <= step["answer"] < len(opts):
            err(where, "quiz answer out of range")
        if not step.get("explain"):
            err(where, "quiz needs explain")


def check_lesson(where, lesson, unit_id, eng, seen):
    for k in ("id", "title", "minutes", "steps"):
        if k not in lesson:
            err(where, f"lesson missing {k}")
            return
    lid = lesson["id"]
    where = f"{where}/{lid}"
    if lid in seen:
        err(where, "duplicate lesson id")
    seen.add(lid)
    if not lid.startswith(unit_id + "-"):
        err(where, f"lesson id must start with '{unit_id}-'")
    if not 3 <= lesson["minutes"] <= 8:
        err(where, "minutes must be 3-8")
    steps = lesson["steps"]
    if not 4 <= len(steps) <= 10:
        err(where, f"needs 4-10 steps, has {len(steps)}")
    ctx = {"moves": 0}
    for i, s in enumerate(steps):
        check_step(f"{where}#{i + 1}", s, eng, ctx)
    if ctx["moves"] < 2:
        err(where, "needs at least two move steps")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--lessons", default=str(ROOT / "app/src/main/assets/lessons"))
    ap.add_argument("--depth", type=int, default=18)
    ap.add_argument("--tol", type=int, default=30)
    ap.add_argument("--no-engine", action="store_true")
    ap.add_argument("--stockfish")
    a = ap.parse_args()
    base = Path(a.lessons)

    sf = None
    if not a.no_engine:
        sf = a.stockfish or shutil.which("stockfish") or (
            "/usr/games/stockfish" if Path("/usr/games/stockfish").exists() else None)
        if not sf:
            print("WARNING: Stockfish not found (apt-get install -y stockfish); engine checks SKIPPED",
                  file=sys.stderr)
    eng = Engine(sf, a.depth, a.tol)
    if sf:
        print(f"Engine checks: {sf}, depth {a.depth}, tolerance {a.tol} cp")

    cur_path = base / "curriculum.json"
    if not cur_path.exists():
        print(f"ERROR: {cur_path} missing")
        return 1
    cur = json.loads(cur_path.read_text())
    seen, units_found, nlessons = set(), 0, 0
    for st in cur.get("stages", []):
        for uid in st.get("units", []):
            p = base / f"s{st['stage']}" / f"{uid}.json"
            if not p.exists():
                (err if st["stage"] <= 1 else warn)(str(p.relative_to(base)), "unit file missing")
                continue
            u = json.loads(p.read_text())
            units_found += 1
            w = f"s{st['stage']}/{uid}"
            if u.get("id") != uid or u.get("stage") != st["stage"]:
                err(w, "id/stage does not match curriculum")
            for k in ("title", "summary", "drillThemes", "lessons"):
                if k not in u:
                    err(w, f"unit missing {k}")
            ls = u.get("lessons", [])
            if not 3 <= len(ls) <= 6:
                err(w, f"unit needs 3-6 lessons, has {len(ls)}")
            nlessons += len(ls)
            for l in ls:
                check_lesson(w, l, uid, eng, seen)
            print(f"{w}: {len(ls)} lessons")

    ci_path = base / "checkin.json"
    if not ci_path.exists():
        err("checkin.json", "missing")
    else:
        qs = json.loads(ci_path.read_text()).get("questions", [])
        if not 8 <= len(qs) <= 12:
            err("checkin.json", f"needs 8-12 questions, has {len(qs)}")
        stage0 = set(next((s["units"] for s in cur["stages"] if s["stage"] == 0), []))
        covered = set()
        for i, q in enumerate(qs):
            w = f"checkin#{i + 1}"
            if q.get("unit") not in stage0:
                err(w, f"unit {q.get('unit')!r} not in stage 0")
            covered.add(q.get("unit"))
            step = q.get("step", {})
            if step.get("type") not in ("move", "quiz"):
                err(w, "check-in step must be move or quiz")
            check_step(w, step, eng, {"moves": 0})
        if covered != stage0:
            warn("checkin.json", f"units not covered: {sorted(stage0 - covered)}")

    eng.close()
    for m in warnings + errors:
        print(m)
    print(f"\n{units_found} units, {nlessons} lessons, {len(errors)} errors, {len(warnings)} warnings"
          + ("" if sf else " (engine checks skipped)"))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
