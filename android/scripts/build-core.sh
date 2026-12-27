#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
OUT_BASE="${REPO_ROOT}/android/app/src/main/jniLibs"
VERSION="mobile-$(git -C "${REPO_ROOT}" rev-parse --short HEAD 2>/dev/null || echo dev)"

cleanup() {
  echo "[3/3] Cleaning temporary packed assets..."
  rm -f "${REPO_ROOT}/internal/gui/assets.zip" \
        "${REPO_ROOT}/internal/gateway/chatpage/chat-demo.packed.zip" \
        "${REPO_ROOT}"/internal/*/*.json.gz
}
trap cleanup EXIT

find_amd64_clang() {
  local host_tag="linux-x86_64"
  if [[ "$(uname -s)" == "Darwin" ]]; then host_tag="darwin-x86_64"; fi
  local roots=()
  [[ -n "${ANDROID_NDK_HOME:-}" ]] && roots+=("${ANDROID_NDK_HOME}")
  [[ -n "${ANDROID_NDK_ROOT:-}" ]] && roots+=("${ANDROID_NDK_ROOT}")
  for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "${HOME}/Android/Sdk" "${HOME}/Library/Android/sdk"; do
    if [[ -n "${sdk}" && -d "${sdk}/ndk" ]]; then
      for d in "${sdk}"/ndk/*; do
        [[ -d "${d}" ]] && roots+=("${d}")
      done
    fi
  done
  for ndk in "${roots[@]}"; do
    local c="${ndk}/toolchains/llvm/prebuilt/${host_tag}/bin/x86_64-linux-android26-clang"
    if [[ -x "${c}" ]]; then
      echo "${c}"
      return 0
    fi
  done
  return 1
}

cd "${REPO_ROOT}"

echo "[1/3] Packing Magpie UI & data assets..."
go run ./build/assetpack internal/gui/assets internal/gui/assets.zip
go run ./build/datapack
go run ./build/chatpack internal/gateway/chatpage/chat-demo-v0.1.1.zip internal/gateway/chatpage/chat-demo.packed.zip

mkdir -p "${OUT_BASE}/arm64-v8a" "${OUT_BASE}/x86_64"

echo "[2/3] Building android/arm64 (CGO=0) -> ${OUT_BASE}/arm64-v8a/libmagpie.so (version=${VERSION})..."
CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build \
  -tags "nogui packedassets grpcnotrace" \
  -trimpath \
  -ldflags="-s -w -X main.version=${VERSION} -checklinkname=0" \
  -o "${OUT_BASE}/arm64-v8a/libmagpie.so" .
head -c 4 "${OUT_BASE}/arm64-v8a/libmagpie.so" | grep -q $'\x7fELF' || { echo "arm64 libmagpie.so is not ELF" >&2; exit 1; }
ls -lh "${OUT_BASE}/arm64-v8a/libmagpie.so"

AMD64_CC="$(find_amd64_clang || true)"
if [[ -z "${AMD64_CC}" ]]; then
  echo "android/amd64 requires CGO + Android NDK x86_64-linux-android26-clang (set ANDROID_NDK_HOME or install NDK under ANDROID_HOME/ndk)." >&2
  exit 1
fi
echo "[2/3] Building android/amd64 (CGO=1, CC=${AMD64_CC}) -> ${OUT_BASE}/x86_64/libmagpie.so (version=${VERSION})..."
CGO_ENABLED=1 CC="${AMD64_CC}" GOOS=android GOARCH=amd64 go build \
  -tags "nogui packedassets grpcnotrace" \
  -trimpath \
  -ldflags="-s -w -X main.version=${VERSION} -checklinkname=0" \
  -o "${OUT_BASE}/x86_64/libmagpie.so" .
head -c 4 "${OUT_BASE}/x86_64/libmagpie.so" | grep -q $'\x7fELF' || { echo "x86_64 libmagpie.so is not ELF" >&2; exit 1; }
ls -lh "${OUT_BASE}/x86_64/libmagpie.so"
