# Implementation plan: EZfinance Android — slice 2

Status: **implemented and gated 2026-11-29** — all 18 tasks landed. `:app:testDebugUnitTest`
152 tests / 0 failures, `:app:lintDebug` 0 errors. The only item still open is the **human APK
smoke** (the user builds and installs; agents never run `assemble*`). The 14 decisions below were
resolved by the user on 2026-11-28 and remain authoritative.

Superseded in part: Task 0a's "sixth bottom-bar Menu item opening a modal sheet" was replaced by
the hybrid module dock in `android/DESIGN_DOCK.md` (implemented 2026-11-29). Read that document
for the current navigation shape; everything else in this plan still describes what shipped.

Spec/decisions: `android/SPEC.md`, `android/PLAN.md` (slice 1), `project planning/unified-finance-plan.md`
§12b–§12g, `project planning/PRODUCT.md`, `project planning/INFORMATION_ARCHITECTURE.md`,
`project planning/ANDROID_HANDOFF.md`.

## Overview

Slice 1 delivered auth, navigation, glass shell, Accounts, Transactions, Overview, Groups, Settings
and launch polish. Slice 2 ports the seven deferred modules: **Budget, Goals, Analytics, Reports,
Ledger, Contacts, Bills**. Work proceeds in thin vertical slices: repository + pure mapping first,
then UI, then integration into the single NavHost and Overview tap-throughs. Every task leaves the
project compiling; agents run only `:app:testDebugUnitTest` and `:app:lintDebug`. APK builds remain
manual and user-initiated (`AGENTS.md` §8).

## Skill contract (UI work must load these every session)

| Skill | Mandated use in slice 2 |
|---|---|
| `apple-design` | Respond on pointer-down; springs from the current on-screen value; interruptible and velocity-aware gestures; symmetric enter/exit; rubber-band at bounds; haptics on commit; reduced-motion/transparency equivalents. Apply to every form, drawer, filter chip and chart interaction. |
| `impeccable` (Operate mode + craft-floor) | Operate UI serves a task: earned familiarity, no invented affordances, one family/scale, restrained accent, skeleton loading, real empty/error/state vocab, contrast ≥4.5:1 body and ≥3:1 large, no kicker/eyebrow, no identical-card-grid as page structure. |
| `unslop-ui` | No purple/indigo defaults, no cream/serif "tasteful default", no emoji-as-icons, no gradient text, no glow. Every deliberate style choice traces to `DESIGN.md`/`unified-finance-plan.md`. |
| `frontend-ui-engineering` | Separate repository/ViewModel from presentation; all interactive elements labelled and focusable; loading/empty/error states; consistent component vocabulary; no arbitrary px values outside the 4/8/12/16/24 scale. |
| `mobile-android-design` | Material 3 roles, 48dp touch targets, `LazyColumn` for long lists, state hoisting, `WindowSizeClass` only if a real tablet layout is in scope, content descriptions on interactive elements. |
| `compose-visuals-footguns` | Before charts read `dont-slice-one-circle-between-unrelated-measures`, `delta-absent-not-infinite`, `equal-buckets-or-no-buckets`, `partial-chart-must-say-so`; before lists read `shimmer-skeleton-loaders` and `touch-indication-bounds-and-alpha`; never implement a second blur — reuse `GlassSurface`. |
| `stitch-generate-design` + `stitch-enhance-prompt` | Produce **mobile reference screens** for each module before its UI task; prompts contain layout/content only, no colours/fonts (tokens live in the Stitch design system). Store links/IDs in `.stitch/metadata.json`; no generated HTML ships in the app. |
| `source-driven-development` + `supabase` | Verify every supabase-kt/Compose API against the installed version's sources or official docs; check the Supabase changelog; RLS-scope every query; no service-role key anywhere. |

## Architecture decisions

**Locked (carry forward from slice 1):**

- One Supabase client from `SupabaseProvider`; all reads/writes under the signed-in RLS session.
- One balance engine: `domain/BalanceEngine.kt` + golden vectors. Slice 2 calls it; no new sign,
  rollover or split formula, no RPC, no schema change without explicit approval.
