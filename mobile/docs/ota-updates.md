# PATH mobile: EAS Update (OTA) runbook

This covers how PATH delivers JavaScript/TypeScript-only bug fixes to the already-published iOS
app without a new App Store build, and the guardrails around doing that safely.

## Before every `eas build --profile production`: bump `app.json`'s `version`

`eas.json`'s `autoIncrement: true` only increments the **build number** (`CFBundleVersion`) —
never the **marketing version string** (`CFBundleShortVersionString`, `app.json`'s `expo.version`).
Apple requires a *new* version string for any build once the current one has already been
approved/released; reusing it produces exactly this rejection:

```
ITMS-90186: Invalid Pre-Release Train
ITMS-90062: CFBundleShortVersionString X must be higher than the previously approved version X
```

This happened for real during this project's OTA rollout (build 3, version 1.0.0, rejected
because 1.0.0 was already the approved App Store version) — see the project history for the
full incident. **Before running a production build, always bump `app.json`'s `expo.version`
first** (`package.json`'s `version` is cosmetic and not consumed by Expo/EAS build config, but
keep it in sync for readability). The build number itself needs no manual attention — it's
tracked remotely (`appVersionSource: "remote"`) and keeps auto-incrementing regardless of the
version string.

## Architecture

- **Native module**: `expo-updates` (`~58.0.23`, SDK-58-matched via `npx expo install`).
- **`runtimeVersion` policy: `fingerprint`** (`app.json`). This is computed automatically from
  the app's actual native footprint (native modules, config plugins, permissions). It is the
  safe choice specifically because it can never drift out of sync the way a manually-maintained
  `appVersion` policy can — if a future change adds/upgrades a native module, its fingerprint
  changes automatically, and any build on the old fingerprint simply stops being offered updates
  meant for the new one. **A new build is required whenever the fingerprint changes** (i.e.
  whenever native code, not just JS, changes) — EAS computes this for you; you don't track it
  by hand.
- **Two channels**, each with its own branch of the same name:
  - `production` — what the real App Store build checks. Tied to `eas.json`'s `build.production`
    profile (`"channel": "production"`).
  - `preview` — for verifying an update before it ever reaches real users. Tied to
    `eas.json`'s `build.preview` profile (`"channel": "preview"`, `"distribution": "internal"`,
    i.e. a TestFlight-internal / ad-hoc build, not a public App Store release).
  - Both channels currently exist and are empty — nothing has been published to either yet.
- **Update-check behavior** (`app.json` → `updates`):
  - `checkAutomatically: "ON_LOAD"` — the app checks for a new update once, on cold start.
  - `fallbackToCacheTimeout: 0` — app launch is **never** blocked waiting on that check (the
    same "a network call must never hang the UI" principle behind the registration-timeout fix).
    If an update is found, it's downloaded in the background and applied on the **next** cold
    start — never a disruptive mid-session reload.
  - If a downloaded update fails to boot, `expo-updates`' native runtime automatically falls
    back to the last known-good update (or the embedded build) on the next launch — this is
    built into the module, not something this app's code needs to implement.
- **Environment variables**: `eas.json` pins `EXPO_PUBLIC_API_BASE_URL` and
  `EXPO_PUBLIC_LEGAL_BASE_URL` explicitly on both the `production` and `preview` build profiles,
  so a cloud build/update always bakes in the real values regardless of what's (or isn't) in a
  local `.env.local`. There is no separate staging backend today — `preview` intentionally
  points at the same production Hostless backend; it exists to verify the **update delivery
  mechanism**, not a different API environment.
- **No secret ever reaches the client bundle.** `EXPO_PUBLIC_*` variables are, by Expo's own
  convention, the only ones exposed to client code — nothing Railway/R2/Hostless-credential-
  shaped is or should ever be prefixed that way. Verified by grepping an exported production
  bundle for the backend URL (see "Verifying a build" below) — only the intended public URL
  strings are ever found.

## Important: a build's channel is fixed at build time

Which channel a build checks is baked in by its `eas.json` build profile (`"channel": "..."`)
at build time — **a build can never switch channels after the fact** (short of the app calling
`Updates.setUpdateURLAndRequestHeadersOverride()` at runtime, which this app does not currently
do). Concretely: the build submitted to TestFlight is always the `production` build profile, so
it only ever checks the `production` channel. The `preview` channel/profile exists to verify the
*publish* side of the pipeline (and to test a fix on an ad-hoc/internal build before it's ever
considered for production), not to be checked by the same binary that's on TestFlight.

