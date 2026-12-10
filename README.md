# EZfinance Android — unified-finance-android

Native Android client (Kotlin + Jetpack Compose) of Unified Finance. This repository was
extracted from the `unified-finance` monorepo with `git subtree split --prefix=android`
(history preserved). The web app and the Supabase schema/migrations remain in
[`cyberhive54/unified-finance`](https://github.com/cyberhive54/unified-finance) — this repo
consumes the same Supabase project (same users/data) but contains no web code.

## Build locally

Requires JDK 17 and Android SDK platform 37.

```bash
cp local.properties.example local.properties   # fill in supabase.url / supabase.anonKey
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug                   # APK: app/build/outputs/apk/debug/
```

`local.properties` is gitignored and holds local config only (never commit real values;
the anon/publishable key is public by design, no service-role key ever ships in the app).
In CI the same values come from environment variables (`SUPABASE_URL`,
`SUPABASE_ANON_KEY`, `ATTACHMENTS_SIGNER_URL`, `ATTACHMENTS_SIGNER_HOSTS`) — see
`.github/workflows/build-apk.yml`. Photo/bill uploads call the deployed web app's
`/api/attachments/sign` endpoint over HTTPS (server-signed Cloudinary uploads).

## Parity contract (monorepo snapshots)

Two generators in `tools/` originally read from the monorepo root. Snapshots live in
`parity/` (dated, sync manually when the monorepo changes):

- `parity/DESIGN.md` — token source for `tools/generate_colors.py` → `app/.../ui/theme/Colors.kt` (generated output is committed; builds never need the snapshot)
- `parity/balance-index.ts` — source for `tools/generate-golden.mjs` → `app/src/test/resources/balance-golden.json` (committed fixture; the parity contract for the Kotlin balance engine)

## Docs

`SPEC.md` (spec) · `PLAN.md` / `PLAN_SLICE2.md` (implementation plans) ·
`DESIGN_DOCK.md` (dock design, superseded in part by the fixed-dock redesign —
see plan below) · `MUNIM_THREAT_MODEL.md` (BYOK AI threat model) ·
`inbox-migration-draft.sql` (AutoCapture draft schema).

Current direction (locked 2026-12-11): fixed 5-slot labelled dock + Telegram-style selector
bar + header bell/gear + Munim BYOK AI pill + SMS Inbox auto-capture + Glass settings.
Full plan: `android-dock-header-inbox-munim-plan.md` in the monorepo's `project planning/`.

## CI

Pushes to `main` touching app/build files (or manual *Run workflow*) trigger
`.github/workflows/build-apk.yml`: unit tests + lint gate, then debug APK as a downloadable
artifact (`ezfinance-debug-apk`). Doc-only pushes do not build.