- Theme tokens are precomputed hex; six palettes × light/dark/system × AMOLED; `LocalContentColor`
  and `colorScheme.background` are set by `EZFinanceTheme`/`GlassAppScaffold` — do not regress them.
- Glass is centralised in `ui/common/GlassSurface.kt` (`vibrancy → blur → lens`, sibling source).
- One NavHost, one back stack, one glass bottom bar; repositories expose `Result`/`StateFlow`,
  ViewModels expose UI state, screens emit events.
- Inter font, 12/8/4 radii, 4/8/12/16/24 spacing, Motion springs with reduced-motion equivalents.
- Signed Cloudinary uploads only — never an unsigned preset, never an API secret in the app.

**Decisions resolved by the user (2026-11-28), pending final plan approval:**

- Navigation grows from 5 to 12 destinations. **Keep five fixed bottom-bar items** (Overview,
  Transactions, Accounts, Groups, Settings) and add a **sixth "Menu" item** that opens a **modal
  sheet of the remaining seven tabs** (Budget, Goals, Analytics, Reports, Ledger, Contacts, Bills).
  One NavHost, one back stack, no duplicate tab system.
- Charts: **Compose `Canvas` only** using theme tokens (`accent`, `chartSecondary`, `border`,
  `textMuted`) and an accessible data-table toggle. No chart dependency.
- Display currency: **explicit "Unconverted"** using per-entry FX snapshots + stored `exchange_rates`;
  never invent a 1:1 rate.
- Reports: **unified four-tab surface only**; do not port the legacy dedicated ledger-report page.
- Signed uploads: Android calls the **deployed web app's `/api/attachments/sign` over HTTPS** (the
  website will be hosted on Vercel). No Cloudinary API secret in the app; the signer URL is a
  non-secret BuildConfig/local.properties value. Contacts photo and Bills image tasks are unblocked
  by this decision.
- Module order: **Personal planning → Insight → Ledger family**.
- Goal/transaction link: **`metadata.goalAllocations` is canonical**; the read side must match it.
- Notifications: **keep Android's client-side DataStore toggles** for this slice.
- Import/export: **include both** the one CSV wizard and the one ZIP exporter in slice 2.
- Date presets: **unified Reports' five presets** everywhere (`all`, `this-month`, `last-30-days`,
  `last-90-days`, custom).
- Delete semantics: **standardise soft delete + audit** for all modules, including contacts and bills.
- Analytics: **web parity** for month/year selector behaviour.
- Recurring budgets: **badge-only** (no processor), matching web.
- Goal lifecycle: **derived parity** (status from amounts + `goal_logs`, not a written `achieved`).

## Dependency graph

```
0a. Bottom-bar Menu item + modal sheet of 7 tabs + shared chart/filter contract + Stitch refs
        │
        ├── 1. Budget repository ── 2. Budget UI ──┐
        ├── 3. Goals repository ─── 4. Goals UI ───┤
        ├── 5. Analytics data ───── 6. Analytics UI┤
        ├── 7. Reports data ─────── 8. Reports UI ─┤
        ├── 9. Ledger repo ─────── 10. Ledger UI ──┤
        ├── 11. Contacts repo ──── 12. Contacts UI ┤
        └── 13. Bills repo ─────── 14. Bills UI ───┘
                    └── 8b. CSV wizard + ZIP export (after 7, 9, 11, 13)
                                                    ├── 15. Overview tap-throughs
                                                    └── 16. Slice-2 gate / human smoke
```

Risk-first: the Menu navigation shape, Canvas-only chart contract and hosted-web signing route are
already decided; no open question blocks the first module task.

## Task list

### Phase 0 — Foundation

**Task 0a: Navigation for 12 destinations**
- Description: extend `Routes`/`AppNavHost` with seven new destinations. Add a **sixth bottom-bar
  "Menu" item** that opens a **modal sheet listing the seven extra tabs**; selecting one navigates and
  dismisses the sheet. Keep one NavHost, one back stack; update pure route-graph tests.
