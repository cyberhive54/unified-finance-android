# Spec: EZfinance Android app — slice 1 (core)

Skills loaded: `interview-me`, `apple-design`, `spec-driven-development`, `planning-and-task-breakdown`.
Decisions source: `project planning/unified-finance-plan.md` §12b/§12c, `AGENTS.md` §8.

## Objective

A native Android app that uses the **same Supabase project and the same user account** as the web
app. Slice 1 delivers the daily-use path: **auth, Overview, Transactions, Accounts, Groups,
Settings**. The other seven modules follow in later slices.

User: you, on your phone. Why now: web v2 is polished, and a real AGSL glass engine now makes an
Apple-style feel achievable on Android.

Success (specific, testable):
1. Sign in / sign up against the dev Supabase project; session survives restart.
2. Overview, Transactions, Accounts, Groups and Settings read and write real rows under RLS.
3. All six palettes + light/dark/system + AMOLED are selectable and persist.
4. Glass surfaces use true refraction (Kyant Backdrop), not alpha+blur, on API 31+.
5. Press feedback on touch-down, haptics on commit, spring transitions, smooth scroll, reduced-motion
   and reduced-transparency equivalents.
6. Brand mark from `design/icon/`; Inter font bundled.
7. No secret or credential in tracked files; no APK built by an agent.

## Tech stack

- **Kotlin + Jetpack Compose**, Material 3, Navigation Compose, ViewModel + `StateFlow`.
- **minSdk 31** (AGSL requirement), JDK 17, Gradle wrapper, Android Gradle Plugin pinned at scaffold.
- **supabase-kt 3.9.0** (stable, Maven Central, confirmed 2026-11-03): BOM + `auth-kt` +
  `postgrest-kt`; Ktor OkHttp engine; kotlinx-serialization. No service-role key anywhere.
- **Kyant Backdrop `io.github.kyant0:backdrop:2.0.0`** + `io.github.kyant0:shapes:1.2.0` for
  refraction, chromatic aberration on motion, edge highlights and squircle geometry.
- **DataStore** for theme/session preferences. Coil deferred until attachments are needed.
- Inter font bundled in `res/font/`. Adaptive icon sourced from `design/icon/ezfinance-foreground.svg`.

## Commands

Run from `android/`. **Agents do not run any Gradle task without explicit per-task approval** —
this PC is low-RAM and has no emulator. These are the commands the human runs:

```powershell
.\gradlew.bat :app:compileDebugKotlin          # static compile check
.\gradlew.bat :app:testDebugUnitTest           # JVM unit tests
.\gradlew.bat :app:lintDebug                   # lint
.\gradlew.bat :app:assembleDebug               # MANUAL ONLY — produces the APK
.\gradlew.bat :app:connectedDebugAndroidTest   # requires a device/emulator
```

Agents may add tests and source, and may run non-Gradle static checks available in the repo.
No `assemble*`, `install*`, or emulator task is ever run autonomously.

## Project structure

```
android/
  SPEC.md, PLAN.md
  settings.gradle.kts, build.gradle.kts
  gradle/libs.versions.toml, gradle/wrapper/
  local.properties                      # gitignored; SDK path + Supabase URL/anon key
  app/src/main/java/com/ezfinance/app/
    EZFinanceApp.kt, MainActivity.kt
    data/
      SupabaseProvider.kt, SessionRepository.kt
      model/  (serializable row models)
      repository/  (AccountsRepository, TransactionsRepository, GroupsRepository, SettingsRepository)
    domain/  (use cases + BalancePort interface — see Open Questions)
    ui/
      theme/  (Color tokens for 6 palettes, ThemeStore, Type, Motion)
      navigation/  (AppNavHost, routes, auth guard)
      common/  (GlassSurface, Pressable, Button, Card, Field, ErrorState, Skeleton)
      feature/
        auth/  (sign in, sign up, forgot password)
        overview/ transactions/ accounts/ groups/ settings/
    app/src/main/res/
      font/ (Inter), values/ (colors, themes, strings),
      drawable/ (ic_launcher_foreground.xml), values/ic_launcher_background.xml,
      mipmap-anydpi-v26/ (ic_launcher.xml, ic_launcher_round.xml)
  app/src/test/java/...                   # JVM unit tests
  app/src/androidTest/java/...            # Compose tests (user-run only)
```

## Code style

