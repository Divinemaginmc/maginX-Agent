#!/usr/bin/env bash
# Sign only the dedicated perf package. Do not pass passwords as command-line arguments.
set -euo pipefail
stage='SDK and inputs'
trap 'echo "::error title=Velocity signing::Failed at $stage" >&2' ERR
: "${PERF_STORE:?Path to persistent test PKCS12 required}" "${PERF_PASSWORD:?Password required}" "${PERF_CERT_SHA256:?Pinned certificate SHA-256 required}"
: "${ANDROID_HOME:?Android SDK required}"
tools=$(find "$ANDROID_HOME/build-tools" -name apksigner -printf '%h\n' | sort -V | tail -1)
input=${1:?Unsigned perf APK required}
out=${2:-release-artifacts}
mkdir -p "$out"
apk="$out/maginx-Agent-arm64-v8a-perf.apk"
stage='APK metadata'
"$tools/aapt2" dump badging "$input" > "$out/badging.txt"
grep -F "package: name='excp.rikkahub.perf'" "$out/badging.txt"
grep -Fx "application-label:'maginx-Agent'" "$out/badging.txt"
# Inspect actual APK contents: aapt2 can also list optional CPU features.
stage='ARM64 native libraries'
abis=$(unzip -Z1 "$input" | awk -F/ '$1=="lib" && /\.so$/ {print $2}' | sort -u)
[[ $abis == arm64-v8a ]]
if grep -q 'application-debuggable' "$out/badging.txt"; then exit 1; fi
stage='APK alignment'
"$tools/zipalign" -c -P 16 4 "$input"
stage='APK signing'
"$tools/apksigner" sign --ks-type PKCS12 --ks "$PERF_STORE" --ks-key-alias velocity --ks-pass env:PERF_PASSWORD \
  --key-pass env:PERF_PASSWORD --v4-signing-enabled false --out "$apk" "$input"
stage='APK signature verification'
"$tools/apksigner" verify --verbose --print-certs "$apk" | tee "$out/certificate.txt"
stage='signing certificate pin'
# The display format varies between Android build tools. Verify the encoded
# certificate itself, not a line selected from human-readable output.
java -cp "$tools/lib/apksigner.jar" "$(dirname "$0")/VerifyPerfSigner.java" "$apk" | tee -a "$out/certificate.txt"
stage='APK checksum'
(cd "$out" && sha256sum maginx-Agent-arm64-v8a-perf.apk | tee SHA256SUMS)
echo "::notice::Pinned signature verified. APK SHA-256: $(cut -d' ' -f1 "$out/SHA256SUMS")"
