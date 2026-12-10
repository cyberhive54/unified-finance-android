# Hybrid Module Dock — design spec (discussion approved 2026-11-29)

> **SUPERSEDED 2026-12-11** by `~/.opencode/plan/android-dock-header-inbox-munim-plan.md`
> (discussion-locked): fixed 5-slot labelled dock (Dashboard · Finance · Ledger ·
> Splitee · Inbox, no morph/panel/Home-Back), floating header row + sticky selector
> bar, separate Munim pill, Inbox (SMS auto-capture). The BeatWave puck *material*
> recipe below is retained; the morph *behaviour* is not. This document is kept as
> history — do not implement from it.

Status: **implemented 2026-11-29** (automated gate passed; five-theme human smoke pending). This document records the approved concept for the Android navigation redesign. It supersedes the slice-2 Task 0a decision "sixth bottom-bar Menu item opens a modal sheet of seven tiles".

Implementation: `ui/navigation/DockState.kt` (pure graph + tap state machine), `ui/navigation/AppNavHost.kt` (`MorphingDock` + `ModulePanel`), `ui/feature/export/ExportScreen.kt` (Export ZIP utility route). Gate: 152 unit tests pass, `lintDebug` 0 errors.

## Glass system (approved 2026-11-30)

The user approved Kyant0/AndroidLiquidGlass as the **single glass foundation for the whole app**, not just the dock. The library was already present (`io.github.kyant0:backdrop`) and is upgraded to stable **2.0.1** (Apache-2.0). Alternatives were evaluated and rejected: KMPLiquidGlass is alpha and built on an older Compose/Kotlin stack; QmDeve and QWEA0 are View-system libraries with JitPack/NDK; BeatWave is GPL-3.0 and may be studied but not copied.

Phased rollout:
1. Floating `Capsule()` dock with a refracting `GlassPuck` (vibrancy/blur/lens with chromatic aberration, highlight, outer and inner shadow) and a subtle ambient ground so refraction is actually visible over our mostly flat pages. Reduced-motion/reduced-transparency fallbacks preserved. **Done.**
2. Shared glass component wrappers — `GlassCard`, `GlassButton`, `GlassPill`, `GlassSheet`, `GlassDialog`, `GlassField` (+ `GlassSummaryCard`, `GlassRow`) — built on one backdrop host and material presets. **In progress: `ui/common/GlassWrappers.kt` exists and compiles.**
3. Migrate every screen surface to the wrappers, module by module, with contrast checks and screenshots. **Pilot done: Settings and Budget.**

**Material policy (decided during phase 2, important for phase 3):** refraction costs a GPU shader per
surface, and every list screen is a `LazyColumn`. So chrome, sheets, dialogs and **one summary card per
page** refract; cards inside scrolling lists, fields and buttons are **solid `surface` with a rim**, which
reads as material at zero per-row cost and keeps text at full contrast. The web app uses the same split.

**Cost note:** lint and unit tests need a smaller Gradle heap on this machine. `gradle.properties` is
capped at 512 MB; lint additionally needed `-Xmx640m` via `ORG_GRADLE_PROJECT_org_gradle_jvmargs` and
`--no-daemon` to avoid a JVM crash when free RAM dipped below ~1.4 GB.

No new dependency family is introduced; only the existing Kyant artifact version changes. No APK is built by an agent — the user authorises each build.

## Vision

The bottom dock is a floating, theme-aware liquid-glass bar with five slots:
**Dashboard · Finance · Ledger · Splitee · Settings**.

The first four are *module hubs*. Selecting a hub stretches it into a spring-loaded capsule; tapping the capsule opens an attached card that grows upward from it and lists the pages belonging to that module. When a page inside the module is open, the capsule becomes a compact toolbar with **Home** and **Back** plus the current page name. Settings is a plain fifth slot with no stretch and no panel.

The old seven-tile Menu sheet is removed; every module page is reachable through its hub panel.

## Approved decisions

1. **Hub page ownership**
   - Dashboard: Overview, Analytics, Reports
   - Finance: Transactions, Accounts, Budget, Goals, Import CSV, Export ZIP
   - Ledger: Ledger, Contacts, Bills, Import CSV
   - Splitee: Groups (and its future sub-tabs)
   - Settings: no panel, direct route
