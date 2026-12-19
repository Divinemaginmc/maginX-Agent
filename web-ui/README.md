# maginx-Agent web client

A React Router SPA with two transports. Both share the composer, chat timeline, history drawer and artwork. Use **Node 22.12+**. The commands below run from the **repository root**.

## Standalone preview (no phone or API key)

```sh
npm run setup       # installs the pinned web dependencies, CPU runtime and model
npm run dev         # development server
# Or, for a preview of the optimized build:
npm run build
npm run preview
```

`npm run setup` uses pnpm 10 through npx for the UI, then runs `npm run setup:local`. The latter installs a prebuilt `node-llama-cpp` runtime for the host and reconstructs a verified Qwen3 0.6B GGUF in `web-ui/standalone/.cache/`. Budget ~460 MB of downloads for inference, ~850 MB on disk including the fragments. Remove that ignored directory with the server stopped to uninstall it. Do not commit it or serve it as a web asset.

- Chat history, folders and branches live in the current browser's IndexedDB. Clearing site data removes them. Export important chats from the **+** menu first.
- For each reply, the browser posts the selected recent messages and attached text to `/api/local/chat` on the app server. Inference runs on that machine, **not** in the phone browser. The server reuses model weights, not chat state. It streams the reply and cancels on disconnect. This is a single-user development/preview server with no authentication. Keep it on a trusted network; do not expose it as a public production API.
- **Fast**, **Detailed** and **Creative** tune the same small text model. It does not run Android tools or search the web. Files must be UTF-8 text or source code, up to 12 KB each. Replies and input share a 4,096-token window. Shorten large excerpts if they don't fit. The mic uses the browser's speech recognition when available; that service may send audio to the browser vendor and needs microphone permission and a secure context.
- In **Settings**, **Check connection** checks for the local weights and runtime without sending chat data or generating a reply. If missing, run `npm run setup:local` on the server. The response mode picker syncs with the composer.
- Dictation shows a live transcript. Cancel restores the original draft; stopping keeps it for review. On supported browsers, the speaker below a reply reads its text aloud via the browser’s speech service, which may use a network voice.
- The static client alone cannot generate replies. Use the preview command above, not a static file server.

## Android companion (no Node model)

The Android app serves the embedded client and its Ktor API. Open the web server settings on the phone, enable authentication and use the address shown there. This mode uses the phone's assistants, providers, file handling and tool settings. It does not read standalone browser chats.

For UI development against a phone, install the UI only and provide the Android server's origin to Vite:

```sh
npx --yes pnpm@10.34.10 --dir web-ui install --frozen-lockfile
MAGINX_PHONE_URL=http://PHONE_LAN_ADDRESS:PORT npm run dev
```

`MAGINX_PHONE_URL` is a server-side development proxy target, not a browser URL. Unset it when switching back to standalone. Gradle runs **`web-ui`'s** `build` script, not the standalone root build. To test just that step:

```sh
npm --prefix web-ui run build   # writes web/src/main/resources/static for Ktor
npm run typecheck
npm test                        # no model download required
```

Both build modes replace `web-ui/build/client`. Run `npm run build` again before `npm run preview` if you last built the Android client.

## Assets and licenses

- The folded M is [maginx.svg](public/maginx.svg). `app/brand.ts` imports the same compact WebPs used by [Android](../app/src/main/res/drawable-nodpi). Changing those files also invalidates the Gradle web build.
- `maginx-sans.woff2` is a Latin subset of the repository's Google Sans Flex. `noto-ui-sc.woff2` is a fallback subset of Noto Sans SC (`@fontsource/noto-sans-sc` 5.3.2, Simplified Chinese, weight 400) covering the Chinese UI strings. Both are licensed under the [SIL OFL 1.1](public/fonts-OFL.txt).
- Optional model: [Qwen3-0.6B](https://huggingface.co/Qwen/Qwen3-0.6B) by Qwen, [Q4_K_M GGUF](https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/tree/50968a4468ef4233ed78cd7c3de230dd1d61a56b) by Unsloth, Apache-2.0. The installer uses the five `tripilot-model-qwen-part-*` 0.1.0-alpha.1 data fragments with lifecycle scripts disabled and checks the combined SHA-256 against `ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a`. Neither weights nor the CPU runtime are included in the APK or browser bundle.
