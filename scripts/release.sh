#!/usr/bin/env bash
# Publishes a new APK for the in-app updater: bumps the version, builds a signed release,
# uploads it to Supabase Storage (bucket "releases") and adds a row to app_releases.
#
# Usage:
#   scripts/release.sh "What's new in this version"
#   scripts/release.sh "Fixes a crash on login" --required    # older versions must update
#   scripts/release.sh "Big redesign" --name 2.0              # pick the version name yourself
#
# Needs in local.properties: SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY (never put that key in the app).
# Needs keystore.properties with the release keystore; every release must use the same keystore.
set -euo pipefail
cd "$(dirname "$0")/.."

die() { echo "Error: $*" >&2; exit 1; }

NOTES=""
NAME=""
REQUIRED=0
while [ $# -gt 0 ]; do
  case "$1" in
    --name) NAME="${2:-}"; [ -n "$NAME" ] || die "--name needs a value, e.g. --name 1.2"; shift 2 ;;
    --required) REQUIRED=1; shift ;;
    -h|--help) sed -n '2,12p' "$0"; exit 0 ;;
    *) NOTES="$1"; shift ;;
  esac
done
[ -n "$NOTES" ] || die 'give the release notes, e.g. scripts/release.sh "Faster scans"'

prop() { grep -E "^$1=" "$2" 2>/dev/null | head -1 | cut -d= -f2- | tr -d '[:space:]' || true; }
URL=$(prop SUPABASE_URL local.properties)
KEY=$(prop SUPABASE_SERVICE_ROLE_KEY local.properties)
[ -n "$URL" ] || die "SUPABASE_URL is missing from local.properties"
[ -n "$KEY" ] || die "add SUPABASE_SERVICE_ROLE_KEY=... to local.properties (Supabase Dashboard > Project Settings > API Keys)"
[ -f keystore.properties ] || die "keystore.properties is missing, so the APK can't be signed"
grep -q "ISI_PASSWORD" keystore.properties && die "fill in the keystore password in keystore.properties"

# New secret keys (sb_secret_...) go only in apikey; legacy service_role JWTs also go in Authorization.
if [[ "$KEY" == sb_secret_* ]]; then
  AUTH=(-H "apikey: $KEY")
else
  AUTH=(-H "apikey: $KEY" -H "Authorization: Bearer $KEY")
fi

# The newest published release decides the next version code and carries its minimum forward.
LATEST=$(curl -sS --fail-with-body "${AUTH[@]}" \
  "$URL/rest/v1/app_releases?select=version_code,min_version_code&order=version_code.desc&limit=1") \
  || die "could not read app_releases: $LATEST"
read -r REMOTE_CODE REMOTE_MIN < <(python3 -c '
import json, sys
rows = json.loads(sys.argv[1])
print(rows[0]["version_code"], rows[0]["min_version_code"]) if rows else print(0, 1)
' "$LATEST")

GRADLE=app/build.gradle.kts
CODE=$(sed -nE 's/^ *versionCode = ([0-9]+).*/\1/p' "$GRADLE")
OLD_NAME=$(sed -nE 's/^ *versionName = "([^"]+)".*/\1/p' "$GRADLE")
[ -n "$CODE" ] && [ -n "$OLD_NAME" ] || die "could not read versionCode/versionName from $GRADLE"

NEW_CODE=$(( (CODE > REMOTE_CODE ? CODE : REMOTE_CODE) + 1 ))
NEW_NAME=${NAME:-$(echo "$OLD_NAME" | awk -F. -v OFS=. '{ $NF = $NF + 1; print }')}
MIN_CODE=$REMOTE_MIN
[ "$REQUIRED" = 1 ] && MIN_CODE=$NEW_CODE

echo "Version:  $OLD_NAME ($CODE) -> $NEW_NAME ($NEW_CODE)"
echo "Notes:    $NOTES"
[ "$REQUIRED" = 1 ] && echo "Required: yes, every older version must update"
read -r -p "Build and publish this to every user? [y/N] " OK
[ "$OK" = "y" ] || [ "$OK" = "Y" ] || die "cancelled"

# Put the old version back if anything below fails.
cp "$GRADLE" "$GRADLE.bak"
PUBLISHED=0
restore() { if [ "$PUBLISHED" = 0 ] && [ -f "$GRADLE.bak" ]; then mv "$GRADLE.bak" "$GRADLE"; else rm -f "$GRADLE.bak"; fi; }
trap restore EXIT

sed -i '' -E "s/^( *versionCode = )[0-9]+/\1$NEW_CODE/" "$GRADLE"
sed -i '' -E "s/^( *versionName = )\"[^\"]+\"/\1\"$NEW_NAME\"/" "$GRADLE"

rm -f app/build/outputs/apk/release/*.apk
./gradlew :app:assembleRelease -PnoOpenOutput

# Named calories_<versionName>_<ddMMyyyy>.apk by app/build.gradle.kts.
APK=$(ls app/build/outputs/apk/release/calories_"$NEW_NAME"_*.apk 2>/dev/null | head -1)
[ -n "$APK" ] && [ -f "$APK" ] || die "no signed APK at $APK (check keystore.properties)"
SIZE=$(stat -f%z "$APK")
LIMIT=52428800
[ "$SIZE" -le "$LIMIT" ] || die "APK is $((SIZE / 1048576)) MB; the releases bucket allows 50 MB"
SHA=$(shasum -a 256 "$APK" | cut -d' ' -f1)
# Same name as the build output, so the bucket matches what was built.
OBJECT=$(basename "$APK")

echo "Uploading $OBJECT ($((SIZE / 1048576)) MB)..."
curl -sS --fail-with-body -X POST "${AUTH[@]}" \
  -H "Content-Type: application/vnd.android.package-archive" \
  -H "x-upsert: true" \
  --data-binary "@$APK" \
  "$URL/storage/v1/object/releases/$OBJECT" >/dev/null \
  || die "upload failed"

# The row goes in last, so the app never sees a release whose APK isn't there yet.
ROW=$(python3 -c '
import json, sys
code, name, notes, path, sha, size, min_code = sys.argv[1:]
print(json.dumps({"version_code": int(code), "version_name": name, "notes": notes, "apk_path": path,
                  "sha256": sha, "size_bytes": int(size), "min_version_code": int(min_code)}))
' "$NEW_CODE" "$NEW_NAME" "$NOTES" "$OBJECT" "$SHA" "$SIZE" "$MIN_CODE")
curl -sS --fail-with-body -X POST "${AUTH[@]}" \
  -H "Content-Type: application/json" \
  -H "Prefer: return=minimal" \
  -d "$ROW" \
  "$URL/rest/v1/app_releases" \
  || die "APK uploaded but adding the app_releases row failed"

PUBLISHED=1
echo
echo "Published $NEW_NAME ($NEW_CODE). Users get the update sheet the next time they open Calories."
echo "Commit the version bump: git commit -am \"Release $NEW_NAME\""
