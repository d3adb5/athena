#!/bin/bash
# Cross-compiles webrtc-audio-processing (Meson, with its abseil subproject) for arm64-v8a (the app's only ABI) and
# links it with webrtc_apm.cpp into <out>/libs/<abi>/libwebrtcapm.so. Kept out of ndk-build
# because the library is a Meson project; up-to-date ABIs (<out>/stamps) are skipped.
#
# Usage: build.sh <ndk-dir> <out-dir>
set -euo pipefail

NDK="$1"
OUT="$2"
HERE="$(cd "$(dirname "$0")" && pwd)"
WAP="$HERE/webrtc-audio-processing"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"

if [ ! -f "$WAP/meson.build" ]; then
    echo "webrtc-audio-processing missing; run: git submodule update --init" >&2
    exit 1
fi

# Host flags (e.g. -march=native) must not reach the cross build
unset CFLAGS CXXFLAGS CPPFLAGS LDFLAGS

declare -A API=([arm64-v8a]=21)
declare -A TRIPLE=([arm64-v8a]=aarch64-linux-android)
declare -A FAMILY=([arm64-v8a]=aarch64)

# An ABI is rebuilt when this script, the wrapper, the library's checkout or the NDK changed since its last build
STAMP="$(cat "$0" "$HERE/webrtc_apm.cpp" | sha256sum | cut -d' ' -f1) $(git -C "$WAP" rev-parse HEAD)"
STAMP="$STAMP $(sed -n 's/^Pkg.Revision *= *//p' "$NDK/source.properties")"

for ABI in "${!API[@]}"; do
    SO="$OUT/libs/$ABI/libwebrtcapm.so"
    if [ -f "$SO" ] && [ "$(cat "$OUT/stamps/$ABI" 2>/dev/null)" = "$STAMP" ]; then
        continue
    fi
    CC="$TC/${TRIPLE[$ABI]}${API[$ABI]}-clang"
    BUILD="$OUT/$ABI"
    CROSS="$OUT/$ABI.ini"
    mkdir -p "$OUT/libs/$ABI"
    cat > "$CROSS" <<EOF
[binaries]
c = '$CC'
cpp = '$CC++'
ar = '$TC/llvm-ar'
strip = '$TC/llvm-strip'
[host_machine]
system = 'android'
cpu_family = '${FAMILY[$ABI]}'
cpu = '${FAMILY[$ABI]}'
endian = 'little'
EOF
    if [ ! -f "$BUILD/build.ninja" ]; then
        meson setup "$BUILD" "$WAP" --cross-file "$CROSS" --buildtype=release \
            --wrap-mode=forcefallback -Ddefault_library=static
    fi
    ninja -C "$BUILD"

    ABSEIL="$(find "$WAP/subprojects" -maxdepth 1 -type d -name 'abseil-cpp-*' | head -1)"
    "$CC++" -std=c++17 -fPIC -O2 -c "$HERE/webrtc_apm.cpp" -o "$BUILD/webrtc_apm.o" \
        -I"$WAP/webrtc" -I"$ABSEIL"
    # shellcheck disable=SC2046
    "$CC++" -shared -fPIC -o "$SO" "$BUILD/webrtc_apm.o" \
        -Wl,--start-group $(find "$BUILD" -name '*.a') -Wl,--end-group \
        -static-libstdc++ -llog -lm \
        -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,max-page-size=16384
    "$TC/llvm-strip" "$SO"
    mkdir -p "$OUT/stamps"
    echo "$STAMP" > "$OUT/stamps/$ABI"
done
