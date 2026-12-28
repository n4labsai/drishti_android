#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
export PATH="${HOME}/.blood/bin:${PATH}"

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
    if [ -d "${ANDROID_HOME:-/opt/android-sdk}/ndk" ]; then
        LATEST_NDK="$(ls -1 "${ANDROID_HOME:-/opt/android-sdk}/ndk" | sort -V | tail -n 1)"
        export ANDROID_NDK_HOME="${ANDROID_HOME:-/opt/android-sdk}/ndk/${LATEST_NDK}"
    fi
fi

if [ -z "${ANDROID_NDK_HOME:-}" ] || [ ! -d "${ANDROID_NDK_HOME}" ]; then
    echo "error: ANDROID_NDK_HOME is not set and no NDK was found under \${ANDROID_HOME:-/opt/android-sdk}/ndk" >&2
    exit 1
fi

OUT_SO="${ROOT}/app/src/main/jniLibs/arm64-v8a/libdrishti_core.so"
OUT_H="${ROOT}/app/src/main/cpp/drishti_core.h"
mkdir -p "$(dirname "${OUT_SO}")" "$(dirname "${OUT_H}")"

echo "==> Building Blood core for android-arm64 using NDK: ${ANDROID_NDK_HOME}"
(
    cd "${ROOT}/blood_core"
    blood pkg fetch
    blood build drishti \
        --release \
        --target android-arm64 \
        --emit cdylib \
        --emit-header "${OUT_H}" \
        -o "${OUT_SO}"
)

echo "==> Built: ${OUT_SO} ($(stat -c '%s' "${OUT_SO}") bytes)"
echo "==> Header: ${OUT_H}"
