#!/usr/bin/env bash
# Sign only the dedicated perf package. Do not pass passwords as command-line arguments.
set -euo pipefail
: "${PERF_STORE:?Path to persistent test PKCS12 required}" "${PERF_PASSWORD:?Password required}" "${PERF_CERT_SHA256:?Pinned certificate SHA-256 required}"
: "${ANDROID_HOME:?Android SDK required}"
tools=$(find "$ANDROID_HOME/build-tools" -name apksigner -printf '%h\n' | sort -V | tail -1)
input=${1:?Unsigned perf APK required}
out=${2:-release-artifacts}
mkdir -p "$out"
apk="$out/maginx-Agent-arm64-v8a-perf.apk"
"$tools/aapt2" dump badging "$input" > "$out/badging.txt"
grep -F "package: name='excp.rikkahub.perf'" "$out/badging.txt"
grep -Fx "application-label:'maginx-Agent'" "$out/badging.txt"
grep -Fx "native-code: 'arm64-v8a'" "$out/badging.txt"
if grep -q 'application-debuggable' "$out/badging.txt"; then exit 1; fi
"$tools/zipalign" -c -P 16 4 "$input"
"$tools/apksigner" sign --ks "$PERF_STORE" --ks-key-alias velocity --ks-pass env:PERF_PASSWORD \
  --key-pass env:PERF_PASSWORD --v4-signing-enabled false --out "$apk" "$input"
"$tools/apksigner" verify --verbose --print-certs "$apk" | tee "$out/certificate.txt"
actual=$(awk '/^Signer #1 certificate SHA-256 digest:/ {print $NF}' "$out/certificate.txt")
[[ ${#actual} == 64 && "$actual" == "${PERF_CERT_SHA256,,}" ]] || { echo 'Unexpected test signing identity' >&2; exit 1; }
(cd "$out" && sha256sum maginx-Agent-arm64-v8a-perf.apk | tee SHA256SUMS)