- Acceptance: all 12 destinations reachable; bottom bar has five module items plus Menu; sheet shows
  seven tiles; back from a module returns through the same path; no duplicate tab system;
  `singlePathNavigate` still pure; sheet is dismissible by swipe/back/tap-outside and uses haptics.
- Verification: route-graph unit tests; lint. Human: tap-through on device.
- Dependencies: none (navigation shape decided by the user).
- Files: `ui/navigation/Routes.kt`, `ui/navigation/AppNavHost.kt`,
  `test/.../ui/navigation/RoutesTest.kt`.
- Scope: M. UI skills: apple-design (sheet enters/exits on the same path, interruptible),
  mobile-android-design (48dp targets), compose-visuals-footguns (glass sheet via `GlassSurface`).
- **Gate:** route graph test + lint; human confirms the Menu sheet before module UI starts.

**Task 0b: Shared list/filter and chart contract**
- Description: define pure filter helpers and one theme-aware chart primitive (bars, donut, trend)
  using **Compose Canvas only**, with an accessible data-table toggle; no second blur, no dependency.
- Acceptance: chart colours follow `accent`/`chartSecondary`/`border`/`textMuted` and re-read tokens
  on theme change; zero/dust/no-baseline cases render as absence, never `+100%`/infinity/`+0%`;
  unrelated counts use concentric arcs or separate bars, never one sliced circle; equal-width buckets;
  every chart has a text-table equivalent.
- Verification: unit tests for chart data guards + percent-delta; lint.
- Dependencies: 0a.
- Files: `ui/common/Charts.kt`, `ui/common/ChartTable.kt`, `ui/common/Filters.kt`, tests.
- Scope: M. UI skills: compose-visuals-footguns (4 chart references), impeccable Operate,
  unslop-ui (no violet/indigo series), apple-design (interruptible chart interactions).

**Task 0c: Stitch design references for the seven modules**
- Description: generate one mobile reference screen per module in the existing Stitch project using
  `stitch-enhance-prompt` → `stitch-generate-design`; record IDs/URLs in `.stitch/metadata.json`.
- Acceptance: seven screens titled Budget, Goals, Analytics, Reports, Ledger, Contacts, Bills;
  prompts contain structure only; no generated HTML ships in the app; screenshots reviewed by human.
- Verification: metadata committed; human visual review of each screen before its UI task.
- Dependencies: 0a (route shape known).
- Files: `.stitch/metadata.json`.
- Scope: S. UI skills: stitch-generate-design, stitch-enhance-prompt, unslop-ui, apple-design.

### Checkpoint: Foundation
- [ ] Route graph tests + lint pass; human approved the navigation shape.
- [ ] Chart contract tests pass; no new dependency added without approval.
- [ ] Seven Stitch screens recorded and reviewed.

### Phase 1 — Personal planning modules

**Task 1: Budget repository and pure period/rollover mapping**
- Description: RLS-scoped `budgets`/`budget_logs` reads and writes, overall vs category grouping,
  spend from the canonical engine's personal entries, explicit rollover preview.
- Acceptance: amount/currency validation; period ranges (weekly/monthly/yearly/custom) computed by a
  pure function; spend = Σ personal live out entries in period (USD snapshot), never a new formula;
  rollover creates the next budget and a log row only on explicit action; soft-deleted budgets excluded.
- Verification: unit tests for period ranges, spend, rollover preview, validation; lint.
- Dependencies: 0a.
- Files: `data/model/BudgetModels.kt` (extend partial `BudgetRow` in `OverviewModels.kt`),
  `data/repository/BudgetRepository.kt`, tests.
- Scope: M. No UI.

**Task 2: Budget UI**
- Description: active/history tabs, KPI row, overall/category lists, create/edit/view/history/rollover
  drawers using existing `EZCard`/`EZField`/`Pressable`, never native dialogs.
- Acceptance: all states (loading/empty/error/selected) present; inline errors; rollover amount editable
  with preview; `recurring` is a display-only badge (no processor, web parity); tap-through from Overview
  budget progress card.
