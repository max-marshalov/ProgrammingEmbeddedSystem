#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
compiler=../../../compiler
mkdir -p ../build/probes
for probe in calls watch interrupt; do
    java -jar "$compiler/target/compiler-0.1.0-SNAPSHOT.jar" "$PWD/$probe/main.luch" \
        -g --profile qemu --runtime "$compiler/runtime" --llvm-bin "${LUCH_LLVM_BIN:-/usr/lib/llvm-23/bin}" \
        -o "../build/probes/$probe.bin"
done
