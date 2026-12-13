// Recommends a daily calorie target from the caller's body data, using the shared AI key in
// public.ai_config. That table is readable only by service_role, so the key never reaches the app.
import { createClient } from "jsr:@supabase/supabase-js@2";

const FEATURE = "calorie_recommendation";
// Limits (per user per day, all users per day, cooldown) live in public.ai_config; see ai_claim_call.
const ACTIVITY_FACTORS: Record<string, number> = { Low: 1.375, Moderate: 1.55, High: 1.725 };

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

type Input = {
  sex: "Male" | "Female";
  age: number;
  height_cm: number;
  weight_kg: number;
  target_weight_kg: number;
  activity: "Low" | "Moderate" | "High";
  pace_kg_per_week: number;
};

const PACES = [0, 0.25, 0.5, 0.75, 1];

const LIMIT_MESSAGES: Record<string, string> = {
  cooldown: "Please wait a moment before asking again.",
  user_limit: "You've used today's AI recommendations. Try again tomorrow or set the goal yourself.",
  global_limit: "AI recommendations are busy today. Try again tomorrow or set the goal yourself.",
};

async function sha256(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function parseInput(body: Record<string, unknown>): Input | null {
  const num = (key: string, min: number, max: number) => {
    const value = Number(body[key]);
    return Number.isFinite(value) && value >= min && value <= max ? value : null;
  };
  const sex = body.sex === "Male" || body.sex === "Female" ? body.sex : null;
  const activity = typeof body.activity === "string" && body.activity in ACTIVITY_FACTORS ? body.activity : null;
  const age = num("age", 10, 120);
  const height = num("height_cm", 80, 250);
  const weight = num("weight_kg", 20, 400);
  const target = num("target_weight_kg", 20, 400);
  // 0 means keep weight; older app versions don't send it, so they get the old 0.5 default.
  const pace = body.pace_kg_per_week === undefined ? 0.5 : Number(body.pace_kg_per_week);
  if (!PACES.includes(pace)) return null;
  if (!sex || !activity || age === null || height === null || weight === null || target === null) return null;
  return {
    sex,
    age,
    height_cm: height,
    weight_kg: weight,
    target_weight_kg: target,
    activity: activity as Input["activity"],
    pace_kg_per_week: pace,
  };
}

const SYSTEM_PROMPT = `You set a daily calorie target for a calorie-tracking app.
1. BMR with Mifflin-St Jeor: 10 x weight_kg + 6.25 x height_cm - 5 x age, then +5 for Male or -161 for Female.
2. Maintenance (TDEE) = BMR x activity factor: Low 1.375, Moderate 1.55, High 1.725.
3. The user chose pace_kg_per_week. 1 kg per week is about 1000 kcal per day. If target_weight_kg is below weight_kg, subtract pace_kg_per_week x 1000 kcal. If it is above, add pace_kg_per_week x 1000 kcal (at most 500). If they are within 1 kg or the pace is 0, use maintenance.
4. Never go below 1200 kcal for Female or 1500 kcal for Male. Round to the nearest 10.
In explanation, write one or two short, friendly English sentences that tell the user their maintenance calories and why the target is above, below or equal to it. If the minimum held the target above the chosen pace, say so. Do not give medical advice.`;

// Mirrors the prompt's floor and a sane ceiling, in case the model ignores them.
function clampKcal(kcal: number, sex: Input["sex"]): number {
  const floor = sex === "Female" ? 1200 : 1500;
  return Math.round(Math.min(Math.max(kcal, floor), 5000) / 10) * 10;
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
  if (!input) return json({ error: "Fill in your sex, age, height, weight, target weight and activity first." }, 400);

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  // Fixed key order, so the same body data always hashes the same.
  const inputHash = await sha256(JSON.stringify([
    input.sex, input.age, input.height_cm, input.weight_kg, input.target_weight_kg, input.activity, input.pace_kg_per_week,
  ]));

  // Same input, same answer: reuse it without spending a call or touching the limits.
  const { data: cached } = await admin.from("ai_calls")
    .select("result").eq("feature", FEATURE).eq("input_hash", inputHash).not("result", "is", null)
    .order("created_at", { ascending: false }).limit(1).maybeSingle();
  if (cached?.result) return json({ ...cached.result, cached: true, cooldown_seconds: 0 });

  const { data: config, error: configError } = await admin.from("ai_config")
    .select("endpoint, model, api_key").eq("id", 1).maybeSingle();
  if (configError || !config?.api_key?.trim() || !config?.model?.trim() || !config?.endpoint?.trim()) {
    return json({ error: "AI recommendation isn't set up yet. Set your daily goal yourself for now." }, 503);
  }

  // Checked and recorded in one transaction; failed provider calls still count, so retries can't drain the key.
  const { data: claim, error: claimError } = await admin.rpc("ai_claim_call", {
    p_user: user.id, p_feature: FEATURE, p_input_hash: inputHash,
  });
  if (claimError || !claim) return json({ error: "Could not check usage. Try again." }, 500);
  if (claim.status !== "ok") {
    return json({
      error: LIMIT_MESSAGES[claim.status] ?? "Try again later.",
      reason: claim.status,
      retry_after_seconds: claim.retry_after_seconds,
    }, 429);
  }

  const model = config.model.trim();
  let response: Response;
  try {
    response = await fetch(`${config.endpoint.trim().replace(/\/+$/, "")}/chat/completions`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${config.api_key.trim()}` },
      body: JSON.stringify({
        model,
        messages: [
          { role: "system", content: SYSTEM_PROMPT },
          { role: "user", content: JSON.stringify(input) },
        ],
        response_format: {
          type: "json_schema",
          json_schema: {
            name: "calorie_recommendation",
            strict: true,
            schema: {
              type: "object",
              properties: { daily_kcal: { type: "integer" }, explanation: { type: "string" } },
              required: ["daily_kcal", "explanation"],
              additionalProperties: false,
            },
          },
        },
      }),
    });
  } catch {
    return json({ error: "The AI service couldn't be reached. Try again.", retry_after_seconds: claim.cooldown_seconds }, 502);
  }
  // The provider's error body is logged without the request, so the key never appears in logs.
  if (!response.ok) {
    console.error("provider error", response.status, (await response.text()).slice(0, 500));
    return json({
      error: `The AI service had a problem (${response.status}). Try again.`,
      retry_after_seconds: claim.cooldown_seconds,
    }, 502);
  }

  try {
    const completion = await response.json();
    const text: string = completion?.choices?.[0]?.message?.content ?? "";
    const start = text.indexOf("{");
    const end = text.lastIndexOf("}");
    const parsed = JSON.parse(text.slice(start, end + 1));
    const kcal = Number(parsed.daily_kcal);
    if (!Number.isFinite(kcal) || kcal <= 0) throw new Error("no kcal");
    const result = { daily_kcal: clampKcal(kcal, input.sex), explanation: String(parsed.explanation ?? "").trim(), model };
    await admin.from("ai_calls").update({ result }).eq("id", claim.call_id);
    return json({ ...result, cached: false, cooldown_seconds: claim.cooldown_seconds });
  } catch {
    return json({ error: "The AI didn't return a usable answer. Try again.", retry_after_seconds: claim.cooldown_seconds }, 502);
  }
});