- Verification: ViewModel validation tests; lint. Human smoke on device.
- Dependencies: 0b, 0c, 1.
- Files: `ui/feature/budget/BudgetScreen.kt`, `BudgetViewModel.kt`, `ui/navigation/AppNavHost.kt`,
  `ui/feature/overview/OverviewScreen.kt`.
- Scope: M. UI skills: all in the contract, especially apple-design (drawer interruptibility),
  impeccable Operate (no identical card grid as structure), unslop-ui (no emoji icons).

**Task 3: Goals repository and derived status mapping**
- Description: RLS-scoped `goals`/`goal_logs`/`priorities` reads and writes; contributions, pause/
  activate/archive from logs; derived `goalStatus`; linked transactions.
- Acceptance: current/target validation; contribution changes `current_amount` and writes a log;
  derived status (upcoming/in_progress/delayed/completed/archived) matches web — never write
  `status='achieved'`; appearance/paused state read from `goal_logs.metadata`; transaction links use
  `metadata.goalAllocations` as the canonical key and the read side matches it; no new schema.
- Verification: unit tests for status derivation, contribution validation, log mapping, metadata key; lint.
- Dependencies: 0a.
- Files: `data/model/GoalModels.kt`, `data/repository/GoalsRepository.kt`, tests.
- Scope: M.

**Task 4: Goals UI**
- Description: KPI row, active/completed/archived sections, 9-option sort, detail drawer with
  contribution form, pause/activate/archive actions and activity log.
- Acceptance: destructive actions use drawers with "Pause instead"/"Archive instead" alternatives;
  progress uses the locked radius/scale; no hard-coded `₹`; empty/error/loading states.
- Verification: ViewModel tests; lint. Human smoke.
- Dependencies: 0b, 0c, 3.
- Files: `ui/feature/goals/GoalsScreen.kt`, `GoalsViewModel.kt`, `ui/navigation/AppNavHost.kt`,
  `ui/feature/overview/OverviewScreen.kt`.
- Scope: M. UI skills: full contract; frontend-ui-engineering for state coverage.

### Checkpoint: Personal planning modules
- [ ] Budget and Goals tests + lint pass.
- [ ] Human compared Budget/Goal numbers and drawers with web on device.
- [ ] No duplicated balance or status formula introduced.

### Phase 2 — Insight modules

**Task 5: Analytics data and pure buckets**
- Description: RLS reads of personal entries/categories/accounts/rates; `buildAnalytics` port with
  six-month trend, category and account buckets, USD snapshot applied once, transfers excluded.
- Acceptance: pure functions with golden-style fixtures; **web parity** for month/year semantics
  (six-month trend ending at the anchor; category/account buckets from the anchor month); theme-aware
  palette source exposed as tokens; no writes.
- Verification: unit tests for buckets/delta guards and anchor-month semantics; lint.
- Dependencies: 0a, 0b.
- Files: `data/repository/AnalyticsRepository.kt`, tests.
- Scope: M.

**Task 6: Analytics UI**
- Description: month/year selectors, KPI row with guarded deltas, three charts plus accessible data
  table toggle, theme-aware colours.
- Acceptance: no `+100%` against empty baseline; no `+0%` on a fall; unrelated counts not sliced into
  one circle; account chart excludes transfers; chart palette changes live with theme/AMOLED.
- Verification: chart-data tests; lint. Human smoke.
- Dependencies: 0b, 0c, 5.
- Files: `ui/feature/analytics/AnalyticsScreen.kt`, `AnalyticsViewModel.kt`,
  `ui/navigation/AppNavHost.kt`.
- Scope: M. UI skills: compose-visuals-footguns chart set, apple-design, unslop-ui,
  frontend-ui-engineering (accessible table).

**Task 7: Reports data and pure tabs**
- Description: unified four-tab data (Combined / Personal / Ledger / Groups), date presets + custom,
  display currency with explicit unconverted state, per-module rows side by side (never summed).
