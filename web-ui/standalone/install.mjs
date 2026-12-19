// Opt-in, CPU-only installation. No model or native Node dependency ships in the APK.
import { execFileSync } from "node:child_process";
import { createHash } from "node:crypto";
import { appendFileSync, mkdirSync, readFileSync, renameSync, rmSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { join } from "node:path";

const dir = fileURLToPath(new URL("./.cache/", import.meta.url));
mkdirSync(dir, { recursive: true });
const platform = `${process.platform.replace("darwin", "mac").replace("win32", "win")}-${process.arch}`;
const packages = Array.from({ length: 5 }, (_, i) => `tripilot-model-qwen-part-${i + 1}`);
const runtime = "3.22.4";
console.log("Installing the optional Qwen3 0.6B model and inference runtime (~460 MB)…");
execFileSync(
  process.platform === "win32" ? "npm.cmd" : "npm",
  [
    "install",
    "--prefix",
    dir,
    "--ignore-scripts",
    "--no-fund",
    "--no-audit",
    "--no-save",
    "--omit=optional",
    `node-llama-cpp@${runtime}`,
    `@node-llama-cpp/${platform === "mac-arm64" ? "mac-arm64-metal" : platform}@${runtime}`,
    ...packages.map((name) => `${name}@0.1.0-alpha.1`),
  ],
  { stdio: "inherit", shell: process.platform === "win32" },
);

// The npm packages are data only. Verify the complete Q4_K_M GGUF before loading it.
const digest = createHash("sha256");
const tmp = join(dir, "model.tmp");
rmSync(tmp, { force: true });
for (const name of packages) {
  const fragment = readFileSync(join(dir, "node_modules", name, "artifacts/weights.part"));
  digest.update(fragment);
  appendFileSync(tmp, fragment);
}
if (digest.digest("hex") !== "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a") {
  rmSync(tmp);
  throw new Error("Unexpected model checksum");
}
renameSync(tmp, join(dir, "qwen3-0.6b.gguf"));
console.log("maginx-Agent is ready. Run npm run dev.");
