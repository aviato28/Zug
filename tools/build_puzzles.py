#!/usr/bin/env python3
"""Builds app/src/main/assets/puzzles.db from the Lichess puzzle database (CC0).

Usage:
  tools/build_puzzles.py                      # download lichess_db_puzzle.csv.zst and build the full set
  tools/build_puzzles.py path/to/puzzles.csv.zst   # or a local .csv.zst / .csv
  tools/build_puzzles.py --sample 3000        # small DB from the first 3000 matching rows (dev, CI)
  tools/build_puzzles.py --out some.db --target 150000

The input is stream-decompressed and never held in memory: rows that pass the filter are staged in a
temporary on-disk SQLite file, then stratified into the final DB.

Decompression uses, in order: the `zstandard` module, Python 3.14's `compression.zstd`, the `zstd` CLI.

Filter: Popularity >= 80, NbPlays >= 500, Rating 400..2400.
Stratification (full mode): buckets of 100 rating points, a per-bucket cap chosen so the total is about
--target puzzles (buckets with fewer puzzles keep all of them and the slack goes to the others). Inside a
bucket, puzzles are taken round-robin over their primary theme, most popular first. Fully deterministic.

LICHESS PUZZLE SEMANTICS (important for every consumer of this DB):
  * `fen` is the position BEFORE the opponent's move.
  * The first UCI move in `moves` is the OPPONENT'S setup move. Play it first; the side to move after it
    is the side the user plays.
  * The remaining moves alternate: user's solution move, opponent's reply, user's solution move, ...
    (so the list always has an odd number of entries: 1 setup + n solution/reply pairs ending on a
    solution move).
  * In mate puzzles any move that delivers checkmate is accepted in place of the listed final move.

Output schema (SQLite):
  puzzle(id TEXT PRIMARY KEY, fen, moves, rating INT, rd INT, popularity INT, plays INT, themes TEXT, opening TEXT)
  puzzle_theme(puzzle_id TEXT, theme TEXT)      -- one row per theme, index on theme
  meta(key TEXT PRIMARY KEY, value TEXT)        -- source_date, count, ...
"""
import argparse
import csv
import datetime
import email.utils
import io
import os
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import threading
import urllib.request

URL = "https://database.lichess.org/lichess_db_puzzle.csv.zst"
MIN_POPULARITY = 80
MIN_PLAYS = 500
MIN_RATING = 400
MAX_RATING = 2400
BUCKET = 100
NUM_BUCKETS = (MAX_RATING - MIN_RATING) // BUCKET  # 2400 is folded into the last bucket

# Themes that describe phase / length / evaluation rather than the tactic; skipped when picking the
# "primary" theme used for round-robin diversity.
GENERIC_THEMES = {
    "opening", "middlegame", "endgame", "short", "long", "veryLong", "oneMove",
    "crushing", "advantage", "equality", "master", "masterVsMaster", "superGM",
}


