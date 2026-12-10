# DESIGN.md — Locked liquid-glass design system (Stage 0)

Status: the design system and reference shell are **locked** by
`project planning/unified-finance-plan.md` (§1 Design system, §2 Reference shell). This
document is the implementation reference. It records exact tokens, timings and geometry
so Stage 1 can build without re-deciding the look. Last updated: 2026-11-22.

Guiding reference: Apple's translucent "liquid glass" material language — surfaces that
read as real, layered material, motion that is continuous and interruptible, and type that
is tuned for legibility. Anti-slop guardrails from `unslop-ui` apply: no generic purple
gradient, no cream/serif default, no emoji icons, no excessive gradients or shadows. Every
palette below is a deliberate, named choice with a rationale — not a framework default.

---

## 1. Foundations

### 1.1 Translucent surfaces (liquid glass)
- Chrome (header, sidebar, tab bar, drawers, toasts) is a translucent layer using
  `backdrop-filter: blur() saturate()` over a semi-transparent background; content scrolls
  underneath. Nav and toolbars are never opaque strips that consume a fixed band.
- Material weight encodes hierarchy: heavier/darker glass for structural regions
  (sidebar), lighter glass for interactive elements (buttons, chips). Never stack a light
  translucent surface on another — legibility collapses.
- Larger surfaces read thicker: stronger blur + deeper shadow than small chips. Use a
  subtle shadow offset, never a colored glow (unprompted glow is a slop tell).
- Vibrancy: over glass, use higher-contrast, slightly heavier text with a small tracking
  bump. Color lives on the solid layer, not the blurred foreground.
- Resting surfaces are defined by a 1px border (a bright top edge catches light); use
  scroll-edge fades instead of hard dividers where floating chrome overlaps content.

### 1.2 Tailwind 4 CSS-first `@theme` with oklch
- All tokens are declared in CSS via `@theme` (no JS theme object, no Tailwind 3 config
  file). Colors use oklch for perceptually even ramps: `oklch(L C H)`.
- Define one semantic token set (`--accent`, `--accent-strong`, `--accent-soft`,
  `--bg`, `--surface`, `--glass`, `--text`, `--text-muted`, `--border`, `--success`,
  `--warning`, `--destructive` and their `-soft` variants) and remap it per theme via a
  `data-theme` / `data-mode` attribute on the root element.
- Do not leave Tailwind defaults (slate/zinc neutrals, default indigo primary, default
  `rounded-lg`, stock ring) anywhere in shipped components.

### 1.3 Motion (Motion / Framer Motion springs)
- Default spring: **damping 1.0** (critically damped, no overshoot), **response 0.3–0.4s**
  — graceful and non-distracting. No exaggerated bounce.
- Under-damped spring (damping ~0.8) only when the gesture carried momentum (flick,
  drag release, drawer/throw) and only a slight bounce.
- Animate from the **current on-screen (presentation) value**, never the target, so an
  in-flight animation can be grabbed and reversed without a jump. Carry velocity through
  re-targeting; decompose 2D motion into independent X/Y springs.
- Respond on pointer-down, not release: instant press highlight, spring settle after.
- Animate compositor-friendly properties (`transform`, `opacity`); add `will-change`
  only where motion is imminent.

### 1.4 Exact timing budget
| Interaction | Duration | Easing |
|---|---|---|
| Hover / micro-feedback | **120–160 ms** | natural ease-out |
| Tab switch / tab create / tab close | **180–250 ms** | spring, no bounce |
| Sidebar collapse / expand | **250–350 ms** | spring, no bounce |

These are the only approved durations for shell motion. No decorative fade-in-on-scroll,
parallax or `whileInView` boilerplate.

---

## 2. Themes, modes and palettes

**Modes:** light, dark, system (follows the OS and updates live). Theme choice and mode
are persisted in the user's `settings` row **and** in `localStorage` (local value gives
instant paint; DB value is authoritative after hydration). Header quick switcher plus
settings controls expose both.

**AMOLED** is a toggle **inside dark mode** (not a seventh mode): pure-black background
and reduced glass. It is available for all six themes.

