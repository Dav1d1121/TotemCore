#!/usr/bin/env bash
# Usage: scripts/run-tests.sh <original jar> <nexo-1.30.jar> <built jar> <libs-dir>
# Runs the MockBukkit + real-Nexo-API integration suite against <built jar>.
# (Test-only: makes a copy of the jar with TotemCore un-finalised so MockBukkit can proxy it. The shipped jar is untouched.)
set -euo pipefail
orig=$(readlink -f "$1"); nexo=$(readlink -f "$2"); jar=$(readlink -f "$3"); libs=$(readlink -f "$4")
here=$(cd "$(dirname "$0")/.." && pwd); work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
asm=$(ls "$libs"/asm*.jar | tr '\n' ':')
javac -proc:none -cp "$asm" -d "$work" "$here/test/UnfinalTotemCore.java"
java -cp "$work:$asm" UnfinalTotemCore "$jar" "$work/TotemCore-test.jar"
cp "$nexo" "$here/integration-test/nexo-1.30.jar"
cd "$here/integration-test" && mvn -B test -Dtotemcore.jar="$work/TotemCore-test.jar" -Doriginal.jar="$orig"
