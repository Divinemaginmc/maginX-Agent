#!/usr/bin/env bash
# Verify the same identity before compilation and again before signing. Do not
# print input values, secret-derived diagnostics or the contents of the store.
set -euo pipefail
fail() { echo "::error title=Velocity signing::$1" >&2; exit 1; }
if [[ -z "${PERF_KEYSTORE_BASE64:-}${PERF_PASSWORD:-}${PERF_CERT_SHA256:-}" ]]; then
  echo '::warning::No Velocity identity configured. Unsigned artifact only.'
  exit 0
fi
[[ -n ${PERF_KEYSTORE_BASE64:-} ]] || fail 'Missing repository secret PERF_KEYSTORE_BASE64.'
[[ -n ${PERF_PASSWORD:-} ]] || fail 'Missing repository secret PERF_PASSWORD.'
[[ -n ${PERF_CERT_SHA256:-} ]] || fail 'Missing repository variable PERF_CERT_SHA256. Use Actions variables, not secrets.'
PERF_CERT_SHA256=$(printf %s "$PERF_CERT_SHA256" | tr -d '[:space:]:' | tr A-F a-f)
[[ $PERF_CERT_SHA256 =~ ^[0-9a-f]{64}$ ]] || fail 'PERF_CERT_SHA256 must contain the certificate fingerprint (64 hexadecimal characters).'
umask 077
PERF_STORE=$(mktemp "$RUNNER_TEMP/velocity.XXXXXX")
export PERF_STORE
trap 'rm -f "$PERF_STORE"' EXIT
printf %s "$PERF_KEYSTORE_BASE64" | tr -d '[:space:]' | base64 --decode > "$PERF_STORE" 2>/dev/null || fail 'PERF_KEYSTORE_BASE64 is not valid base64. Copy the complete encrypted key value.'
unset PERF_KEYSTORE_BASE64
[[ -s $PERF_STORE ]] || fail 'Empty test keystore.'
openssl asn1parse -inform DER -in "$PERF_STORE" >/dev/null 2>&1 || fail 'The decoded keystore is not intact. Use the original .p12 backup.'
# A mobile clipboard may append a line break; never trim spaces in a password.
PERF_PASSWORD=${PERF_PASSWORD%$'\n'}
PERF_PASSWORD=${PERF_PASSWORD%$'\r'}
actual=$(keytool -exportcert -storetype PKCS12 -keystore "$PERF_STORE" -alias velocity -storepass:env PERF_PASSWORD 2>/dev/null | sha256sum | cut -d' ' -f1) || fail 'Unable to unlock the velocity certificate. Check the original .p12 file and matching PERF_PASSWORD.'
[[ $actual == "$PERF_CERT_SHA256" ]] || fail 'The certificate does not match PERF_CERT_SHA256. Verify the original backup and pin; do not rotate the key.'
if [[ $1 == check ]]; then
  keytool -certreq -alias velocity -keystore "$PERF_STORE" -storetype PKCS12 -storepass:env PERF_PASSWORD -keypass:env PERF_PASSWORD >/dev/null 2>&1 || fail 'Cannot use the private key with this password.'
  echo '::notice::Test private key and pinned certificate verified.'
elif [[ $1 == sign ]]; then
  bash scripts/sign-perf.sh "$PERF_INPUT"
  echo 'verified=true' >> "$GITHUB_OUTPUT"
  echo 'Verified ARM64 perf APK and pinned certificate:' >> "$GITHUB_STEP_SUMMARY"
  cat release-artifacts/SHA256SUMS >> "$GITHUB_STEP_SUMMARY"
else
  fail 'Unknown signing task.'
fi