**Adaptive glass:** glass is subtle in light mode (low blur, near-translucent white on a
light neutral field) and stronger in dark mode (higher blur, lower-opacity dark surface).
AMOLED reduces glass further (near-solid near-black, minimal blur) to avoid the washed-out
look of translucency on pure black.

All palettes below use **neutral cool/light-gray backgrounds in light mode** — never cream
or beige — and near-black or deep-tinted backgrounds in dark mode. Theme identity lives in
the accent, the glass tint and the chart secondary, which keeps text contrast high and
avoids the cream+serif+green default. All light-mode base backgrounds keep chroma ≤ 0.006.

Token legend: `bg` page base; `surface` solid card/panel; `glass` translucent chrome fill;
`text` primary text; `text-muted` secondary text; `border` resting hairline; `accent`
primary interactive; `accent-strong` hover/active; `accent-soft` selected/tint; then the
three semantic colors. Values are oklch(L C H [/ alpha]).

### 2.1 forest — "deep pine"
A calm, deep pine/teal-green for the default finance context: growth and steadiness
without the sage/cream "tasteful default" (surfaces stay cool-neutral, the green is a
blue-leaning pine, not emerald). Dark, matte, low-chroma neutral.

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| bg | `oklch(0.980 0.005 165)` | `oklch(0.180 0.012 165)` | `oklch(0 0 0)` |
| surface | `oklch(1 0 0)` | `oklch(0.230 0.015 165)` | `oklch(0.100 0.010 165)` |
| glass | `oklch(1 0 0 / 0.60)` | `oklch(0.250 0.016 165 / 0.55)` | `oklch(0.110 0.010 165 / 0.35)` |
| text | `oklch(0.250 0.020 165)` | `oklch(0.950 0.010 165)` | `oklch(0.970 0.010 165)` |
| text-muted | `oklch(0.520 0.015 165)` | `oklch(0.720 0.015 165)` | `oklch(0.760 0.015 165)` |
| border | `oklch(0.880 0.010 165)` | `oklch(0.340 0.020 165)` | `oklch(0.200 0.012 165)` |
| accent | `oklch(0.520 0.130 158)` | `oklch(0.720 0.130 158)` | `oklch(0.780 0.140 158)` |
| accent-strong | `oklch(0.450 0.130 158)` | `oklch(0.800 0.130 158)` | `oklch(0.850 0.140 158)` |
| accent-soft | `oklch(0.940 0.040 158)` | `oklch(0.290 0.040 158)` | `oklch(0.170 0.035 158)` |
| success | `oklch(0.620 0.140 150)` | `oklch(0.720 0.140 150)` | `oklch(0.770 0.140 150)` |
| warning | `oklch(0.750 0.140 75)` | `oklch(0.820 0.140 78)` | `oklch(0.860 0.140 78)` |
| destructive | `oklch(0.580 0.200 25)` | `oklch(0.680 0.190 25)` | `oklch(0.730 0.190 25)` |

### 2.2 frost — "cold clarity"
An icy azure on cool blue-gray neutrals. Chosen for precision and legibility in the
ledger and data-heavy tables: the coldest, most clinical theme. Distinct from forest by
hue family and by its higher contrast on numbers.

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| bg | `oklch(0.980 0.005 225)` | `oklch(0.170 0.014 225)` | `oklch(0 0 0)` |
| surface | `oklch(1 0 0)` | `oklch(0.220 0.018 225)` | `oklch(0.100 0.012 225)` |
| glass | `oklch(1 0 0 / 0.60)` | `oklch(0.240 0.020 225 / 0.55)` | `oklch(0.110 0.012 225 / 0.35)` |
| text | `oklch(0.250 0.018 225)` | `oklch(0.960 0.010 225)` | `oklch(0.975 0.010 225)` |
| text-muted | `oklch(0.530 0.014 225)` | `oklch(0.730 0.016 225)` | `oklch(0.770 0.016 225)` |
| border | `oklch(0.880 0.010 225)` | `oklch(0.330 0.022 225)` | `oklch(0.195 0.014 225)` |
| accent | `oklch(0.550 0.130 225)` | `oklch(0.750 0.120 225)` | `oklch(0.820 0.120 225)` |
| accent-strong | `oklch(0.480 0.135 225)` | `oklch(0.830 0.120 225)` | `oklch(0.870 0.120 225)` |
| accent-soft | `oklch(0.940 0.035 225)` | `oklch(0.280 0.040 225)` | `oklch(0.165 0.035 225)` |
| success | `oklch(0.650 0.130 155)` | `oklch(0.740 0.135 155)` | `oklch(0.790 0.135 155)` |
| warning | `oklch(0.780 0.130 80)` | `oklch(0.830 0.135 80)` | `oklch(0.870 0.135 80)` |
| destructive | `oklch(0.580 0.200 25)` | `oklch(0.690 0.190 25)` | `oklch(0.740 0.190 25)` |

