# Implementation plan: EZfinance Android — slice 1

Spec: `android/SPEC.md`. Decisions: `project planning/unified-finance-plan.md` §12b–§12d.
This plan is written against the spec; do not start a task whose spec section is still open.

## Overview

Build the Android project bottom-up in vertical slices: foundation → design system → auth/navigation →
balance parity → five module flows → polish. Each task leaves the project in a compilable state and
adds tests. No APK is built by an agent; verification is `:app:testDebugUnitTest` + `:app:lintDebug`,
with the human building and running the APK.

## Architecture decisions

- **Single Supabase client** created once in `EZFinanceApp`, injected via a small provider. No
  service-role key; all reads/writes run under the signed-in user's RLS.
- **Balance parity by golden vectors**, not by RPC: the pure TS balance functions are ported to
  `domain/`, and vectors generated from the web engine are committed as test fixtures.
- **Theme tokens are precomputed hex** from the six oklch palettes. Compose has no oklch color type;
  converting at runtime would drift from the web.
- **Glass is centralized** in one `GlassSurface` component with correct effect order and backdrop
  recording; features never implement their own blur.
- **State is one-way**: repositories expose `StateFlow`/`Result`, ViewModels expose UI state, screens
  emit events. No second state container.

## Dependency graph

```
1. Gradle scaffold ──┬── 2. Theme tokens ──── 3. Glass/UI primitives
                     ├── 4a. Supabase client ── 4b. Auth screens ── 5. Navigation/shell
                     └── 12. Icon/manifest (can start after 1)
6a. Golden vectors (from web, read-only) ── 6b. Kotlin balance port
5 + 6b ──┬── 7. Accounts ──┐
         ├── 8. Transactions ├─ 9. Overview ── 10. Groups ── 11. Settings ── CHECKPOINT
         └── ...
```

## Task list

### Phase 1 — Foundation

**Task 1: Gradle scaffold and version catalog**
- Acceptance: `android/` opens as a standalone Gradle project; `minSdk 31`, `applicationId
  com.ezfinance.app`, JDK 17; all dependency versions in `gradle/libs.versions.toml`; `local.properties`
  and `*.local` gitignored.
