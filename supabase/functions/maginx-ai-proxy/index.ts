// Magin X OpenAI-compatible gateway. Provider credentials remain in Supabase Function
// secrets; the Android app receives only the Magin X auto-model alias.
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Cache-Control": "no-store",
};

const MAX_BODY_BYTES = 2 * 1024 * 1024;
const FUNCTION_NAME = "/maginx-ai-proxy/";
const AUTO_MODEL = "maginx-auto";

type ProviderConfig = {
  slug: string;
  baseUrl: string;
  apiKey?: string;
  model: string;
};
type Route = { provider: string; endpoint: string };

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json; charset=utf-8" },
  });
}

function openAiError(message: string, status: number, type = "server_error"): Response {
  return json({ error: { message, type, code: status } }, status);
}

function providerConfig(slug: string): ProviderConfig | null {
  switch (slug) {
    case "cloudflare": {
      const account = Deno.env.get("CLOUDFLARE_ACCOUNT_ID")?.trim() ?? "";
      const apiKey = Deno.env.get("CLOUDFLARE_API_TOKEN")?.trim() ?? "";
      if (!/^[a-zA-Z0-9_-]{8,80}$/.test(account) || !apiKey) return null;
      return {
        slug,
        baseUrl: `https://api.cloudflare.com/client/v4/accounts/${encodeURIComponent(account)}/ai/v1`,
        apiKey,
        model: "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
      };
    }
    case "pollinations":
      // Keyless OpenAI-compatible endpoint; deliberately omit account auth to avoid billing.
      return { slug, baseUrl: "https://text.pollinations.ai/openai", model: "openai-fast" };
    case "kilo":
      return { slug, baseUrl: "https://ai-gateway.kilo.ai/api/v1", model: "kilo-auto/free" };
    case "grexlabs":
      return { slug, baseUrl: "https://api.grexlabs.in/v1", model: "auto:free" };
    case "nvidia": {
      const apiKey = Deno.env.get("NVIDIA_API_KEY")?.trim() ?? "";
      return apiKey ? { slug, baseUrl: "https://integrate.api.nvidia.com/v1", apiKey, model: "meta/llama-3.3-70b-instruct" } : null;
    }
    case "groq": {
      const apiKey = Deno.env.get("GROQ_API_KEY")?.trim() ?? "";
      return apiKey ? { slug, baseUrl: "https://api.groq.com/openai/v1", apiKey, model: "llama-3.3-70b-versatile" } : null;
    }
    default:
      return null;
  }
}

// The branded Auto alias stays single in-app; the proxy cycles through eight model routes.
// Secret-backed Magin X providers are preferred, followed by keyless Pollinations, Kilo, and GrexLabs.
function configuredProviders(): ProviderConfig[] {
  const paid = ["groq", "nvidia", "cloudflare"]
    .map(providerConfig)
    .filter((provider): provider is ProviderConfig => provider !== null);
  const freeRoutes: Array<[string, string]> = [
    ["pollinations", "openai-fast"],
    ["pollinations", "openai"],
    ["kilo", "kilo-auto/free"],
    ["kilo", "openrouter/free"],
    ["grexlabs", "auto:free"],
  ];
  const keyless = freeRoutes.flatMap(([slug, model]) => {
    const provider = providerConfig(slug);
    return provider ? [{ ...provider, model }] : [];
  });
  return [...paid, ...keyless];
}

function resolveRoute(url: URL): Route | null {
  const marker = url.pathname.indexOf(FUNCTION_NAME);
  if (marker < 0) return null;
  const suffix = url.pathname.slice(marker + FUNCTION_NAME.length);
  const slash = suffix.indexOf("/");
  if (slash < 1) return null;
  const versionedEndpoint = suffix.slice(slash + 1);
  // OpenAI clients call .../<provider>/v1/chat/completions. The upstream base URLs
  // already include /v1, so strip the path's version segment before forwarding.
  const endpoint = versionedEndpoint.startsWith("v1/")
    ? versionedEndpoint.slice("v1/".length)
    : versionedEndpoint;
  return { provider: suffix.slice(0, slash), endpoint };
}

function autoModelCatalog(): Response {
  if (configuredProviders().length === 0) {
    return openAiError("Magin X AI is not configured yet. Try again later.", 503);
  }
  return json({
    object: "list",
    data: [{ id: AUTO_MODEL, object: "model", created: 0, owned_by: "maginx" }],
  });
}

