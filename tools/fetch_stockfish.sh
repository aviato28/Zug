#!/usr/bin/env bash
# Downloads the official Stockfish Android arm64 (armv8, non-dotprod) build and installs it as
# app/src/main/jniLibs/arm64-v8a/libstockfish.so so it is extracted to nativeLibraryDir.
# Run in CI before Gradle. The output path is ignored by version control.
# Override the version with STOCKFISH_TAG.
set -euo pipefail

STOCKFISH_TAG="${STOCKFISH_TAG:-sf_17.1}"
REPO="official-stockfish/Stockfish"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$ROOT/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

TOKEN="${GH_TOKEN:-${GITHUB_TOKEN:-}}"
AUTH=()
if [ -n "$TOKEN" ]; then AUTH=(-H "Authorization: Bearer $TOKEN"); fi

echo "Stockfish release: $STOCKFISH_TAG"
curl -fsSL --retry 3 "${AUTH[@]}" -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/$REPO/releases/tags/$STOCKFISH_TAG" -o "$WORK/release.json"

# Asset names look like stockfish-android-armv8.tar; pick armv8 but not the dotprod variant.
ASSETS="$(grep -o '"name": *"[^"]*"' "$WORK/release.json" | sed 's/"name": *"//; s/"$//')"
ASSET="$(printf '%s\n' "$ASSETS" | grep -iE 'android.*armv8' | grep -viE 'dotprod' | head -n1 || true)"
if [ -z "$ASSET" ]; then
  echo "ERROR: no android armv8 (non-dotprod) asset in $REPO $STOCKFISH_TAG. Assets:" >&2
  printf '%s\n' "$ASSETS" >&2
  exit 1
fi
echo "Asset: $ASSET"

curl -fsSL --retry 3 -o "$WORK/$ASSET" "https://github.com/$REPO/releases/download/$STOCKFISH_TAG/$ASSET"
mkdir "$WORK/x"
case "$ASSET" in
  *.zip) unzip -q "$WORK/$ASSET" -d "$WORK/x" ;;
  *) tar -xf "$WORK/$ASSET" -C "$WORK/x" ;;
esac

# The archive holds stockfish/stockfish-android-armv8 (plus docs); take the ELF executable.
BIN=""
while IFS= read -r f; do
  if [ "$(head -c 4 "$f" | tail -c 3)" = "ELF" ]; then BIN="$f"; break; fi
done < <(find "$WORK/x" -type f -iname 'stockfish*')
if [ -z "$BIN" ]; then
  echo "ERROR: no stockfish ELF binary found in $ASSET. Contents:" >&2
  find "$WORK/x" -type f >&2
  exit 1
fi

mkdir -p "$(dirname "$OUT")"
install -m 755 "$BIN" "$OUT"
echo "Installed $(du -h "$OUT" | cut -f1) -> $OUT"