### 2.3 lava — "ember"
A warm volcanic orange on neutral (not beige) light backgrounds and warm charcoal in
dark. Chosen for energy and high-stakes actions; the only warm-accent theme. The light
base stays neutral so it never reads as the cream default; warmth is confined to the
accent and glass tint.

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| bg | `oklch(0.980 0.004 250)` | `oklch(0.170 0.014 45)` | `oklch(0 0 0)` |
| surface | `oklch(1 0 0)` | `oklch(0.225 0.018 45)` | `oklch(0.100 0.012 45)` |
| glass | `oklch(1 0 0 / 0.60)` | `oklch(0.245 0.020 45 / 0.55)` | `oklch(0.110 0.012 45 / 0.35)` |
| text | `oklch(0.260 0.015 45)` | `oklch(0.960 0.012 60)` | `oklch(0.975 0.012 60)` |
| text-muted | `oklch(0.540 0.014 50)` | `oklch(0.740 0.018 55)` | `oklch(0.780 0.018 55)` |
| border | `oklch(0.885 0.010 60)` | `oklch(0.335 0.024 45)` | `oklch(0.200 0.014 45)` |
| accent | `oklch(0.620 0.190 45)` | `oklch(0.780 0.170 45)` | `oklch(0.840 0.170 45)` |
| accent-strong | `oklch(0.550 0.200 40)` | `oklch(0.850 0.160 48)` | `oklch(0.890 0.160 48)` |
| accent-soft | `oklch(0.950 0.045 55)` | `oklch(0.300 0.050 45)` | `oklch(0.175 0.045 45)` |
| success | `oklch(0.680 0.140 145)` | `oklch(0.740 0.140 145)` | `oklch(0.790 0.140 145)` |
| warning | `oklch(0.820 0.160 85)` | `oklch(0.860 0.150 85)` | `oklch(0.890 0.150 85)` |
| destructive | `oklch(0.580 0.220 25)` | `oklch(0.700 0.210 22)` | `oklch(0.750 0.210 22)` |

### 2.4 space — "midnight field"
A deep navy neutral with an ice-blue star accent; magenta appears only as a chart data
series, never as the primary. Deliberately avoids the Tailwind indigo/violet primary by
using a near-black navy field and a cool azure interactive color that reads as starlight.
The calmest dark theme for long sessions.

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| bg | `oklch(0.980 0.004 265)` | `oklch(0.160 0.020 265)` | `oklch(0 0 0)` |
| surface | `oklch(1 0 0)` | `oklch(0.210 0.024 265)` | `oklch(0.095 0.014 265)` |
| glass | `oklch(1 0 0 / 0.60)` | `oklch(0.230 0.026 265 / 0.55)` | `oklch(0.105 0.014 265 / 0.35)` |
| text | `oklch(0.250 0.020 265)` | `oklch(0.955 0.010 255)` | `oklch(0.970 0.010 255)` |
| text-muted | `oklch(0.530 0.016 265)` | `oklch(0.730 0.018 255)` | `oklch(0.770 0.018 255)` |
| border | `oklch(0.880 0.012 265)` | `oklch(0.325 0.028 265)` | `oklch(0.190 0.016 265)` |
| accent | `oklch(0.580 0.120 235)` | `oklch(0.800 0.110 225)` | `oklch(0.860 0.110 225)` |
| accent-strong | `oklch(0.510 0.125 235)` | `oklch(0.860 0.110 225)` | `oklch(0.900 0.110 225)` |
| accent-soft | `oklch(0.940 0.035 245)` | `oklch(0.270 0.045 255)` | `oklch(0.155 0.040 255)` |
| success | `oklch(0.660 0.130 160)` | `oklch(0.750 0.135 160)` | `oklch(0.800 0.135 160)` |
| warning | `oklch(0.790 0.130 82)` | `oklch(0.840 0.135 82)` | `oklch(0.880 0.135 82)` |
| destructive | `oklch(0.575 0.205 25)` | `oklch(0.690 0.195 25)` | `oklch(0.740 0.195 25)` |
| chart-secondary | `oklch(0.650 0.180 320)` | `oklch(0.730 0.180 320)` | `oklch(0.780 0.180 320)` |