- Verify: `.\gradlew.bat :app:lintDebug` (agent-run); project files reviewed; no secrets staged.
- Dependencies: none
- Files: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`,
  `app/build.gradle.kts`, `.gitignore`
- Scope: M. **Note:** obtain `gradle-wrapper.jar` from the official Gradle distribution — a file
  download, not a build. Do not run `assemble*`.

**Task 2: Theme system and Inter typography**
- Acceptance: six palettes × light/dark × AMOLED tokens as Compose `Color`; system-mode resolution;
  DataStore persistence; Inter bundled in `res/font/`; type scale with size-specific tracking;
  reduced-motion/reduced-transparency helpers.
- Verify: unit tests for token values and mode resolution; lint.
- Dependencies: 1
- Files: `ui/theme/Colors.kt`, `ui/theme/Theme.kt`, `ui/theme/Type.kt`, `ui/theme/ThemeStore.kt`,
  `res/font/*`
- Scope: M

**Task 3: Glass and shared UI primitives**
- Acceptance: `GlassSurface` uses `rememberLayerBackdrop`/`layerBackdrop`/`drawBackdrop` with
  `vibrancy → blur → lens` order and `RoundedCornerShape` when `lens()` is present; recording is
  conditional; `Pressable` gives touch-down feedback + haptics; Button/Card/Field/ErrorState/Skeleton;
  spring defaults with reduced-motion cross-fades.
- Verify: unit tests for spring/reduced-motion policy; lint.
- Dependencies: 2
- Files: `ui/common/GlassSurface.kt`, `Pressable.kt`, `Primitives.kt`, `Motion.kt`
- Scope: M

### Checkpoint: Foundation
- [ ] Unit tests and lint pass.
- [ ] No `assemble*`/emulator task was run.
- [ ] Review theme tokens against `DESIGN.md` before continuing.

### Phase 2 — Auth, navigation, balance parity

**Task 4a: Supabase provider and session repository**
- Acceptance: one `createSupabaseClient` using URL/anon key from `local.properties` → BuildConfig;
  auth-kt + postgrest-kt + Ktor OkHttp; session persisted across restart; sign-in/sign-up/sign-out/
  reset-password calls wrapped in a repository returning typed results; no secret in tracked files.
- Verify: unit tests for repository error mapping (fake auth source); lint.
- Dependencies: 1
- Files: `data/SupabaseProvider.kt`, `data/SessionRepository.kt`, `data/model/Session.kt`
- Scope: M

**Task 4b: Auth screens and reset deep link**
- Acceptance: sign in, sign up (immediate entry — no email confirmation), forgot-password, reset
  confirmation via `ezfinance://auth/reset`; inline errors; auth guard redirects unauthenticated users.
- Verify: unit tests for form validation and auth-state mapping; lint. Human confirms redirect URL
  allowlist entry in dev Supabase.
- Dependencies: 3, 4a
- Files: `ui/feature/auth/SignInScreen.kt`, `SignUpScreen.kt`, `ForgotPasswordScreen.kt`,
  `ResetPasswordScreen.kt`, `AuthViewModel.kt`
- Scope: M

**Task 5: Navigation and app shell**
- Acceptance: authenticated NavHost with Overview/Transactions/Accounts/Groups/Settings routes;
  bottom bar is glass with press feedback; back/forward follows one path; no duplicate tab system.
- Verify: Compose navigation unit test for route graph; lint.
- Dependencies: 3, 4b
- Files: `ui/navigation/AppNavHost.kt`, `ui/navigation/Routes.kt`, `MainActivity.kt`
- Scope: S

**Task 6a: Generate balance golden vectors from the web engine**
- Acceptance: fixture file of inputs → expected outputs produced by running the existing TS balance
  functions read-only; covers account balance, contact balance, group net and multi-currency cases.
- Verify: fixture committed with a generator note; no change to web source.
- Dependencies: none (read-only on web code)
- Files: `app/src/test/resources/balance-golden.json`, `android/tools/generate-golden.mjs`
- Scope: S

**Task 6b: Kotlin balance port**
- Acceptance: pure Kotlin equivalents under `domain/`; every golden vector passes; no Android
  framework dependency in the domain layer.
- Verify: `:app:testDebugUnitTest` with golden-vector suite; lint.
- Dependencies: 6a
- Files: `domain/BalanceEngine.kt`, `domain/Money.kt`, `domain/BalanceGoldenTest.kt`
- Scope: M

### Checkpoint: Auth + parity
- [ ] Unit tests and lint pass.
- [ ] Human built the APK once and confirmed sign-in, sign-up, reset deep link and theme switching.
- [ ] Golden vectors pass with zero drift.

### Phase 3 — Module flows (vertical slices)

**Task 7: Accounts**
- Acceptance: list accounts, create account, see balance from the ported engine, RLS-scoped queries,
  loading/error/empty states.
- Verify: repository unit tests; lint. Human smoke: create an account on the phone.
- Dependencies: 5, 6b
- Files: `data/repository/AccountsRepository.kt`, `ui/feature/accounts/AccountsScreen.kt`,
  `AccountsViewModel.kt`
- Scope: M

**Task 8: Transactions**
- Acceptance: list/search transactions, add income/expense, filters, attachment placeholder; writes
  go through postgrest under RLS.
- Verify: repository + filter unit tests; lint. Human smoke: add a transaction.
- Dependencies: 5, 6b
- Files: `data/repository/TransactionsRepository.kt`, `ui/feature/transactions/TransactionsScreen.kt`,
  `TransactionsViewModel.kt`
- Scope: M

**Task 9: Overview**
- Acceptance: KPI row from the same balance port; recent activity; budget/goal progress cards;
  group-balance summary; tap-through to source modules.
- Verify: mapping unit tests; lint. Human smoke: compare totals against web.
- Dependencies: 7, 8
- Files: `ui/feature/overview/OverviewScreen.kt`, `OverviewViewModel.kt`,
  `data/repository/OverviewRepository.kt`
- Scope: M

**Task 10: Groups**
- Acceptance: list groups, group detail, balances and settle-up summary; invite/join deferred if it
  needs schema changes.
- Verify: repository unit tests; lint.
- Dependencies: 5, 6b
- Files: `data/repository/GroupsRepository.kt`, `ui/feature/groups/GroupsScreen.kt`,
  `GroupsViewModel.kt`
- Scope: M

**Task 11: Settings**
- Acceptance: theme palette/mode/AMOLED toggles persisted; notifications toggles (client-side,
  matching web); logged-in password change; sign out; no secrets displayed.
- Verify: preference + validation unit tests; lint.
- Dependencies: 2, 4a, 5
- Files: `ui/feature/settings/SettingsScreen.kt`, `SettingsViewModel.kt`,
  `data/repository/SettingsRepository.kt`
- Scope: M

**Task 12: Adaptive icon and launch polish**
- Acceptance: foreground/background VectorDrawables from `design/icon/`; `ic_launcher.xml` and
  `ic_launcher_round.xml`; splash/edge-to-edge; haptics on commit; no stray AI artifacts.
- Verify: lint; human checks installed launcher icon at 48dp and in the app drawer.
- Dependencies: 1, 3
- Files: `res/drawable/ic_launcher_foreground.xml`, `res/values/ic_launcher_background.xml`,
  `res/mipmap-anydpi-v26/ic_launcher.xml`, `AndroidManifest.xml`
- Scope: S

### Checkpoint: Slice 1 complete
- [ ] Every task's unit tests and lint pass.
- [ ] Human built and installed the APK; all five modules work against live Supabase.
- [ ] Six themes + AMOLED verified on device; glass, haptics and smooth scroll feel right.
- [ ] Zero tracked secrets; tracker and decision log current.

## Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| compileSdk platform missing | High | User installs 35+ manually before Task 1 verification; no auto-download |
| Backdrop 2.0.0 API drift | High | Verify exact API against upstream during Task 3; `lens()` + `RoundedCornerShape` crash is documented |
| supabase-kt session storage API | Medium | Check 3.9.0 docs at Task 4a; fall back to explicit token persistence if needed |
| Golden vector drift | High | Fail the build on any mismatch; update vectors only via the documented generator |
| Low-RAM PC | High | Never run parallel Gradle tasks; no emulator; no `assemble*` by agents |
| Redirect allowlist pending | Medium | Human adds `ezfinance://auth/reset` to dev Supabase before Task 4b smoke test |
| Scope creep into seven deferred modules | Medium | Not in slice 1; add to spec first, then plan |

## Parallelization

- Safe in parallel: Task 2 and Task 4a (different files); Task 6a is independent and read-only.
- Sequential: 1 → 2 → 3; 4a → 4b → 5; 6a → 6b; 5 + 6b → 7–11.
- One agent per file set; no two agents edit the same file.
