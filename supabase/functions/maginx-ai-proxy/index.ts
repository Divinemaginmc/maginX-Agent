// Server-side OpenAI-compatible gateway for Magin X provider presets.
// Provider credentials stay in Supabase Function secrets and are never sent to the app.
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Cache-Control": "no-store",
};

const MAX_BODY_BYTES = 2 * 1024 * 1024;
const FUNCTION_NAME = "/maginx-ai-proxy/";

type ProviderConfig = { baseUrl: string; apiKey: string };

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
        baseUrl: `https://api.cloudflare.com/client/v4/accounts/${encodeURIComponent(account)}/ai/v1`,
        apiKey,
      };
    }
    case "pollinations": {
      const apiKey = Deno.env.get("POLLINATIONS_API_KEY")?.trim() ?? "";
      return apiKey ? { baseUrl: "https://gen.pollinations.ai/v1", apiKey } : null;
    }
    case "nvidia": {
      const apiKey = Deno.env.get("NVIDIA_API_KEY")?.trim() ?? "";
      return apiKey ? { baseUrl: "https://integrate.api.nvidia.com/v1", apiKey } : null;
    }
    case "groq": {
      const apiKey = Deno.env.get("GROQ_API_KEY")?.trim() ?? "";
      return apiKey ? { baseUrl: "https://api.groq.com/openai/v1", apiKey } : null;
    }
    default:
      return null;
  }
}

function resolveRoute(url: URL): { provider: string; endpoint: string } | null {
  const marker = url.pathname.indexOf(FUNCTION_NAME);
  if (marker < 0) return null;
  const suffix = url.pathname.slice(marker + FUNCTION_NAME.length);
  const slash = suffix.indexOf("/");
  if (slash < 1) return null;
  return { provider: suffix.slice(0, slash), endpoint: suffix.slice(slash + 1) };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  const route = resolveRoute(new URL(req.url));
  if (!route || !["v1/models", "v1/chat/completions"].includes(route.endpoint)) {
    return openAiError("Unsupported proxy route.", 404, "invalid_request_error");
  }
  const config = providerConfig(route.provider);
  if (!config) return openAiError("This provider is not configured on Magin X Cloud.", 503);

  const isModels = route.endpoint === "v1/models";
  if ((isModels && req.method !== "GET") || (!isModels && req.method !== "POST")) {
    return openAiError("Unsupported method.", 405, "invalid_request_error");
  }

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
  }

  const target = `${config.baseUrl}/${route.endpoint}`;
  let upstream: Response;
  try {
    upstream = await fetch(target, {
      method: req.method,
      headers: {
        Authorization: `Bearer ${config.apiKey}`,
        Accept: req.headers.get("accept")?.includes("text/event-stream")
          ? "text/event-stream"
          : "application/json",
        ...(isModels ? {} : { "Content-Type": "application/json" }),
      },
      body: requestBody,
      redirect: "manual",
      signal: AbortSignal.timeout(isModels ? 15_000 : 150_000),
    });
  } catch {
    return openAiError("Provider did not respond. Try again shortly.", 502);
  }

  // Do not forward credentials through upstream redirects.
  if (upstream.status >= 300 && upstream.status < 400) {
    return openAiError("Provider returned an unsupported redirect.", 502);
  }
  const headers = new Headers(corsHeaders);
  const contentType = upstream.headers.get("content-type");
  if (contentType) headers.set("Content-Type", contentType);
  if (upstream.headers.get("content-type")?.includes("text/event-stream")) {
    headers.set("Cache-Control", "no-cache, no-transform");
    headers.set("X-Accel-Buffering", "no");
  }
  return new Response(upstream.body, { status: upstream.status, headers });
});
