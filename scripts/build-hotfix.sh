#!/usr/bin/env bash
# Usage: scripts/build-hotfix.sh <original.jar> <output.jar>
# Replaces only plugin.yml in the original jar (all other entries stay byte-identical).
set -euo pipefail
src=$(readlink -f "$1"); out=$(readlink -f -m "$2"); here=$(cd "$(dirname "$0")/.." && pwd)
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
cp "$src" "$out"
cp "$here/patches/plugin.yml" "$tmp/plugin.yml"
(cd "$tmp" && zip -q "$out" plugin.yml)
echo "built $out"
