#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_FILE="$ROOT_DIR/available-cards.txt"
DEF_DIR="$ROOT_DIR/mtg-sets/src/main/kotlin/com/wingedsheep/mtg/sets/definitions"

{
  rg -No 'name *= *"[^"]+"' "$DEF_DIR" | sed -E 's/.*name *= *"([^"]+)".*/\1/'
  rg -No 'card\("[^"]+"' "$DEF_DIR" | sed -E 's/.*card\("([^"]+)".*/\1/'
  rg -No 'basicLand\("[^"]+"' "$DEF_DIR" | sed -E 's/.*basicLand\("([^"]+)".*/\1/'
} | sort -u > "$OUT_FILE"

echo "Wrote $(wc -l < "$OUT_FILE") cards to $OUT_FILE"
