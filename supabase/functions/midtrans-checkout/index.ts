// Starts a Pro purchase: records a pending order and asks Midtrans Snap for a payment page.
// Pro is granted only by midtrans-webhook once Midtrans confirms the payment, never here.
// Secrets: MIDTRANS_SERVER_KEY, MIDTRANS_PRODUCTION ("true" for live payments, anything else = sandbox).
import { createClient } from "jsr:@supabase/supabase-js@2";

const MAX_PENDING_PER_HOUR = 5;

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

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405);

  const authorization = req.headers.get("Authorization") ?? "";
  if (!authorization.startsWith("Bearer ")) return json({ error: "Missing session" }, 401);

  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = envKey("SUPABASE_ANON_KEY", "SUPABASE_PUBLISHABLE_KEYS");
  const serviceKey = envKey("SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_SECRET_KEYS");
  // Trimmed: a key pasted with a trailing space or newline gets a 401 from Midtrans.
  const serverKey = Deno.env.get("MIDTRANS_SERVER_KEY")?.trim();
  if (!url || !anonKey || !serviceKey) return json({ error: "Function is not configured" }, 500);
  if (!serverKey) return json({ error: "Payments aren't set up yet. Try again later." }, 503);
  const production = Deno.env.get("MIDTRANS_PRODUCTION")?.trim() === "true";

  const asUser = createClient(url, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: userError } = await asUser.auth.getUser();
  if (userError || !user) return json({ error: "Invalid session" }, 401);

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  // Stops a stuck button or a script from filling the table with orders.
  const { count } = await admin.from("payments").select("order_id", { count: "exact", head: true })
    .eq("user_id", user.id).eq("status", "pending")
    .gt("created_at", new Date(Date.now() - 3_600_000).toISOString());
  if ((count ?? 0) >= MAX_PENDING_PER_HOUR) {
    return json({ error: "Too many unfinished payments. Finish one or try again in an hour." }, 429);
  }

  const { data: config } = await admin.from("ai_config")
    .select("pro_price_idr, pro_period_days").eq("id", 1).maybeSingle();
  if (!config) return json({ error: "Payments aren't set up yet. Try again later." }, 503);
  const amount: number = config.pro_price_idr;
  const days: number = config.pro_period_days;

  // Midtrans allows 50 characters; random suffix so two taps in one millisecond still differ.
  const orderId = `PRO-${Date.now()}-${crypto.randomUUID().slice(0, 8)}`;
  const { error: insertError } = await admin.from("payments").insert({
    order_id: orderId, user_id: user.id, amount_idr: amount, period_days: days,
  });
  if (insertError) return json({ error: "Could not start the payment. Try again." }, 500);

  const snapUrl = production
    ? "https://app.midtrans.com/snap/v1/transactions"
    : "https://app.sandbox.midtrans.com/snap/v1/transactions";
  let response: Response;
  try {
    response = await fetch(snapUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        Authorization: `Basic ${btoa(`${serverKey}:`)}`,
      },
      // No customer details: Midtrans doesn't need them, so we don't share them.
      body: JSON.stringify({
        transaction_details: { order_id: orderId, gross_amount: amount },
        item_details: [{ id: "pro", price: amount, quantity: 1, name: `Calories Pro ${days} days` }],
      }),
    });
  } catch {
    await admin.from("payments").update({ status: "failed", updated_at: new Date().toISOString() }).eq("order_id", orderId);
    return json({ error: "The payment service couldn't be reached. Try again." }, 502);
  }
  const body = await response.json().catch(() => null);
  if (!response.ok || !body?.redirect_url) {
    // Only the key's kind is logged (e.g. "SB-Mid-server-"), never the key itself.
    const keyKind = serverKey.match(/^(SB-)?Mid-(server|client)-/)?.[0] ?? "unknown";
    console.error("snap error", response.status, production ? "production" : "sandbox", keyKind,
      JSON.stringify(body).slice(0, 500));
    await admin.from("payments").update({ status: "failed", updated_at: new Date().toISOString() }).eq("order_id", orderId);
    return json({ error: "Could not start the payment. Try again." }, 502);
  }
  return json({ order_id: orderId, redirect_url: body.redirect_url, amount_idr: amount, period_days: days });
});