### 2.5 cyber — "acid terminal"
An electric acid-lime primary with a magenta secondary on near-black graphite. A
genuinely selected cyberpunk theme, so saturated color is intentional — but it is used as
**solid accent fills with no neon glow** (an unrequested glow would be a slop tell).
Meaningfully distinct from forest (acid lime vs deep pine) and from space (warm-leaning
lime vs cool starlight).

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| bg | `oklch(0.980 0.004 250)` | `oklch(0.150 0.015 255)` | `oklch(0 0 0)` |
| surface | `oklch(1 0 0)` | `oklch(0.205 0.020 255)` | `oklch(0.090 0.012 255)` |
| glass | `oklch(1 0 0 / 0.58)` | `oklch(0.225 0.022 255 / 0.55)` | `oklch(0.100 0.012 255 / 0.35)` |
| text | `oklch(0.250 0.015 255)` | `oklch(0.960 0.008 255)` | `oklch(0.975 0.008 255)` |
| text-muted | `oklch(0.520 0.012 255)` | `oklch(0.730 0.014 255)` | `oklch(0.770 0.014 255)` |
| border | `oklch(0.880 0.010 255)` | `oklch(0.320 0.022 255)` | `oklch(0.185 0.014 255)` |
| accent | `oklch(0.620 0.200 125)` | `oklch(0.860 0.220 125)` | `oklch(0.900 0.220 125)` |
| accent-strong | `oklch(0.550 0.210 125)` | `oklch(0.910 0.210 128)` | `oklch(0.940 0.210 128)` |
| accent-soft | `oklch(0.955 0.050 125)` | `oklch(0.280 0.055 125)` | `oklch(0.160 0.050 125)` |
| success | `oklch(0.700 0.170 140)` | `oklch(0.800 0.180 140)` | `oklch(0.850 0.180 140)` |
| warning | `oklch(0.830 0.170 85)` | `oklch(0.870 0.160 85)` | `oklch(0.900 0.160 85)` |
| destructive | `oklch(0.580 0.220 25)` | `oklch(0.700 0.210 20)` | `oklch(0.750 0.210 20)` |
| chart-secondary | `oklch(0.620 0.230 335)` | `oklch(0.720 0.230 335)` | `oklch(0.770 0.230 335)` |

### 2.6 aurora — "northern lights"
A luminous teal with a rose/magenta secondary on cool neutrals. The brightest, most
vivid theme; one restrained analogous accent gradient is permitted here (the only
approved gradient surface in the system). Distinct from forest through higher chroma and
the rose secondary, and from cyber through a cooler, calmer hue pair.

