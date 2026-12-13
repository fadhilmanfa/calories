// Deletes the caller's own account: verifies the JWT, removes their meal photos, their rows,
// then the auth user. The service_role key stays in the function environment and never reaches the app.
import { createClient } from "jsr:@supabase/supabase-js@2";

const BUCKET = "meal-photos";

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
  if (!url || !anonKey || !serviceKey) return json({ error: "Function is not configured" }, 500);

  // The user's own token decides whose account is deleted; no uid is accepted from the body.
  const asUser = createClient(url, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: { user }, error: userError } = await asUser.auth.getUser();
  if (userError || !user) return json({ error: "Invalid session" }, 401);

  const uid = user.id;
  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  // Photos live at <uid>/<meal id>.jpg; list in batches until the folder is empty.
  while (true) {
    const { data: files, error: listError } = await admin.storage.from(BUCKET).list(uid, { limit: 1000 });
    if (listError) return json({ error: "Could not list photos" }, 500);
    if (!files || files.length === 0) break;
    const paths = files.map((file) => `${uid}/${file.name}`);
    const { error: removeError } = await admin.storage.from(BUCKET).remove(paths);
    if (removeError) return json({ error: "Could not delete photos" }, 500);
    if (files.length < 1000) break;
  }

  // Rows first: auth.users has no cascade from these tables, and a sync worker may still be
  // finishing a write. Retry the row-delete + user-delete pair so a concurrent insert cannot
  // leave the account half-deleted. Deleting twice is harmless.
  let lastError: unknown = null;
  for (let attempt = 0; attempt < 3; attempt++) {
    const { error: foodError } = await admin.from("food_entries").delete().eq("user_id", uid);
    if (foodError) {
      lastError = foodError;
      continue;
    }
    const { error: profileError } = await admin.from("profiles").delete().eq("id", uid);
    if (profileError) {
      lastError = profileError;
      continue;
    }

    const { error: deleteError } = await admin.auth.admin.deleteUser(uid);
    if (!deleteError) return json({ deleted: true });
    // Already gone (a previous call finished, or the session is stale): treat as success.
    if (deleteError.status === 404) return json({ deleted: true });
    lastError = deleteError;
    await new Promise((resolve) => setTimeout(resolve, 250));
  }

  console.error("delete-account failed after retries", lastError);
  return json({ error: "Could not delete account" }, 500);
});