- Acceptance: custom incomplete range selects no rows; module amounts never added together; FX missing
  renders "Unconverted"; date presets are the unified five (`all`, `this-month`, `last-30-days`,
  `last-90-days`, custom); **unified Reports only** — no dedicated ledger-report page.
- Verification: unit tests for tab mapping/date ranges/unconverted state; lint.
- Dependencies: 0a, 5.
- Files: `data/repository/ReportsRepository.kt`, `ui/feature/reports/report-data.kt`, tests.
- Scope: M.

**Task 8: Reports UI**
- Description: four tabs with keyboard/semantics, filters, per-tab tables, combined source links,
  and an export panel that delegates to Task 8b.
- Acceptance: explicit unconverted banner/cells; five date presets; no duplicate charts; tables readable
  at phone width (horizontal scroll or stacked rows, not truncated numbers).
- Verification: tab-state tests; lint. Human smoke.
- Dependencies: 0b, 0c, 7.
- Files: `ui/feature/reports/ReportsScreen.kt`, `ReportsViewModel.kt`, `ui/navigation/AppNavHost.kt`.
- Scope: M. UI skills: impeccable Operate (density/tables), mobile-android-design, unslop-ui.

**Task 8b: One CSV wizard and one ZIP exporter**
- Description: port the web's single three-step CSV wizard with a module source selector (personal,
  ledger; split disabled) and the one ZIP exporter producing `personal.csv`, `ledger.csv`, `groups.csv`
  and `snapshot.json`. Escaped cells, spreadsheet-formula prefixes neutralised, create-only import.
- Acceptance: exactly one wizard and one exporter; no per-module importers; create-only; RFC-style
  escaping; ZIP contents verified by a JVM unit test; no new dependency without ask-first approval.
- Verification: wizard step/validation tests + export archive test; lint.
- Dependencies: 7, 9, 11, 13 (needs all module row models) — implement after those repositories exist.
- Files: `ui/feature/import/ImportScreen.kt`, `ImportViewModel.kt`, `data/repository/ImportRepository.kt`,
  `data/repository/ExportRepository.kt`, tests.
- Scope: L — split into two increments (wizard, then exporter), each tested and committed separately.

### Checkpoint: Insight modules
- [ ] Analytics/Reports tests + lint pass.
- [ ] Human verified charts, tables and unconverted states against web.
- [ ] CSV wizard and ZIP exporter committed in separate increments (after ledger repositories exist).

### Phase 3 — Ledger and contacts

**Task 9: Ledger repository, filters and audit**
- Description: RLS-scoped `ledger_entries` (`source='ledger'`), contacts/bills/attachment refs,
  canonical balances, running balance including the current row, soft delete with one `activity` row
  containing ids + reason.
- Acceptance: "You Gave"=`in`, "You Got"=`out`; KPI labels "You are owed"/"You owe"; search-in modes,
  type/contact filters, **unified five date presets** and sort as pure functions; no hard-coded currency;
  no native confirm; standardised soft delete + one `activity` row with ids and reason.
- Verification: unit tests for filters, running balance, audit payload; lint.
- Dependencies: 0a.
- Files: `data/model/LedgerModels.kt`, `data/repository/LedgerRepository.kt`, tests.
- Scope: M.

**Task 10: Ledger UI**
- Description: quick-add buttons preselecting type, filter bar, paginated list with checkboxes,
  entry drawer, bulk-delete drawer with reason, bill badge, KPI row.
- Acceptance: all states; running balance visible per row; delete is soft with audit; edit logs
  contact/type changes to `activity`; tap-through from Overview owed/owe KPIs.
- Verification: ViewModel tests; lint. Human smoke.
- Dependencies: 0b, 0c, 9.
- Files: `ui/feature/ledger/LedgerScreen.kt`, `LedgerViewModel.kt`, `ui/navigation/AppNavHost.kt`,
  `ui/feature/overview/OverviewScreen.kt`.
- Scope: M. UI skills: full contract; apple-design (press feedback), unslop-ui (no emoji).

