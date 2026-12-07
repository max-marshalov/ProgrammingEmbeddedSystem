#!/bin/sh
# Сборка Linux app-image. Запускать внутри Linux/WSL, в том числе из другого каталога.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
output=${1:-"$root/dist/linux"}
mkdir -p "$output"
output=$(CDPATH= cd -- "$output" && pwd)
if [ -e "$output/luch" ]; then
    printf '%s\n' "Output already exists: $output/luch. Choose another output directory." >&2
    exit 1
fi
if [ -n "${JAVA_HOME:-}" ]; then
    jpackage="$JAVA_HOME/bin/jpackage"
else
    jpackage=$(command -v jpackage || true)
fi
if [ -z "$jpackage" ] || [ ! -x "$jpackage" ]; then
    printf '%s\n' 'JDK 17+ with jpackage is required; set JAVA_HOME.' >&2
    exit 1
fi
cd "$root"
sh ./mvnw -B -ntp verify -Dkotlin.compiler.daemon=false
staging=$(mktemp -d "${TMPDIR:-/tmp}/luch-app-input.XXXXXXXX")
trap 'rm -rf -- "$staging"' EXIT HUP INT TERM
cp target/compiler-0.1.0-SNAPSHOT.jar "$staging/"
cp tools/luch_debug.py "$staging/"
cp tools/luch_rtos_gdb.py tools/luch_rtos_analysis.py "$staging/"
cp -R runtime "$staging/runtime"
"$jpackage" --type app-image --name luch --app-version 0.1.0 --dest "$output" \
    --input "$staging" --main-jar compiler-0.1.0-SNAPSHOT.jar --main-class luch.Main
printf '%s\n' "Compiler: $output/luch/bin/luch"
