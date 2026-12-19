# Velocity · physical Android performance testing

Use `perf`, not `debug`, to assess speed. This release-derived ARM64 test app has its own package (`excp.rikkahub.perf`), is non-debuggable and shell-profileable, uses the release library variants and R8, and has no production signing config. AGP 9.3 unified optimization supplies the optimized Android defaults and resource shrinking; `src/main/keepRules` protects serialization, databases, JNI and reflection. `src/perf/keepRules` adds native boundaries and strips verbose/debug logging. Preserve the project’s existing readable-name policy. The app uses CMake for llama.cpp and workspace; there is no Cargo build or video editing engine in this tree.

## One-time signing setup (owner machine only)

Use a trusted computer with JDK 17, Bash, OpenSSL and an authenticated, current `gh` CLI with permission to manage Actions secrets and variables in `Divinemaginmc/maginX-Agent`. Do not paste a password or keystore into chat. Inspect the scripts before running them. From the checkout:

```bash
bash scripts/velocity-key.sh create
bash scripts/velocity-key.sh configure
```

The first command creates a private PKCS12 outside the repo at `~/.maginx/velocity.p12` (override with `PERF_STORE`). Back it up securely, including its password. The second uploads only to Actions secrets `PERF_KEYSTORE_BASE64`, `PERF_PASSWORD` and pins the public certificate digest in `PERF_CERT_SHA256`. Protect repository write access and review any workflow changes before giving a branch access to test credentials. Never use a release key. Re-run **all jobs** of the latest trusted branch build after provisioning. No store publication is needed.

Download `maginx-Agent-Velocity-arm64` from Actions, extract and run `sha256sum -c SHA256SUMS`. Compare `certificate.txt` with your pinned certificate before installing. `adb install -r maginx-Agent-arm64-v8a-perf.apk` updates a previous Velocity install signed with the same certificate and a compatible version code. Neither release nor the old `.debug` installation is overwritten. Data does not automatically migrate; export/import via the app. Avoid uninstalling an existing app to bypass a signing error. Signature-protected companion apps require a matching test signer.

Without credentials CI produces **Velocity-UNSIGNED-arm64**, not an installable APK. To sign locally instead, on Linux with Android build tools 35+ and the same persistent key:

```bash
export PERF_STORE="$HOME/.maginx/velocity.p12"
read -rsp 'Test password: ' PERF_PASSWORD; echo; export PERF_PASSWORD
export PERF_CERT_SHA256=$(keytool -exportcert -alias velocity -keystore "$PERF_STORE" -storepass:env PERF_PASSWORD | openssl dgst -sha256 -r | cut -d' ' -f1)
bash scripts/sign-perf.sh /path/to/app-arm64-v8a-perf-unsigned.apk
unset PERF_PASSWORD
```

## Measurement protocol

On a dedicated, unlocked, unthrottled physical ARM64 phone (Android 10+, preferably 12+ for frame overruns), install the signed perf package first. Keep OS version, refresh rate, animation scale, model, chat fixture and thermal conditions identical across commits. Test first launch separately from a populated account. Avoid production data. The independent `:velocity` instrumentation host targets the installed package and does not need its signing key.

```bash
adb shell dumpsys package excp.rikkahub.perf | grep -i flags
./gradlew :velocity:connectedDebugAndroidTest
```

Only the instrumentation host is debug. `VelocityBenchmark` records ten launches per scenario, cold with no compilation, cold with the required baseline profile, and warm with that profile. Compare TTID and frame timings (median and tails), not network response time. Macrobenchmark changes compilation state; use a test device. Inspect the benchmark JSON and per-iteration Perfetto traces under `velocity/build/outputs/connected_android_test_additional_output/`. Never commit traces: they may contain sensitive data. The checked-in startup/baseline rules are hand-authored seeds, not measured coverage. CI checks the packaged binary profiles and primary dex; the profiled runs must succeed on device before claiming ART installation or improvement.

For a repeatable stress pass use the same long conversation, open the drawer, fling through history, focus/dismiss the IME, stream Markdown and scroll up during generation. Compare `adb shell dumpsys gfxinfo excp.rikkahub.perf framestats` and `adb shell dumpsys meminfo excp.rikkahub.perf` before and after; inspect main-thread disk work, GC, frame deadlines and background wakeups in Perfetto. Repeat with screenshots, text attachments and a branch switch. Keep model inference, cold startup and warm UI timings separate. No speed or memory target is a measured result until recorded on hardware.

## Android-only key setup

Use the standalone **Velocity.html** in an up-to-date Chrome tab, not the source template or a GitHub code view. The file bundles its dependencies, has no upload endpoint, and can be used offline. Use a trusted device and a verified copy. Never use a production key. To reproduce the standalone file from this checkout:

```sh
npm install --prefix build/velocity-tools --ignore-scripts --no-audit --no-fund node-forge@1.4.4
node scripts/velocity-mobile/build.mjs build/velocity-tools/node_modules/node-forge Velocity.html
```

1. Choose **Create my test key** once. Save the random password in a password manager and the encrypted `velocity.p12` separately. If Android reloads the tab, choose **Resume with a saved backup**. The password cannot be recovered from the file.
2. On the [repository Actions secrets page](https://github.com/Divinemaginmc/maginX-Agent/settings/secrets/actions), create `PERF_KEYSTORE_BASE64` with the encrypted key value and `PERF_PASSWORD` with the saved password. Use repository secrets, not variables.
3. On the [Actions variables page](https://github.com/Divinemaginmc/maginX-Agent/settings/variables/actions), create `PERF_CERT_SHA256` with the public fingerprint. Do not replace a previously configured identity. Review the workflow and restrict write access before provisioning.
4. Clear the page and clipboard history. Re-run all jobs for the trusted perf build. No private data should be pasted into chat, a GitHub issue, the repository or a workflow log.
