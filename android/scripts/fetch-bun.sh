#!/usr/bin/env bash
set -euo pipefail

BUN_VERSION="${BUN_VERSION:-1.5.0}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CACHE_DIR="${REPO_ROOT}/android/.cache/bun"
OUT_BASE="${REPO_ROOT}/android/app/src/full/jniLibs"
mkdir -p "${CACHE_DIR}"

fetch_one() {
  local name="$1" abi="$2" want="$3"
  local zip="${CACHE_DIR}/${name}"
  local url="https://github.com/oven-sh/bun/releases/download/bun-v${BUN_VERSION}/${name}"
  if [[ ! -f "${zip}" ]]; then
    echo "Downloading ${url} ..."
    curl -fsSL -o "${zip}" "${url}"
  fi
  local got
  got="$( (sha256sum "${zip}" 2>/dev/null || shasum -a 256 "${zip}") | awk '{print tolower($1)}' )"
  if [[ "${got}" != "${want}" ]]; then
    rm -f "${zip}"
    echo "SHA-256 mismatch for ${name}: got ${got}, want ${want}" >&2
    exit 1
  fi
  echo "SHA-256 verified for ${name}"
  local dir="${OUT_BASE}/${abi}"
  mkdir -p "${dir}"
  local entry="${name%.zip}/bun"
  unzip -p "${zip}" "${entry}" > "${dir}/libmagpie_bun.so"
  chmod 0755 "${dir}/libmagpie_bun.so"
  head -c 4 "${dir}/libmagpie_bun.so" | grep -q $'\x7fELF' || { echo "${dir}/libmagpie_bun.so is not ELF" >&2; exit 1; }
  ls -lh "${dir}/libmagpie_bun.so"
}

fetch_one "bun-linux-aarch64-android.zip" "arm64-v8a" "9610f78e357d65578f6ce79f0737c8b7ac9e4f0388df43f9986da330b58552df"
fetch_one "bun-linux-x64-android-baseline.zip" "x86_64" "3f2dd66e873a68f19608068669e6c40d8da73d66e3b84e63bf7353d1151bce41"
