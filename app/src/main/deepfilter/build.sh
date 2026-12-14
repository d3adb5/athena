#!/bin/bash
# Cross-compiles the DeepFilterNet3 JNI bridge (src/lib.rs, a Rust crate) for arm64-v8a (the app's only ABI) via
# cargo-ndk into <out>/libs/<abi>/libdeepfilter.so. Up-to-date ABIs (<out>/stamps) are skipped. Needs the Android Rust
# target (rustup target add aarch64-linux-android) and cargo-ndk (cargo install cargo-ndk).
#
# Usage: build.sh <ndk-dir> <out-dir>
set -euo pipefail

NDK="$1"
OUT="$2"
HERE="$(cd "$(dirname "$0")" && pwd)"

if [ ! -f "$HERE/DeepFilterNet/libDF/Cargo.toml" ]; then
    echo "DeepFilterNet missing; run: git submodule update --init" >&2
    exit 1
fi
if ! cargo ndk --version >/dev/null 2>&1; then
    echo "cargo-ndk not found; install it with: cargo install cargo-ndk" >&2
    exit 1
fi

# Host flags (e.g. -march=native) must not reach the cross build
unset CFLAGS CXXFLAGS CPPFLAGS LDFLAGS
export ANDROID_NDK_HOME="$NDK"
export CARGO_TARGET_DIR="$OUT/target"
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"

declare -A API=([arm64-v8a]=21)

# An ABI is rebuilt when this script, the crate, the DeepFilterNet checkout or the NDK changed since its last build
STAMP="$(cat "$0" "$HERE/src/lib.rs" "$HERE/Cargo.toml" "$HERE/Cargo.lock" | sha256sum | cut -d' ' -f1)"
STAMP="$STAMP $(git -C "$HERE/DeepFilterNet" rev-parse HEAD)"
STAMP="$STAMP $(sed -n 's/^Pkg.Revision *= *//p' "$NDK/source.properties")"

for ABI in "${!API[@]}"; do
    SO="$OUT/libs/$ABI/libdeepfilter.so"
    if [ -f "$SO" ] && [ "$(cat "$OUT/stamps/$ABI" 2>/dev/null)" = "$STAMP" ]; then
        continue
    fi
    (cd "$HERE" && cargo ndk -t "$ABI" -P "${API[$ABI]}" -o "$OUT/libs" build --release --locked)
    mkdir -p "$OUT/stamps"
    echo "$STAMP" > "$OUT/stamps/$ABI"
done
