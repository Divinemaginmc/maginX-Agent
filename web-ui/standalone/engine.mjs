// A stateless text stream for the standalone UI. No shared conversation state, API keys or logs.
import { createRequire } from "node:module";
import { fileURLToPath, pathToFileURL } from "node:url";
import { availableParallelism } from "node:os";
import { existsSync } from "node:fs";

const modelPath = fileURLToPath(new URL("./.cache/qwen3-0.6b.gguf", import.meta.url));
const modes = {
  fast: { prompt: "Be direct and concise.", temperature: 0.55, maxTokens: 420 },
  detailed: {
    prompt: "Provide a clear, structured answer with explanations and specific examples.",
    temperature: 0.65,
    maxTokens: 900,
  },
  creative: {
    prompt: "Be inventive and specific. Offer original ideas in engaging language.",
    temperature: 0.94,
    maxTokens: 680,
  },
};
let engine;
let busy = false;

async function loadEngine() {
  const runtime = createRequire(modelPath).resolve("node-llama-cpp");
  const { getLlama, LlamaChatSession, QwenChatWrapper } = await import(pathToFileURL(runtime).href);
  const llama = await getLlama({ gpu: false, build: "never" });
  const model = await llama.loadModel({ modelPath });
  return { model, LlamaChatSession, QwenChatWrapper };
}

function badRequest(res, status, message) {
  res.writeHead(status, { "Content-Type": "text/plain; charset=utf-8" }).end(message);
}

export async function chat(req, res) {
  if (req.method === "GET") {
    let installed = existsSync(modelPath);
    try {
      createRequire(modelPath).resolve("node-llama-cpp");
    } catch {
      installed = false;
    }
    res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" });
    return res.end(JSON.stringify({ installed }));
  }
  if (req.method !== "POST" || !req.headers["content-type"]?.startsWith("application/json")) {
    return badRequest(res, 405, "POST JSON required");
  }
  if (!existsSync(modelPath)) {
    return badRequest(
      res,
      503,
      "No model installed. Run npm run setup:local in web-ui, then try again.",
    );
  }
  let body = "";
  req.setEncoding("utf8");
  for await (const chunk of req) {
    body += chunk;
    if (body.length > 48000) return badRequest(res, 413, "Please shorten your message.");
  }
  let input;
  try {
    input = JSON.parse(body);
  } catch {
    return badRequest(res, 400, "Invalid JSON.");
  }
  const { messages, mode } = input ?? {};
  if (
    !Array.isArray(messages) ||
    !messages.length ||
    messages.length > 16 ||
    messages.some((m) => !["USER", "ASSISTANT"].includes(m?.role) || typeof m?.text !== "string") ||
    messages.at(-1).role !== "USER" ||
    !Object.hasOwn(modes, mode)
  ) {
    return badRequest(res, 400, "Invalid chat request.");
  }
  if (busy) return badRequest(res, 429, "The model is busy. Try again in a moment.");
  busy = true;
  const abort = new AbortController();
  res.on("close", () => abort.abort());
  const timeout = setTimeout(() => abort.abort(), 90_000);
  let context;
  try {
    engine ??= await loadEngine();
    const { model, LlamaChatSession, QwenChatWrapper } = engine;
    const { prompt, temperature, maxTokens } = modes[mode];
    const history = [];
    let tokens = 0;
    // Trim old turns, never silently truncate the current request or its attachments.
    for (const message of messages.reverse()) {
      tokens += model.tokenize(message.text).length + 16;
      if (tokens + maxTokens + 128 > 4096) break;
      history.unshift(message);
    }
    if (!history.length)
      return badRequest(
        res,
        413,
        "That message is too long for this model. Try a shorter excerpt.",
      );
    const last = history.pop();
    if (history[0]?.role === "ASSISTANT") history.shift();
    abort.signal.throwIfAborted();
    // A fresh KV cache per request keeps clients isolated. Reuse only the memory-mapped weights.
    context = await model.createContext({
      contextSize: 4096,
      threads: Math.min(4, availableParallelism()),
    });
    const session = new LlamaChatSession({
      contextSequence: context.getSequence(),
      chatWrapper: new QwenChatWrapper({ thoughts: "discourage" }),
    });
    session.setChatHistory([
      {
        type: "system",
        text: `You are Maginx, a helpful AI assistant. ${prompt} Answer in the user's language. You have no access to the web or device tools.`,
      },
      ...history.map(({ role, text }) =>
        role === "USER" ? { type: "user", text } : { type: "model", response: [text] },
      ),
    ]);
    res.writeHead(200, {
      "Content-Type": "text/plain; charset=utf-8",
      "Cache-Control": "no-store, no-transform",
      "X-Accel-Buffering": "no",
    });
    res.flushHeaders();
    await session.prompt(last.text, {
      maxTokens,
      temperature,
      topK: 20,
      topP: 0.85,
      signal: abort.signal,
      onTextChunk: (text) => {
        if (!res.destroyed) res.write(text);
      },
    });
    res.end();
  } finally {
    clearTimeout(timeout);
    busy = false;
    await context?.dispose();
  }
}