2. **Panel form** — anchored card above the stretched capsule, aligned to it, ~60–70 % width, max ~55 % viewport height, scrollable list of page names with a current-page dot. Drag down or tap the capsule to close.
3. **Trigger** — first tap selects + stretches; second tap on the capsule toggles the panel. Switching hubs while a panel is open morphs the panel content in place.
4. **Home / Back** — module-scoped. Home clears to that module's root page; Back pops one page inside the module. System Back: panel → pop page → module root → app exit.
5. **Old Menu** — removed entirely; no fallback slot.
6. **Utilities** — contextual: Finance gets Import + Export, Ledger gets Import, Reports keeps its Export action.
7. **Capsule copy while inside a page** — Home, Back and the current page name, e.g. `⌂ ‹ Budget`.

## Anatomy and states

```
COLLAPSED
   ╭──────────────────────╮
   │  D    F    L    S   ⚙ │
   ╰──────────────────────╯

SELECTED / STRETCHED
   ╭──────────────────────╮
   │ D ┌──────────────┐ S ⚙│
   │   │ FINANCE    ▴ │    │
   │   └──────────────┘    │
   ╰──────────────────────╯

PANEL OPEN (module home)
   ┌──────────────────────┐
   │ FINANCE          ✕   │
   │ ─ Transactions       │
   │ ─ Accounts           │
   │ ─ Budget         ●   │
   │ ─ Goals              │
   └──────────┬───────────┘
   ╭──────────▼───────────╮
   │ D ┌──────────────┐ S ⚙│
   │   │ FINANCE    ▾ │    │
   ╰──────────────────────╯

INSIDE A SUB-PAGE
   ┌──────────────────────┐
   │ FINANCE          ✕   │
   │ ─ Budget         ●   │
   └──────────┬───────────┘
   ╭──────────▼───────────╮
   │ D ┌──────────────┐ S ⚙│
   │   │ ⌂  ‹  Budget │    │
   ╰──────────────────────╯
```
Sketches use letters/symbols for readability; the real UI uses consistent drawn vector icons, never emoji.

## Motion and feel

- Stretch: 56 → 168 dp, spring damping `1.0`, response `0.35 s`, driven from the live presentation value so a second tap reverses without a jump.
- Neighbour icons compress and shift with the same spring; the selected capsule is the pill selector — no second indicator behind it.
- Panel grows from the capsule's top edge with shared geometry; content crossfades after ~40 % of travel.
- Drag-down is 1:1 with the finger; release hands off velocity to a spring. Dismissal returns to the same capsule origin.
- Switching hubs morphs panel content in place (slide/crossfade), never close-then-reopen.
- Haptics: tick on press, commit on stretch, soft tick on snap. No feedback on mere scroll.
- Reduced motion → 120 ms crossfade, no spring/slide. Reduced transparency → solid panel surface.
- One shared `rememberLayerBackdrop()` feeds dock and panel; never stack a light translucent surface on another glass layer.
- All capsule controls keep 48 dp touch targets; text uses the locked typography scale.

## Navigation model

- One NavHost, one back stack; hubs own sub-graphs, no second navigation system.
- Module roots: Dashboard = Overview, Finance = Transactions, Ledger = Ledger, Splitee = Groups.
- Home clears the module's sub-stack to its root; Back pops one page inside the module.
- System Back order: close panel → pop module page → module root → app exit.
- Tap-throughs from Overview (budget/goal progress, owed/owe KPIs, group nets) stretch the matching hub and open its panel with the target page selected.
- Import/Export remain utility routes opened from the hub panels; no global utility dock item.

## Accessibility and edge cases

- TalkBack reads the capsule as a button with an expand/collapse action; panel items are labelled by page name and announce the current page.
- Home/Back have explicit content descriptions and 48 dp targets.
- Panel scrolls independently; content behind the glass remains scrollable when the panel is closed.
- Small screens and large font scale: panel caps at 55 % height and scrolls; capsule copy truncates to the module name if needed.
- If a hub has only one implemented page (Splitee today), the panel still opens and shows that page with its current-page dot — no "coming later" copy.

## Planned implementation surface (after approval)

- `ui/navigation/Routes.kt` — replace `menuTabs` with `hubPages: Map<String, List<String>>`; keep `bottomTabs` reduced to the five new slots.
- `ui/navigation/AppNavHost.kt` — new `MorphingDock` + `ModulePanel`, remove `MoreModulesSheet` and `ModulePlaceholder`, wire `DockState`.
- `ui/navigation/DockState.kt` — pure state/hub helpers (hub for a route, module root, Home/Back resolution) with JVM tests.
- `ui/common/GlassSurface.kt` and `ui/theme/*` — reuse existing tokens; do not add a second blur source.
- Tests: hub mapping, page-to-hub resolution, Home/Back semantics, panel trigger state machine; lint.
- Human smoke: five themes, all four hubs, every panel page, Home/Back and system Back ordering, reduced motion.