## Verified, real facts from this project (not hypothetical)

- Fingerprint computed locally (`npx expo-updates fingerprint:generate --platform ios`) for the
  commit that added `expo-updates`: `bdf1eadaffebf7c3647cb0d5d38bfd21b25e30ca`.
- The next `eas build --profile production` (build number 3) was assigned exactly that same
  runtime version — confirmed via `eas build:view`, proving the `fingerprint` policy resolves
  deterministically and correctly, not just in theory.
- The two *prior* iOS builds (build numbers 1 and 2, already submitted to App Store Connect
  before this work) have different fingerprints (`769f3046...` and `a78e755d...`) because they
  predate `expo-updates` entirely — **neither can ever receive an OTA update**, by construction,
  which is exactly the safety property `fingerprint` is supposed to provide. Only build 3 onward
  can.
- `eas build` reported a pre-existing EAS dashboard "production" environment variable
  (`EXPO_PUBLIC_API_BASE_URL`) in addition to the one pinned in `eas.json` — both resolve to the
  identical, correct `https://path-backend.hostless.app/api/v1`; `eas.json`'s value takes
  precedence when both are present, per EAS's own documented resolution order. No stale/wrong
  value exists in either place.

## Release policy (why nothing is automatic)

- **No OTA update is ever published from a GitHub push.** Publishing is always a deliberate,
  local/CI-triggered `eas update` command run by a human after tests pass — see "Publishing" below.
- **`preview` before `production`, always**, for anything non-trivial. Publish to `preview`,
  install it on a test device/TestFlight-internal build, confirm it actually applied (see
  below) and that the fix works, *then* publish the same fix to `production`.
- **Apple App Review scope**: OTA updates must stay within what an interpreted-JS change can
  legitimately do inside the already-reviewed native app — bug fixes, copy/content changes,
  styling, and client-side logic. They must never: add a new native module/permission that
  wasn't in the reviewed binary (impossible anyway under `fingerprint` — see above), unlock a
  feature Apple hasn't seen, or change the app's primary purpose. Anything like that needs a new
  build and a new App Store review, not an OTA update.

## Verifying a build or update is what you think it is

1. **In-app** (fastest, no tooling): open the app → **Account → Settings**, scroll to the
   bottom. It shows `PATH v<version> · build` for a fresh App Store/TestFlight install with no
   OTA applied yet, or `PATH v<version> · <channel> · <first 8 chars of the update id>` once an
   OTA update has been applied. This is plain version/build info, nothing sensitive, visible to
   any signed-in user — useful for support ("what are you running?") as much as for QA.
2. **From the EAS dashboard / CLI**:
   ```
   eas channel:view production
   eas channel:view preview
   eas update:view <update-id>
   ```
3. **Confirming the right backend URL is embedded in a build**, without installing it:
   ```
   npx expo export --platform ios
   grep -a -oE "https://path-backend[a-zA-Z0-9./:_-]*" dist/_expo/static/js/ios/entry-*.hbc
   rm -rf dist
   ```
   (This is exactly how the URL was verified while setting this up.)

## Publishing a future OTA update

Always, in order:

```bash
# 1. From mobile/, with your fix committed:
npx tsc --noEmit
npm run lint
npm test

# 2. Publish to preview FIRST:
eas update --branch preview --channel preview --message "Describe the fix"

# 3. Install/launch a preview-channel build, confirm via Settings (see above) that the
#    channel/update id changed, and confirm the actual fix works.

# 4. Only after that's confirmed, publish the same commit to production:
eas update --branch production --channel production --message "Describe the fix"
```

A publish to `production` is a real production change and needs the same explicit approval any
other production release does — it is never run as a reflex after a merge.

## Rolling back / republishing a known-good update

Nothing is deleted or reverted "in place" — EAS Update works by re-pointing a channel at a
different, already-published update group.

```bash
# See what's been published to a channel/branch, newest first:
eas update:list --branch production

# Re-point the production channel back at a specific earlier (known-good) update group:
eas update:republish --channel production --group <update-group-id>
```

If a bad update somehow got published, the fastest mitigation is `update:republish` back to the
last-known-good group above — this takes effect for any device that hasn't yet launched with the
bad update, and for devices that have, on their next cold start (device-side `expo-updates` logic
also detects a repeatedly-crashing update and falls back automatically — see "Architecture" above).

## What is NOT done yet (needs your explicit go-ahead)

- Nothing has been published to either channel — both are empty.
- No new `eas build` has been run from this change — see the main report for exactly what
  command that would be and why it's being held for approval.
