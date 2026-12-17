#!/usr/bin/env bash
# Build pack Bedrock dari resource pack Java.
#
#   ./tools/build.sh <src-java-pack> <arsip-plugin> <out-dir> [mode]
#   mode: bedrock (default) | geyser | both
#
# Contoh:
#   ./tools/build.sh /tmp/java/x /tmp/arch/x /tmp/wlbuild bedrock
#   ./tools/build.sh /tmp/java/x /tmp/arch/x /tmp/wlgeyser geyser
set -euo pipefail
SRC="${1:?butuh path resource pack java}"
DATA="${2:-}"
OUT="${3:-dist}"
MODE="${4:-bedrock}"
PY="${PY:-python3}"
"$PY" "$(dirname "$0")/convert.py" --src "$SRC" --data "$DATA" --out "$OUT" --mode "$MODE"
"$PY" "$(dirname "$0")/validate.py" "$OUT"