Naming: `camelCase` functions/vars, `PascalCase` types, `UPPER_SNAKE` constants, `FeatureViewModel`
and `FeatureScreen`. One `@Composable` per file for screens; small shared composables grouped by
concern. State flows down, events flow up via `(Event) -> Unit`. Never put credentials in source.

Representative glass component (note the fixed effect order and the shape constraint when `lens()`
is present — both are verified failure modes in the field guide):

```kotlin
@Composable
fun GlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { RoundedCornerShape(20.dp) }, // MUST be CornerBasedShape when lens() is used
            effects = {
                vibrancy()                         // 1. restore saturation
                blur(8f.dp.toPx())                  // 2. fog the sampled background
                lens(16f.dp.toPx(), 32f.dp.toPx())  // 3. refract last
            },
        ),
        content = content,
    )
}
```

The background node must attach `Modifier.layerBackdrop(backdrop)` or the glass samples nothing.
Record only when a glass overlay is actually present — an unconditional recording costs a full-screen
offscreen render every frame.

## Testing strategy

| Level | Tool | Covers | Where |
|---|---|---|---|
| Unit | JVM JUnit | Mapping, validation, theme-token conversion, auth state transitions, balance parity vectors | `app/src/test/java/` |
| Compose UI | `createComposeRule` | Navigation, auth guard, theme switching, reduced-motion | `app/src/androidTest/java/` (user-run) |
| Manual | Installed APK | Glass feel, spring interruption, haptics, smooth scroll, safe zones | Your phone; feedback to agent |

No E2E suite runs in this environment (no emulator, no auto build). Unit tests are written alongside
each slice and reported as "written, awaiting your run" until you execute them.

## Boundaries

- **Always:** read Supabase through RLS-scoped user session; validate all input at the UI boundary;
  never store secrets in git; update `PROGRESS_TRACKER.md` after each session; keep one canonical
  balance source (see Open Questions).
- **Ask first:** adding any Gradle dependency; touching Supabase schema or RLS; choosing a new SDK
  platform that needs downloading; any Gradle task execution; password-reset deep-link strategy.
- **Never:** auto-build/install an APK; run an emulator; add a service-role key; commit `local.properties`
  or `.env*`; duplicate balance logic without approval; contact GitHub for this repo.

## Success criteria — slice 1 gate

- [ ] All five module flows work against live dev Supabase under RLS with a real login.
- [ ] Six themes × light/dark/system × AMOLED switch and persist across restart.
- [ ] Glass appears on nav/toolbar/sheets using Backdrop; no `alpha + blur` counterfeit.
- [ ] Press-down feedback, haptics on commit, springs, smooth scroll, reduced-motion variants.
- [ ] Adaptive icon and Inter render correctly; launch icon matches `design/icon/`.
- [ ] Unit tests written for every pure component; lint and compile instructions provided.
- [ ] Zero tracked secrets; zero agent-run APK builds; tracker and decision log updated.

## Open questions (need your answer before implementation)

1. **Balance engine (critical).** Locked rule: one balance engine, no duplicated logic. The web
   engine is TypeScript in `src/lib/balance`; Supabase has **no** balance RPC today. Options:
   (a) add RPCs to SQL (schema change — ask first), (b) port pure functions to Kotlin and lock them
   with shared golden test vectors from the TS engine, (c) defer computed balances to slice 2 and
   show only raw rows in slice 1. My recommendation: **(b)** with golden vectors — no schema change,
   no hosted web dependency — but it is a literal duplication, so I will not proceed without approval.
2. **SDK platform.** This machine has only `android-34` installed; modern Compose/supabase-kt may
   need compileSdk 35+. May I target 34, or may I ask you to install a newer platform manually?
3. **Gradle permission.** You said never auto-build an APK. May agents run `:app:testDebugUnitTest`
   and `:app:lintDebug` (still Gradle, but no APK), or should *all* Gradle execution stay manual?
4. **Password reset.** Android needs a deep link to complete Supabase recovery. Custom scheme
   `ezfinance://auth/reset` is easiest but needs a Supabase redirect-URL allowlist entry; HTTPS App
   Links need `assetlinks.json` on `ezfinance.ashishr.in` (not live). Include reset in slice 1 or
   defer to slice 2?
5. **Signup confirmation.** Does the dev Supabase project require email confirmation? That changes
   the signup screen's success state.
6. **Application id.** `com.ezfinance.app` — accept, or prefer another?
