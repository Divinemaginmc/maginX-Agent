#!/usr/bin/env bash
# Run on a trusted owner machine, never in hosted CI. Input is not echoed or saved.
set -euo pipefail
umask 077
store=${PERF_STORE:-"$HOME/.maginx/velocity.p12"}
case ${1:-} in
  create)
    if [[ -e $store ]]; then echo 'Existing test identity preserved.' >&2; exit 1; fi
    mkdir -p "$(dirname "$store")"
    keytool -genkeypair -keystore "$store" -storetype PKCS12 -alias velocity \
      -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Maginx Velocity Test'
    echo "Back up $store and its password securely. Never commit or share either."
    ;;
  configure)
    repo=Divinemaginmc/maginX-Agent
    read -rsp 'Velocity keystore password: ' PERF_PASSWORD; echo
    export PERF_PASSWORD
    pin=$(keytool -exportcert -alias velocity -keystore "$store" -storepass:env PERF_PASSWORD | openssl dgst -sha256 -r | cut -d' ' -f1)
    [[ ${#pin} == 64 ]]
    # Fail closed if the pin is different or we cannot inspect repo variables.
    existing=$(gh api --paginate "repos/$repo/actions/variables" --jq '.variables[] | select(.name=="PERF_CERT_SHA256") | .value')
    if [[ -n "$existing" && "$existing" != "$pin" ]]; then echo 'Refusing signing key rotation.' >&2; exit 1; fi
    gh variable set PERF_CERT_SHA256 --repo "$repo" --body "$pin"
    openssl base64 -A -in "$store" | gh secret set PERF_KEYSTORE_BASE64 --repo "$repo"
    printf %s "$PERF_PASSWORD" | gh secret set PERF_PASSWORD --repo "$repo"
    echo "Velocity signer SHA-256: $pin"
    ;;
  *) echo 'Usage: velocity-key.sh create | configure' >&2; exit 2 ;;
esac
