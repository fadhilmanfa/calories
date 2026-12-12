// Runs the app's AI requests (meal scan, manual entry, insights) for Pro and Free users with the shared
// key in public.ai_config, so the key never reaches the app. ai_claim_server_call decides who may call:
// Pro (subscription or voucher) within pro_daily_limit, everyone else by spending one ad credit.
import { createClient } from "jsr:@supabase/supabase-js@2";

// Only the app's own features; anything else would turn the shared key into a free general chatbot.
const FEATURES = new Set(["Food scan", "Manual entry", "Analysis insights"]);
const MAX_TEXT = 40_000;
const MAX_IMAGE_BASE64 = 2_000_000; // the app sends JPEGs of at most 1024 px

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });

/** Legacy plain env var first, then the named-keys JSON that newer projects expose. */
function envKey(legacy: string, named: string): string | undefined {
  const plain = Deno.env.get(legacy);
  if (plain) return plain;
  try {
    return JSON.parse(Deno.env.get(named) ?? "{}")["default"];
  } catch {
    return undefined;
  }
}

// `reason` lets the app offer the right way out (watch an ad, go Pro, wait).
const LIMIT_MESSAGES: Record<string, string> = {
  no_credits: "You're out of free scans. Watch a short ad or go Pro to continue.",
  pro_limit: "You've reached today's Pro limit. Try again tomorrow.",
  global_limit: "AI is busy today. Try again later or use your own API key.",
};

type Input = {
  feature: string;
  system: string;
  user_text: string;
  image_base64: string | null;
  schema_name: string;
  schema: Record<string, unknown>;
  json_instruction: string;
};

function parseInput(body: Record<string, unknown>): Input | null {
  const str = (key: string, max: number) =>
    typeof body[key] === "string" && (body[key] as string).length <= max ? body[key] as string : null;
  const feature = str("feature", 100);
  const system = str("system", MAX_TEXT);
  const userText = str("user_text", MAX_TEXT);
  const schemaName = str("schema_name", 100);
  const jsonInstruction = str("json_instruction", MAX_TEXT) ?? "";
  const image = body.image_base64 == null ? null : str("image_base64", MAX_IMAGE_BASE64);
  const schema = body.schema && typeof body.schema === "object" ? body.schema as Record<string, unknown> : null;
  if (!feature || !FEATURES.has(feature) || system === null || userText === null || !schemaName || !schema) return null;
  if (body.image_base64 != null && image === null) return null;
  return { feature, system, user_text: userText, image_base64: image, schema_name: schemaName, schema, json_instruction: jsonInstruction };
}

async function callProvider(endpoint: string, apiKey: string, model: string, input: Input): Promise<Response> {
  const userContent: unknown[] = [];
  if (input.image_base64) {
    userContent.push({ type: "image_url", image_url: { url: `data:image/jpeg;base64,${input.image_base64}` } });
  }
  userContent.push({ type: "text", text: input.user_text });
  const body: Record<string, unknown> = {
    model,
    max_tokens: 4000,
    messages: [
      { role: "system", content: `${input.system}\n${input.json_instruction}` },
      { role: "user", content: userContent },
    ],
  };
  const url = `${endpoint.replace(/\/+$/, "")}/chat/completions`;
  const post = (payload: unknown) =>
    fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${apiKey}` },
      body: JSON.stringify(payload),
    });
  const response = await post({
    ...body,
    response_format: { type: "json_schema", json_schema: { name: input.schema_name, strict: true, schema: input.schema } },
  });
  // Same fallback as the app: some models reject structured output, the prompt still asks for JSON.
  return response.status === 400 ? await post(body) : response;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405);

  const authorization = req.headers.get("Authorization") ?? "";
  if (!authorization.startsWith("Bearer ")) return json({ error: "Missing session" }, 401);

  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = envKey("SUPABASE_ANON_KEY", "SUPABASE_PUBLISHABLE_KEYS");
  const serviceKey = envKey("SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_SECRET_KEYS");
  if (!url || !anonKey || !serviceKey) return json({ error: "Function is not configured" }, 500);

  const asUser = createClient(url, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: userError } = await asUser.auth.getUser();
  if (userError || !user) return json({ error: "Invalid session" }, 401);

  let input: Input | null = null;
  try {
    input = parseInput(await req.json());
  } catch {
    input = null;
  }
  if (!input) return json({ error: "The request wasn't valid." }, 400);

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: config, error: configError } = await admin.from("ai_config")
    .select("endpoint, model, server_model, api_key").eq("id", 1).maybeSingle();
  const model = (config?.server_model?.trim() || config?.model?.trim()) ?? "";
  if (configError || !config?.api_key?.trim() || !config?.endpoint?.trim() || !model) {
    return json({ error: "AI isn't set up on the server yet. Use your own API key for now.", reason: "not_configured" }, 503);
  }

  const { data: claim, error: claimError } = await admin.rpc("ai_claim_server_call", {
    p_user: user.id, p_feature: input.feature,
  });
  if (claimError || !claim) return json({ error: "Could not check usage. Try again." }, 500);
  if (claim.status !== "ok") {
    return json({
      error: LIMIT_MESSAGES[claim.status] ?? "Try again later.",
      reason: claim.status,
      retry_after_seconds: claim.retry_after_seconds,
    }, 429);
  }

  // From here a failure gives the credit back: the user shouldn't pay for our provider's problems.
  const refund = () => admin.rpc("ai_refund_server_call", { p_call: claim.call_id });
  let response: Response;
  try {
    response = await callProvider(config.endpoint.trim(), config.api_key.trim(), model, input);
  } catch {
    await refund();
    return json({ error: "The AI service couldn't be reached. Try again." }, 502);
  }
  // Logged without the request, so the key and the user's photo never appear in logs.
  if (!response.ok) {
    console.error("provider error", response.status, (await response.text()).slice(0, 500));
    await refund();
    return json({ error: `The AI service had a problem (${response.status}). Try again.` }, 502);
  }
  let text = "";
  try {
    const completion = await response.json();
    text = completion?.choices?.[0]?.message?.content ?? "";
  } catch {
    text = "";
  }
  if (!text.trim()) {
    await refund();
    return json({ error: "The AI didn't return a usable answer. Try again.", reason: "empty" }, 502);
  }
  return json({ text, model, plan: claim.plan });
});
