// AdMob rewarded-ad server-side verification (SSV) callback: one verified ad = one Free scan credit.
// Set this function's URL as the SSV callback of the rewarded ad unit in AdMob. Deployed without JWT
// verification (Google calls it); trust comes from Google's ECDSA signature over the query string.
// Optional secret ADMOB_REWARDED_AD_UNIT: only that ad unit is accepted.
import { createClient } from "jsr:@supabase/supabase-js@2";

const KEYS_URL = "https://www.gstatic.com/admob/reward/verifier-keys.json";
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function envKey(legacy: string, named: string): string | undefined {
  const plain = Deno.env.get(legacy);
  if (plain) return plain;
  try {
    return JSON.parse(Deno.env.get(named) ?? "{}")["default"];
  } catch {
    return undefined;
  }
}

function base64ToBytes(value: string): Uint8Array {
  const normal = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normal + "=".repeat((4 - (normal.length % 4)) % 4);
  return Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
}

/** AdMob signs with DER-encoded ECDSA; WebCrypto wants the raw 64-byte r||s form. */
function derToRaw(der: Uint8Array): Uint8Array {
  let offset = 2; // SEQUENCE tag + length (P-256 signatures are always short-form)
  const readInt = () => {
    if (der[offset] !== 0x02) throw new Error("bad DER");
    const length = der[offset + 1];
    let value = der.slice(offset + 2, offset + 2 + length);
    offset += 2 + length;
    while (value.length > 32 && value[0] === 0) value = value.slice(1);
    const out = new Uint8Array(32);
    out.set(value, 32 - value.length);
    return out;
  };
  const raw = new Uint8Array(64);
  raw.set(readInt(), 0);
  raw.set(readInt(), 32);
  return raw;
}

// Google rotates keys rarely; one fetch per warm instance is enough.
let keyCache: Map<string, CryptoKey> | null = null;
async function verifierKey(keyId: string): Promise<CryptoKey | undefined> {
  if (!keyCache || !keyCache.has(keyId)) {
    const body = await (await fetch(KEYS_URL)).json();
    keyCache = new Map();
    for (const key of body.keys ?? []) {
      const imported = await crypto.subtle.importKey(
        "spki", base64ToBytes(key.base64), { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"],
      );
      keyCache.set(String(key.keyId), imported);
    }
  }
  return keyCache.get(keyId);
}

Deno.serve(async (req) => {
  if (req.method !== "GET") return new Response("Method not allowed", { status: 405 });

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = envKey("SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_SECRET_KEYS");
  if (!url || !serviceKey) return new Response("Not configured", { status: 500 });

  const query = new URL(req.url).search.slice(1);
  const params = new URLSearchParams(query);
  // AdMob's console "verify URL" button sends a request with no parameters; answer OK.
  if (!params.has("signature")) return new Response("ok");

  // The signed content is everything before "&signature=".
  const signatureAt = query.indexOf("&signature=");
  if (signatureAt < 0) return new Response("Bad request", { status: 400 });
  const message = new TextEncoder().encode(query.slice(0, signatureAt));
  const keyId = params.get("key_id") ?? "";
  let valid = false;
  try {
    const key = await verifierKey(keyId);
    valid = !!key && await crypto.subtle.verify(
      { name: "ECDSA", hash: "SHA-256" }, key, derToRaw(base64ToBytes(params.get("signature")!)), message,
    );
  } catch (e) {
    console.error("verify failed", String(e));
  }
  if (!valid) return new Response("Invalid signature", { status: 401 });

  const expectedUnit = Deno.env.get("ADMOB_REWARDED_AD_UNIT");
  if (expectedUnit && params.get("ad_unit") !== expectedUnit.split("/").pop()) {
    return new Response("ok"); // someone else's ad unit; nothing to grant
  }
  const userId = params.get("user_id") ?? "";
  const transactionId = params.get("transaction_id") ?? "";
  if (!UUID.test(userId) || !transactionId) return new Response("ok");

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data, error } = await admin.rpc("ai_grant_ad_credit", {
    p_user: userId, p_transaction: transactionId, p_verified: true,
  });
  if (error) {
    console.error("grant failed", error.message);
    return new Response("Error", { status: 500 }); // AdMob retries
  }
  return new Response(JSON.stringify(data), { headers: { "Content-Type": "application/json" } });
});