**Task 11: Contacts repository and search**
- Description: RLS-scoped `contacts` (incl. `address`), balances from canonical engine, weighted
  relevance search (name 1000 / phone-email 400, prefix outranks substring), 9 sorts, photo upload
  bridge.
- Acceptance: create/edit/**soft-delete with an `activity` audit row** (standardised decision); delete
  warns linked entries keep amounts but lose the link; photo upload obtains a signature from the
  deployed web `/api/attachments/sign` over HTTPS; no local round-tripping of images.
- Verification: unit tests for search ranking/sort/balance/audit payload; lint.
- Dependencies: 0a, 9 (shared `activity` helper), hosted-web signer URL configured in gitignored
  local.properties → BuildConfig (non-secret).
- Files: `data/model/ContactModels.kt`, `data/repository/ContactsRepository.kt`, tests.
- Scope: M.

**Task 12: Contacts UI**
- Description: card/list/grid views, search with highlighted segments, KPI row, form drawer, detail
  drawer with stats and 6-month trend.
- Acceptance: three views; 48dp targets; empty/loading/error; no emoji avatar fallback; signed photo
  via the hosted web signer (no secret in the app, no unsigned preset).
- Verification: search-mapping tests; lint. Human smoke.
- Dependencies: 0b, 0c, 11.
- Files: `ui/feature/contacts/ContactsScreen.kt`, `ContactsViewModel.kt`, `ui/navigation/AppNavHost.kt`.
- Scope: M. UI skills: full contract; compose-visuals-footguns chart reference for trend.

**Task 13: Bills repository**
- Description: RLS-scoped `ledger_bills` + `attachments` metadata, create/view/delete, optional link
  to ledger entry/contact, HTTPS-only image URL validation.
- Acceptance: image required on create; MIME/size validation (JPEG/PNG/WebP ≤6 MB) enforced at the
  boundary; **soft delete + `activity` audit** (standardised decision) keeps the attachment record;
  signature obtained from the hosted web signer; no unsigned upload.
- Verification: validation tests; lint.
- Dependencies: 0a, 9, hosted-web signer URL configured in gitignored local.properties.
- Files: `data/model/BillModels.kt`, `data/repository/BillsRepository.kt`, tests.
- Scope: M.

**Task 14: Bills UI**
- Description: add-bill drawer with image picker, table with thumbnail/metadata/links, safe viewer,
  delete drawer.
- Acceptance: no `Coil` dependency added without approval; viewer uses only safe HTTPS URLs; empty/
  error/loading states; no native dialogs.
- Verification: ViewModel validation tests; lint. Human smoke.
- Dependencies: 0b, 0c, 13.
- Files: `ui/feature/bills/BillsScreen.kt`, `BillsViewModel.kt`, `ui/navigation/AppNavHost.kt`.
- Scope: M. UI skills: full contract; frontend-ui-engineering (states).

### Checkpoint: Ledger family
- [ ] Ledger/Contacts/Bills tests + lint pass.
- [ ] Human verified wording, running balance, soft delete and photo/bill flows.

### Phase 4 — Integration

**Task 15: Overview tap-throughs and final integration**
- Description: wire budget/goal progress cards, owed/owe KPIs and group nets to the new routes; verify
  theme canvas and content colour still correct after adding seven screens.
- Acceptance: every Overview card either navigates to its source module or is explicitly informational;
  no duplicate charts; dark/light/AMOLED canvas remains correct on all 12 screens.
- Verification: route tests; lint. Human smoke across all five themes.
- Dependencies: 2, 4, 6, 8, 8b, 10, 12, 14.
- Files: `ui/feature/overview/OverviewScreen.kt`, `ui/navigation/Routes.kt`, tests.
- Scope: S. UI skills: impeccable craft-floor, unslop-ui, apple-design.

**Task 16: Slice-2 gate**
- Description: final automated gate plus human APK smoke; record evidence in tracker.
- Acceptance: all unit tests pass; lint 0 errors; no new secrets/dependencies unapproved; human-built
  APK smoke of all 12 modules; screenshots compared with Stitch references and `DESIGN.md`.
- Verification: `:app:testDebugUnitTest`, `:app:lintDebug`, human smoke checklist, tracker log.
- Dependencies: all tasks.
- Files: `project planning/PROGRESS_TRACKER.md`, decision log.
- Scope: S. No APK built by an agent.

## Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Menu sheet crowds the bottom bar | High | Task 0a sixth Menu item; sheet with seven tiles; human confirms before module UI. |
| Chart performance on low-RAM PC | High | Canvas-only, no dependency; reuse one primitive; accessible table toggle. |
| Hosted-web signer unavailable until Vercel deploy | High | Contacts photo / Bills image tasks depend on the signer URL; no secret in app; fail clearly if unreachable. |
| Duplicated balance/date/filter logic | High | Call `BalanceEngine` and pure filter helpers; extend golden vectors only via generator. |
| RLS gaps on new tables | High | Reuse `SupabaseProvider` session; verify two-user isolation on every new table. |
| Theme regressions (white canvas / unreadable titles) | High | Gate every UI task on dark/light/AMOLED screenshots; `GlassAppScaffold` paints background. |
| Task 8b scope (wizard + exporter) | Medium | Split into two increments, each tested and committed separately. |
| Large task sizes | Medium | Split further if a task exceeds ~5 files and re-checkpoint. |

## Decisions log — all 14 resolved by the user on 2026-11-28

1. **Navigation shape** → sixth bottom-bar Menu item opening a modal sheet of seven tabs.
2. **Module order** → Personal planning → Insight → Ledger family.
3. **Ledger reports** → unified Reports only; do not port the dedicated page.
4. **Goal transaction metadata** → `metadata.goalAllocations` canonical; read side matches write side.
5. **Android display currency** → explicit "Unconverted" from stored snapshots.
6. **Notification preferences** → keep Android client-side DataStore toggles.
7. **Chart library** → Compose Canvas only; no new dependency.
8. **Import / ZIP export** → include both in slice 2 (Task 8b, split into two increments).
9. **Signed upload bridge** → call the deployed web `/api/attachments/sign` over HTTPS; no secret in app.
10. **Delete semantics** → standardise soft delete + `activity` audit for all modules.
11. **Date-preset set** → unified Reports' five presets everywhere.
12. **Analytics month/year semantics** → web parity (six-month trend; buckets from anchor month).
13. **Recurring budgets** → badge-only; no processor.
14. **Goal status lifecycle** → derived parity from amounts + `goal_logs`; never write `achieved`.
15. **Contacts soft delete (implementation of #10, 2026-11-29)** → the canonical `contacts` table has no
    `deleted_at` column and schema changes require separate approval, so Android writes a `contact_deleted`
    `activity` row carrying `reason`, `deleted_at` and `linked_entries`, then excludes that id from reads.
    The row stays in the database; no hard delete and no migration. `ledger_bills` has the same gap, so bills use a
    `bill_deleted` tombstone with the attachment row retained. Revisit only if a migration is approved.

No product decisions remain open. Only final approval of this updated plan is pending.

## Parallelisation

- Safe in parallel after Task 0: module repositories with distinct file ownership (e.g. Budget+Goals in
  one agent, Ledger+Contacts+Bills in another), and tests for already-implemented modules.
- Must be sequential: Task 0 decisions, shared `Routes`/`AppNavHost`, `OverviewScreen`, golden-vector
  generator and any schema/RLS change.
- Two agents must never edit the same file; assign ownership before launching.

## Verification checklist before implementation

- [ ] Human approved this updated plan; all 14 decisions are recorded in the decisions log.
- [ ] Every task has acceptance criteria, verification, dependencies and file list.
- [ ] No task exceeds ~5 files except Task 8b, which is explicitly split into two increments;
      checkpoints exist after every major phase.
- [ ] All UI tasks list the skills to load and the checks they must satisfy.
- [ ] No APK build, schema change, or new dependency is implied without explicit approval.
