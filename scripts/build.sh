#!/usr/bin/env bash
# Usage: scripts/build.sh <original TotemCore jar> <nexo-1.30.jar> <output jar> [libs-dir]
# libs-dir must contain paper-api + its dependencies, kotlin-stdlib and asm*.jar (compile-time only; nothing is bundled).
set -euo pipefail
orig=$(readlink -f "$1"); nexo=$(readlink -f "$2"); out=$(readlink -f -m "$3"); libs=$(readlink -f "${4:-libs}")
here=$(cd "$(dirname "$0")/.." && pwd); work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
cp_libs=$(ls "$libs"/*.jar | grep -v 'vineflower\|asm' | tr '\n' ':')
asm=$(ls "$libs"/asm*.jar | tr '\n' ':')
mkdir -p "$work/classes" "$work/patcher"
javac -nowarn -proc:none --release 21 -cp "$orig:$nexo:$cp_libs" -d "$work/classes" "$here"/src/net/totemmc/*.java
javac -proc:none -cp "$asm" -d "$work/patcher" "$here/tools/Patcher.java"
java -cp "$work/patcher:$asm" Patcher "$orig" "$work/classes" "$here/patches" "$out"