class Source:
    """A decompressed text stream over a URL or local file, plus the source's date."""

    def __init__(self, spec):
        self.spec = spec
        self.date = None
        self._cleanup = []
        raw = self._open_raw(spec)
        if spec.endswith(".zst"):
            raw = self._decompress(raw)
        self.stream = io.TextIOWrapper(raw, encoding="utf-8", newline="")

    def _open_raw(self, spec):
        if spec.startswith(("http://", "https://")):
            req = urllib.request.Request(spec, headers={"User-Agent": "zug-build-puzzles"})
            resp = urllib.request.urlopen(req, timeout=60)
            self._cleanup.append(resp.close)
            lm = resp.headers.get("Last-Modified")
            if lm:
                self.date = email.utils.parsedate_to_datetime(lm).date().isoformat()
            return resp
        self.date = datetime.date.fromtimestamp(os.path.getmtime(spec)).isoformat()
        f = open(spec, "rb")
        self._cleanup.append(f.close)
        return f

    def _decompress(self, raw):
        try:
            import zstandard
            reader = zstandard.ZstdDecompressor().stream_reader(raw)
            self._cleanup.append(reader.close)
            return io.BufferedReader(reader, 1 << 20)
        except ImportError:
            pass
        try:
            from compression import zstd  # Python 3.14+
            return zstd.ZstdFile(raw, "rb")
        except ImportError:
            pass
        if not shutil.which("zstd"):
            sys.exit("error: need the `zstandard` module, Python 3.14, or the `zstd` CLI to read .zst files")
        proc = subprocess.Popen(["zstd", "-dc"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)

        def feed():
            try:
                shutil.copyfileobj(raw, proc.stdin, 1 << 20)
            except (BrokenPipeError, OSError, ValueError):
                pass  # reader stopped early (--sample)
            finally:
                try:
                    proc.stdin.close()
                except OSError:
                    pass

        threading.Thread(target=feed, daemon=True).start()
        self._cleanup.append(proc.kill)
        return io.BufferedReader(proc.stdout, 1 << 20)

    def close(self):
        for fn in reversed(self._cleanup):
            try:
                fn()
            except Exception:
                pass


def primary_theme(themes):
    for t in themes:
        if t not in GENERIC_THEMES:
            return t
    return themes[0] if themes else ""


def bucket_of(rating):
    return min((rating - MIN_RATING) // BUCKET, NUM_BUCKETS - 1)


def matching_rows(stream):
    """Yields filtered rows as dicts; malformed lines are skipped."""
    for row in csv.DictReader(stream):
        try:
            rating = int(row["Rating"])
            pop = int(row["Popularity"])
            plays = int(row["NbPlays"])
            if pop < MIN_POPULARITY or plays < MIN_PLAYS or not (MIN_RATING <= rating <= MAX_RATING):
                continue
            if len(row["Moves"].split()) < 2:
                continue
            yield {
                "id": row["PuzzleId"], "fen": row["FEN"], "moves": row["Moves"], "rating": rating,
                "rd": int(row["RatingDeviation"]), "popularity": pop, "plays": plays,
                "themes": row["Themes"], "opening": row.get("OpeningTags", "") or "",
            }
        except (KeyError, ValueError):
            continue


SCHEMA = """
CREATE TABLE puzzle(
  id TEXT PRIMARY KEY, fen TEXT NOT NULL, moves TEXT NOT NULL, rating INTEGER NOT NULL,
  rd INTEGER NOT NULL, popularity INTEGER NOT NULL, plays INTEGER NOT NULL,
  themes TEXT NOT NULL, opening TEXT NOT NULL);
CREATE TABLE puzzle_theme(puzzle_id TEXT NOT NULL, theme TEXT NOT NULL);
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
"""
INDEXES = """
CREATE INDEX idx_puzzle_rating ON puzzle(rating);
CREATE INDEX idx_theme ON puzzle_theme(theme);
CREATE INDEX idx_theme_puzzle ON puzzle_theme(puzzle_id);
"""
COLS = ("id", "fen", "moves", "rating", "rd", "popularity", "plays", "themes", "opening")


def row_tuple(r):
    return tuple(r[c] for c in COLS)


def cap_for_target(counts, target):
    """Largest per-bucket cap whose total (sum of min(count, cap)) does not exceed target."""
    if sum(counts) <= target:
        return max(counts, default=0)
    lo, hi = 0, max(counts)
    while lo < hi:
        mid = (lo + hi + 1) // 2
        if sum(min(c, mid) for c in counts) <= target:
            lo = mid
        else:
            hi = mid - 1
    return lo


def round_robin(rows, cap):
    """rows: dicts. Takes up to cap, cycling over primary themes (sorted), best popularity first."""
    groups = {}
    for r in sorted(rows, key=lambda r: (-r["popularity"], -r["plays"], r["id"])):
        groups.setdefault(primary_theme(r["themes"].split()), []).append(r)
    order = sorted(groups)
    out, i = [], 0
    while len(out) < cap:
        progressed = False
        for t in order:
            g = groups[t]
            if i < len(g):
                out.append(g[i])
                progressed = True
                if len(out) >= cap:
                    break
        if not progressed:
            break
        i += 1
    return out


def chunked(it, size):
    buf = []
    for x in it:
        buf.append(x)
        if len(buf) >= size:
            yield buf
            buf = []
    if buf:
        yield buf


def write_final(out_path, rows_iter, source_date, extra_meta):
    if os.path.exists(out_path):
        os.remove(out_path)
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    db = sqlite3.connect(out_path)
    db.executescript(SCHEMA)
    n = 0
    for chunk in chunked(rows_iter, 5000):
        db.executemany("INSERT INTO puzzle VALUES (?,?,?,?,?,?,?,?,?)", [row_tuple(r) for r in chunk])
        db.executemany(
            "INSERT INTO puzzle_theme VALUES (?,?)",
            [(r["id"], t) for r in chunk for t in sorted(set(r["themes"].split()))],
        )
        n += len(chunk)
    db.executescript(INDEXES)
    meta = {"source_date": source_date, "count": str(n), "source": URL, **extra_meta}
    db.executemany("INSERT INTO meta VALUES (?,?)", sorted(meta.items()))
    db.commit()
    db.execute("VACUUM")
    db.close()
    return n


def build_full(src, out, target):
    tmp = tempfile.mkdtemp(prefix="zug-puzzles-")
    try:
        stage = sqlite3.connect(os.path.join(tmp, "stage.db"))
        stage.execute("PRAGMA journal_mode=OFF")
        stage.execute("PRAGMA synchronous=OFF")
        stage.execute(
            "CREATE TABLE s(id TEXT, fen TEXT, moves TEXT, rating INT, rd INT, popularity INT,"
            " plays INT, themes TEXT, opening TEXT, bucket INT)"
        )
        total = 0
        for chunk in chunked(matching_rows(src.stream), 20000):
            stage.executemany(
                "INSERT INTO s VALUES (?,?,?,?,?,?,?,?,?,?)",
                [row_tuple(r) + (bucket_of(r["rating"]),) for r in chunk],
            )
            total += len(chunk)
            if total % 200_000 == 0:
                print(f"  matched {total} rows", flush=True)
        print(f"  matched {total} rows in total", flush=True)
        if total == 0:
            sys.exit("error: no rows matched the filter (wrong input?)")
        stage.execute("CREATE INDEX sb ON s(bucket)")
        counts = [0] * NUM_BUCKETS
        for b, c in stage.execute("SELECT bucket, COUNT(*) FROM s GROUP BY bucket"):
            counts[b] = c
        cap = cap_for_target(counts, target)
        print(f"  per-bucket counts {counts}\n  cap per bucket {cap}", flush=True)

        def selected():
            for b in range(NUM_BUCKETS):
                cur = stage.execute(
                    "SELECT id, fen, moves, rating, rd, popularity, plays, themes, opening FROM s WHERE bucket=?",
                    (b,),
                )
                picked = round_robin([dict(zip(COLS, t)) for t in cur], cap)
                picked.sort(key=lambda r: (r["rating"], r["id"]))
                yield from picked

        n = write_final(
            out, selected(), src.date or "unknown",
            {"mode": "full", "matched": str(total), "cap_per_bucket": str(cap)},
        )
        stage.close()
        return n
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("source", nargs="?", default=URL, help="URL or local .csv.zst/.csv (default: Lichess)")
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    ap.add_argument("--out", default=os.path.normpath(os.path.join(root, "app/src/main/assets/puzzles.db")))
    ap.add_argument("--target", type=int, default=150_000, help="approximate puzzle count (full mode)")
    ap.add_argument("--sample", type=int, metavar="N", help="first N matching rows only, no stratification")
    args = ap.parse_args()

    print(f"Source: {args.source}", flush=True)
    src = Source(args.source)
    try:
        if args.sample:
            def first_n():
                for i, r in enumerate(matching_rows(src.stream)):
                    if i >= args.sample:
                        return
                    yield r
            n = write_final(args.out, first_n(), src.date or "unknown", {"mode": "sample"})
        else:
            n = build_full(src, args.out, args.target)
    finally:
        src.close()
    print(f"Wrote {n} puzzles ({os.path.getsize(args.out) / 1e6:.1f} MB) -> {args.out}")


if __name__ == "__main__":
    main()