| Token | Light | Dark | AMOLED |
|---|---|---|---|
| bg | `oklch(0.980 0.004 200)` | `oklch(0.160 0.015 200)` | `oklch(0 0 0)` |
| surface | `oklch(1 0 0)` | `oklch(0.210 0.020 200)` | `oklch(0.095 0.012 200)` |
| glass | `oklch(1 0 0 / 0.60)` | `oklch(0.230 0.022 200 / 0.55)` | `oklch(0.105 0.012 200 / 0.35)` |
| text | `oklch(0.250 0.015 200)` | `oklch(0.955 0.010 200)` | `oklch(0.970 0.010 200)` |
| text-muted | `oklch(0.525 0.012 200)` | `oklch(0.725 0.016 200)` | `oklch(0.765 0.016 200)` |
| border | `oklch(0.880 0.010 200)` | `oklch(0.325 0.024 200)` | `oklch(0.190 0.014 200)` |
| accent | `oklch(0.580 0.140 175)` | `oklch(0.800 0.140 175)` | `oklch(0.850 0.140 175)` |
| accent-strong | `oklch(0.510 0.145 175)` | `oklch(0.860 0.140 175)` | `oklch(0.900 0.140 175)` |
| accent-soft | `oklch(0.940 0.040 175)` | `oklch(0.275 0.045 175)` | `oklch(0.160 0.040 175)` |
| success | `oklch(0.690 0.140 155)` | `oklch(0.770 0.140 155)` | `oklch(0.820 0.140 155)` |
| warning | `oklch(0.800 0.140 80)` | `oklch(0.850 0.140 80)` | `oklch(0.890 0.140 80)` |
| destructive | `oklch(0.580 0.210 25)` | `oklch(0.700 0.200 22)` | `oklch(0.750 0.200 22)` |
| chart-secondary | `oklch(0.680 0.190 345)` | `oklch(0.760 0.190 345)` | `oklch(0.810 0.190 345)` |

### 2.7 Semantic color notes
- `success`, `warning`, `destructive` stay semantically green / amber / red across all six
  themes; lightness and chroma are tuned per mode so they remain legible on each surface.
- `chart-secondary` is defined only where it adds identity (space, cyber, aurora). Other
  themes derive chart series from `--accent` plus fixed chart tokens in §6.
- Status colors never rely on color alone (WCAG); pair with an icon and/or label.

---

## 3. Typography

- **Stack:** self-hosted **Instrument Sans Variable** via `@fontsource-variable/instrument-sans`,
  followed by `-apple-system, BlinkMacSystemFont, "SF Pro Text", "Segoe UI", Roboto,
  Helvetica, Arial, sans-serif`. This is a deliberate choice (Stage 7, 2026-11-26):
  SF Pro cannot be legally self-hosted on non-Apple platforms, and the previous system
  stack fell back to Segoe UI on Windows and read as generic. Instrument Sans is a
  neutral, professional grotesk with variable weight and optical sizing that renders
  consistently everywhere. Inter/Geist and the cream+serif defaults remain rejected.