async function forward(
  req: Request,
  config: ProviderConfig,
  endpoint: string,
  body?: string,
): Promise<Response> {
  const controller = new AbortController();
  // Bound each upstream's connection/header wait so the Auto chain can fail over promptly.
  const timeout = setTimeout(() => controller.abort(), endpoint === "models" ? 10_000 : 12_000);
  try {
    return await fetch(`${config.baseUrl}/${endpoint}`, {
      method: req.method,
      headers: {
        ...(config.apiKey ? { Authorization: `Bearer ${config.apiKey}` } : {}),
        Accept: req.headers.get("accept")?.includes("text/event-stream")
          ? "text/event-stream"
          : "application/json",
        ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      },
      body,
      redirect: "manual",
      signal: controller.signal,
    });
  } finally {
    clearTimeout(timeout);
  }
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  const route = resolveRoute(new URL(req.url));
  if (!route || !["models", "chat/completions"].includes(route.endpoint)) {
    return openAiError("Unsupported proxy route.", 404, "invalid_request_error");
  }
  const isModels = route.endpoint === "models";
  if ((isModels && req.method !== "GET") || (!isModels && req.method !== "POST")) {
    return openAiError("Unsupported method.", 405, "invalid_request_error");
  }

  const isAuto = route.provider === "auto";
  const config = isAuto ? null : providerConfig(route.provider);
  if (!isAuto && !config) {
    return openAiError("This provider is not configured on Magin X Cloud.", 503);
  }
  if (isAuto && isModels) return autoModelCatalog();

  let requestBody: string | undefined;
  if (!isModels) {
    const declaredSize = Number(req.headers.get("content-length") ?? "0");
    if (declaredSize > MAX_BODY_BYTES) return openAiError("Request is too large.", 413, "invalid_request_error");
    requestBody = await req.text();
    if (new TextEncoder().encode(requestBody).byteLength > MAX_BODY_BYTES) {
      return openAiError("Request is too large.", 413, "invalid_request_error");
    }
    let parsed: unknown;
    try {
      parsed = JSON.parse(requestBody);
    } catch {
      return openAiError("Invalid JSON request.", 400, "invalid_request_error");
    }
    if (!parsed || typeof parsed !== "object" || !Array.isArray((parsed as { messages?: unknown }).messages)) {
      return openAiError("A messages array is required.", 400, "invalid_request_error");
    }
    if (isAuto && (parsed as { model?: unknown }).model !== AUTO_MODEL) {
      return openAiError("Use the Magin X Auto model.", 400, "invalid_request_error");
    }
    if (isAuto && isSimpleConversation((parsed as { messages: unknown[] }).messages)) {
      const request = parsed as Record<string, unknown>;
      // Keep ordinary greetings conversational; do not expose tool schemas for small talk.
      delete request.tools;
      delete request.tool_choice;
      delete request.parallel_tool_calls;
      requestBody = JSON.stringify(request);
    }
  }

  if (isAuto) {
    const candidates = configuredProviders();
    if (candidates.length === 0) {
      return openAiError("Magin X AI is not configured yet. Try again later.", 503);
    }
    let lastStatus = 503;
    for (const candidate of candidates) {
      let upstream: Response;
      try {
        const parsed = JSON.parse(requestBody!) as Record<string, unknown>;
        const routedBody = JSON.stringify({ ...parsed, model: candidate.model });
        upstream = await forward(req, candidate, route.endpoint, routedBody);
      } catch {
        continue;
      }
      if (upstream.status >= 300 && upstream.status < 400) {
        await upstream.body?.cancel().catch(() => undefined);
        lastStatus = 502;
        continue;
      }
      if (upstream.ok) return new Response(upstream.body, {
        status: upstream.status,
        headers: responseHeaders(upstream),
      });
      lastStatus = upstream.status;
      // Never return an upstream error body (it can contain provider details). Try the next
      // configured secret-backed route for rate limits, temporary failures and model mismatch.
      await upstream.body?.cancel().catch(() => undefined);
    }
    return openAiError("Magin X AI providers are temporarily unavailable. Please retry shortly.",
      lastStatus >= 500 ? 502 : lastStatus);
  }

  let upstream: Response;
  try {
    upstream = await forward(req, config!, route.endpoint, requestBody);
  } catch {
    return openAiError("Provider did not respond. Try again shortly.", 502);
  }
  if (upstream.status >= 300 && upstream.status < 400) {
    await upstream.body?.cancel().catch(() => undefined);
    return openAiError("Provider returned an unsupported redirect.", 502);
  }
  return new Response(upstream.body, { status: upstream.status, headers: responseHeaders(upstream) });
});

function isSimpleConversation(messages: unknown[]): boolean {
  let lastUser: Record<string, unknown> | null = null;
  for (let index = messages.length - 1; index >= 0; index--) {
    const candidate = messages[index];
    if (!candidate || typeof candidate !== "object" || Array.isArray(candidate)) continue;
    if ((candidate as Record<string, unknown>).role === "user") {
      lastUser = candidate as Record<string, unknown>;
      break;
    }
  }
  if (!lastUser) return false;
  const content = lastUser.content;
  let text: string;
  if (typeof content === "string") {
    text = content;
  } else if (Array.isArray(content)) {
    if (content.some((part) => !part || typeof part !== "object" ||
      !["text", "input_text"].includes(String((part as Record<string, unknown>).type)))) return false;
    text = content.map((part) => String((part as Record<string, unknown>).text ?? "")).join(" ");
  } else {
    return false;
  }
  const normalized = text.toLowerCase().replace(/[^a-z0-9 ]/g, " ").replace(/ +/g, " ").trim();
  return new Set([
    "hi", "hello", "hey", "hiya", "howdy", "yo", "hi there", "hello there",
    "good morning", "good afternoon", "good evening", "good night",
    "how are you", "how are you doing", "whats up", "thanks", "thank you", "ok", "okay", "cool", "nice",
  ]).has(normalized);
}

function responseHeaders(upstream: Response): Headers {
  const headers = new Headers(corsHeaders);
  const contentType = upstream.headers.get("content-type");
  if (contentType) headers.set("Content-Type", contentType);
  if (contentType?.includes("text/event-stream")) {
    headers.set("Cache-Control", "no-cache, no-transform");
    headers.set("X-Accel-Buffering", "no");
  }
  return headers;
}
