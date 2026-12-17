#!/usr/bin/env bash
# Build ulang pack Bedrock dari resource pack Java.
#
#   ./tools/build.sh /path/ke/resourcepack-java-yang-sudah-diekstrak \
#                    /path/ke/arsip-plugin        \
#                    /path/ke/folder-output
#
# Contoh:
#   ./tools/build.sh /tmp/java/x /tmp/arch/x dist
set -euo pipefail
SRC="${1:?butuh path resource pack java}"
DATA="${2:-}"
OUT="${3:-dist}"
PY="${PY:-python3}"
"$PY" "$(dirname "$0")/convert.py" --src "$SRC" --data "$DATA" --out "$OUT"
"$PY" "$(dirname "$0")/validate.py" "$OUT"