- **Fixed rem scale** (rem units so the layout scales with the user's text-size setting):
  - `0.75rem` caption / 12px
  - `0.875rem` small / 14px
  - `1rem` body / 16px
  - `1.125rem` subhead / 18px
  - `1.25rem` title / 20px
  - `1.5rem` heading / 24px
  - `2rem` display / 32px
- **Size-specific tracking (never one value for all sizes):** display `-0.02em`,
  heading `-0.01em`, title `-0.005em`, body `0`, caption `+0.01em`. Leading tightens as
  size grows: display/heading `1.15`, body `1.5`, caption `1.4`.
- Build hierarchy from weight + size + leading together; emphasize with weight, not just
  size. Use `font-optical-sizing: auto` where the font supports it.

## 4. Radii

A small, intentional scale — nothing is universally pill-shaped:

| Element | Radius |
|---|---|
| Shell panels / content panel | **14px** |
| Cards | **12px** |
| Controls (buttons, inputs, tabs) | **8px** |
| Small elements (chips, badges) | **4px** |

The concave active tab is the one special geometry (§8) and is built from pseudo-elements
and `clip-path`, not a radius token.

## 5. Spacing, elevation and feedback

- **Spacing scale:** 4 / 8 / 12 / 16 / 24 px. Use these exclusively — no arbitrary
  `mt-[37px]` values or mixed padding rhythms.
- **Elevation = (adaptive) glass blur + subtle offset shadow.** Resting surfaces use a
  1px border; raised surfaces (drawers, toasts, open tabs) add the offset shadow. No
  colored glow, no heavy stacked shadows.
- **Press:** instant highlight on pointer-down, spring settle on release. Taps get ~10px
  hit padding and cancel-by-dragging-away.

## 6. Charts and data viz

- Recharts with a **theme-aware palette**: source series colors from the active theme's
  `--accent`, `--chart-secondary` (where defined), and a fixed, restrained sequence for
  additional series that never enters the violet/indigo band.
- Soft grid lines (low-opacity `--border`), no chart-junk gradients, rounded bar corners.
- Palette and axis/grid colors must change live when the user switches theme or mode, and
  follow the reduced-motion and AMOLED rules.

## 7. Toasts, states and density

- Toasts appear **top-right**, stacked, with glass material and a semantic icon; they
  auto-dismiss and are interruptible/dismissible.
- All modals use a **right-side drawer** primitive (materializes with blur + scale, not a
  plain fade). Native confirms are replaced by drawers/dialogs.
- Tables and cards are **full-width**. Empty states are illustrated; loading uses
  skeletons; errors use a retry `ErrorState`. Density toggle: comfortable (default) /
  compact.

## 8. Reference shell — implementation spec

The shell is the locked document-oriented frame from the supplied Notes UI reference
(ten key frames analysed in `unified-finance-plan.md`).

> **The dotted navy canvas is presentation-only. It is not an app surface and must never
> be rendered in the application.** It exists only in the reference frames to frame the
> mockup.

**Geometry and behavior**
- **Persistent app identity** pinned at header left: an icon bearing the active theme's
  accent. It is never closable.
- **Dynamic document tabs:** the open module pages plus pinned records. Each tab has its
  own X; `+` creates a new tab; the app identity has no X.
- **Integrated collapsible sidebar:** contextual navigation for the **active module** only.
- **Shared-element toggle morph:** the sidebar toggle is one element that morphs between
  the collapsed position (header left) and the expanded position (sidebar header right)
  with a spring. No layout jump — animate from the live position and **adapt the distance
  rather than hardcoding 192px**.
- **Active tab geometry:** concave lower corners built with **CSS pseudo-elements +
  `clip-path`**; the active tab and the content panel form one continuous surface, with a
  **14px panel radius** where they merge.
- **Overflow chevron:** appears **only** when tabs exceed the available width; keeps the
  active tab visible and never shrinks labels to unreadable widths.
- Motion follows §1.4: hover 120–160ms, tabs 180–250ms, sidebar 250–350ms, natural
  easing, no exaggerated bounce.

**Shell components to build (before porting module pages):**
`AppShell`, `AppIdentity`, `SidebarToggle`, `Sidebar`, `TabBar`, `DocumentTab`,
`TabOverflowControl`, `ContentPanel`.

**Responsive:** on mobile, a bottom module nav plus a page drawer replaces the desktop
sidebar/tab-bar arrangement; the same tokens, radius scale and motion budget apply.

## 9. Reduced motion and accessibility

- `prefers-reduced-motion: reduce`: replace slides/springs with short opacity
  **cross-fades** and static transitions; drop overshoot and parallax. Keep opacity/color
  changes that aid comprehension.
- `prefers-reduced-transparency: reduce`: raise glass background opacity, drop blur;
  AMOLED already satisfies this. `prefers-contrast: more`: near-solid backgrounds with a
  defined contrasting border.
- Ease light↔dark theme changes; no abrupt brightness jumps. Avoid full-viewport moving
  backgrounds and slow loops.
- Keyboard focus, visible focus ring tint with the theme accent, and status never conveyed
  by color alone.

## 10. Unslop compliance (explicit)

- No purple-to-blue/pink gradients, no gradient heading text, no violet/indigo primary.
  The only gradient permitted is one restrained analogous accent gradient in aurora.
- No cream/beige page background, no serif display face, no "tasteful default" combo.
  All light backgrounds are neutral/cool and type is the SF-style system stack.
- No emoji icons — use lucide-react SVG icons throughout.
- No neon glow, no stacked heavy shadows, no scale-up-on-every-hover, no
  fade-in-on-scroll, no centered-hero + three-card skeleton (this is an app shell, not a
  landing page).
- Six palettes are intentionally different in hue family, chroma and secondary color,
  each with a stated rationale, so they are not six shades of one default.
- The `unslop-ui` scanner (`devibe_scan.py --severity high`) must report zero findings on
  shipped source; mark genuinely deliberate flagged values with `unslop-ignore`.
