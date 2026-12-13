// Midtrans payment notification (set as the Payment Notification URL in the Midtrans dashboard).
// Deployed without JWT verification: Midtrans can't sign in. Trust comes from the signature and from
// asking Midtrans' status API again, so a forged POST can't grant Pro.
import { createClient } from "jsr:@supabase/supabase-js@2";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });

function envKey(legacy: string, named: string): string | undefined {
  const plain = Deno.env.get(legacy);
  if (plain) return plain;
  try {
    return JSON.parse(Deno.env.get(named) ?? "{}")["default"];
  } catch {
    return undefined;
  }
}

async function sha512(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-512", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

const FAILED = new Set(["deny", "cancel", "expire", "failure"]);

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405);

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = envKey("SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_SECRET_KEYS");
  // Trimmed: a key pasted with a trailing space or newline gets a 401 from Midtrans.
  const serverKey = Deno.env.get("MIDTRANS_SERVER_KEY")?.trim();
  if (!url || !serviceKey || !serverKey) return json({ error: "Function is not configured" }, 500);
  const production = Deno.env.get("MIDTRANS_PRODUCTION")?.trim() === "true";

  let note: Record<string, string>;
  try {
    note = await req.json();
  } catch {
    return json({ error: "Bad request" }, 400);
  }
  const orderId = String(note.order_id ?? "");
  const expected = await sha512(`${orderId}${note.status_code ?? ""}${note.gross_amount ?? ""}${serverKey}`);
  if (!orderId || !timingSafeEqual(expected, String(note.signature_key ?? ""))) {
    return json({ error: "Invalid signature" }, 401);
  }

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: payment } = await admin.from("payments")
    .select("order_id, amount_idr, status").eq("order_id", orderId).maybeSingle();
  // Midtrans' own test notification and orders from elsewhere: acknowledge so it stops retrying.
  if (!payment) return json({ ok: true, ignored: "unknown order" });

  // Ask Midtrans directly instead of trusting the notification body.
  const statusUrl = production
    ? `https://api.midtrans.com/v2/${encodeURIComponent(orderId)}/status`
    : `https://api.sandbox.midtrans.com/v2/${encodeURIComponent(orderId)}/status`;
  const statusResponse = await fetch(statusUrl, {
    headers: { Accept: "application/json", Authorization: `Basic ${btoa(`${serverKey}:`)}` },
  });
  const status = await statusResponse.json().catch(() => null);
  // Non-2xx makes Midtrans retry later, which is what we want if its API was briefly down.
  if (!statusResponse.ok || !status) return json({ error: "Could not confirm status" }, 502);

  const txStatus = String(status.transaction_status ?? "");
  const paid = txStatus === "settlement" || (txStatus === "capture" && status.fraud_status === "accept");
  if (paid) {
    if (Math.round(Number(status.gross_amount)) !== payment.amount_idr) {
      console.error("amount mismatch", orderId, status.gross_amount, payment.amount_idr);
      return json({ ok: true, ignored: "amount mismatch" });
    }
    const { data: result, error } = await admin.rpc("ai_mark_payment_paid", { p_order: orderId });
    if (error) return json({ error: "Could not record payment" }, 500);
    return json({ ok: true, result });
  }
  if (FAILED.has(txStatus) && payment.status === "pending") {
    await admin.from("payments").update({ status: "failed", updated_at: new Date().toISOString() })
      .eq("order_id", orderId).eq("status", "pending");
  }
  return json({ ok: true, status: txStatus });
});
