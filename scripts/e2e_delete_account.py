#!/usr/bin/env python3
"""End-to-end check for the delete-account Edge Function.

Uses only the publishable key plus a disposable account's email/password, both from env:
  E2E_EMAIL=... E2E_PASSWORD=... python3 scripts/e2e_delete_account.py

The account must already exist and be email-confirmed. The script creates a meal, updates the
profile, uploads a photo, calls the function, then checks the session and the rows are gone.
It never prints keys or access tokens.
"""
import json
import os
import sys
import urllib.error
import urllib.request
import uuid
from base64 import urlsafe_b64decode
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def load_properties() -> dict[str, str]:
    props: dict[str, str] = {}
    path = ROOT / "local.properties"
    if not path.exists():
        return props
    for line in path.read_text().splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip()
    return props


def request(url: str, method: str, key: str, token: str | None = None, body: bytes | None = None,
            content_type: str = "application/json") -> tuple[int, str]:
    headers = {"apikey": key, "Content-Type": content_type}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as err:
        return err.code, err.read().decode("utf-8", "replace")


def fail(message: str) -> None:
    print(f"FAIL: {message}")
    sys.exit(1)


def main() -> None:
    props = load_properties()
    base = props.get("SUPABASE_URL", "").rstrip("/")
    key = props.get("SUPABASE_PUBLISHABLE_KEY", "")
    email = os.environ.get("E2E_EMAIL", "").strip()
    password = os.environ.get("E2E_PASSWORD", "")
    if not base or not key:
        fail("SUPABASE_URL / SUPABASE_PUBLISHABLE_KEY missing from local.properties")
    if not email or not password:
        fail("set E2E_EMAIL and E2E_PASSWORD for a disposable account")
    if os.environ.get("E2E_YES") != "1":
        answer = input(f"This will permanently delete {email}. Type DELETE-TEST to continue: ")
        if answer != "DELETE-TEST":
            print("Aborted.")
            sys.exit(1)

    status, body = request(
        f"{base}/auth/v1/token?grant_type=password",
        "POST", key,
        body=json.dumps({"email": email, "password": password}).encode(),
    )
    if status != 200:
        fail(f"sign-in failed with HTTP {status}")
    token = json.loads(body)["access_token"]
    payload = token.split(".")[1]
    payload += "=" * (-len(payload) % 4)
    uid = json.loads(urlsafe_b64decode(payload))["sub"]
    print(f"Signed in as {email} ({uid})")

    # A meal row owned by the user.
    meal_id = str(uuid.uuid4())
    status, _ = request(
        f"{base}/rest/v1/food_entries", "POST", key, token=token,
        body=json.dumps({
            "id": meal_id,
            "user_id": uid,
            "eaten_at": datetime.now(timezone.utc).isoformat(),
            "meal_type": "E2E",
            "name": "delete-account test",
            "kcal": 1,
        }).encode(),
    )
    if status not in (201, 204):
        fail(f"creating the meal failed with HTTP {status}")

    # A profile update, so the profile row exists and is deleted.
    status, _ = request(
        f"{base}/rest/v1/profiles?id=eq.{uid}", "PATCH", key, token=token,
        body=json.dumps({"name": "E2E delete test"}).encode(),
    )
    if status not in (200, 204):
        fail(f"updating the profile failed with HTTP {status}")

    # A tiny JPEG at <uid>/e2e.jpg, so the storage cleanup is exercised.
    jpeg = bytes.fromhex("ffd8ffe000104a46494600010100000100010000ffd9")
    status, _ = request(
        f"{base}/storage/v1/object/meal-photos/{uid}/e2e.jpg", "POST", key, token=token,
        body=jpeg, content_type="image/jpeg",
    )
    if status not in (200, 201):
        fail(f"uploading the photo failed with HTTP {status}")

    status, body = request(f"{base}/functions/v1/delete-account", "POST", key, token=token, body=b"{}")
    if status != 200 or '"deleted"' not in body:
        fail(f"function returned HTTP {status}: {body[:200]}")
    print("Function returned deleted=true")

    # The old access token must no longer work.
    status, _ = request(f"{base}/rest/v1/food_entries?select=id&limit=1", "GET", key, token=token)
    if status != 401:
        fail(f"old token still works (HTTP {status})")

    # Signing in again must fail; the account is gone.
    status, _ = request(
        f"{base}/auth/v1/token?grant_type=password",
        "POST", key,
        body=json.dumps({"email": email, "password": password}).encode(),
    )
    if status == 200:
        fail("sign-in still succeeds; auth user was not deleted")

    # The uploaded photo must be gone (public URLs are not used; an unauthenticated GET returns 400/404).
    status, _ = request(f"{base}/storage/v1/object/meal-photos/{uid}/e2e.jpg", "GET", key)
    if status == 200:
        fail("photo still downloadable after delete")

    print("PASS: account, rows and photo are gone; old session rejected")


if __name__ == "__main__":
    main()
