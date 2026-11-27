"""Generate ui/theme/Colors.kt from the locked DESIGN.md palettes.

Source of truth: DESIGN.md §2.1–§2.6 (oklch). Compose has no
oklch color type, so tokens are precomputed as ARGB hex at generation time.

Usage (from android/): python tools/generate_colors.py
"""
from __future__ import annotations

import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DESIGN = ROOT / "DESIGN.md"
OUT = Path(__file__).resolve().parents[1] / "app/src/main/java/com/ezfinance/app/ui/theme/Colors.kt"

TOKENS = [
    "bg", "surface", "glass", "text", "text-muted", "border", "accent",
    "accent-strong", "accent-soft", "success", "warning", "destructive",
]
OPTIONAL = ["chart-secondary"]
MODES = ["Light", "Dark", "Amoled"]
PALETTE_NAMES = ["forest", "frost", "lava", "space", "cyber", "aurora"]


def oklch_to_argb(value: str) -> str:
    m = re.fullmatch(r"oklch\(\s*([0-9.]+)\s+([0-9.]+)\s+([0-9.]+)\s*(?:/\s*([0-9.]+)\s*)?\)", value)
    if not m:
        raise ValueError(f"unsupported oklch token: {value!r}")
    l, c, h_deg = map(float, m.group(1, 2, 3))
    alpha = float(m.group(4)) if m.group(4) else 1.0
    h = math.radians(h_deg)
    a, b = c * math.cos(h), c * math.sin(h)
    l_ = l + 0.3963377774 * a + 0.2158037573 * b
    m_ = l - 0.1055613458 * a - 0.0638541728 * b
    s_ = l - 0.0894841775 * a - 1.2914855480 * b
    l3, m3, s3 = l_ ** 3, m_ ** 3, s_ ** 3
    linear = [
        4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3,
        -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3,
        -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3,
    ]
    channels = []
    for value_linear in linear:
        g = (12.92 * value_linear if value_linear <= 0.0031308
             else 1.055 * max(value_linear, 0.0) ** (1 / 2.4) - 0.055)
        channels.append(round(min(1.0, max(0.0, g)) * 255))
    argb = (round(min(1.0, max(0.0, alpha)) * 255) << 24)
    argb |= channels[0] << 16 | channels[1] << 8 | channels[2]
    return f"Color(0x{argb:08X})"


def parse() -> dict:
    text = DESIGN.read_text(encoding="utf-8")
    palettes: dict = {}
    current = None
    for raw in text.splitlines():
        heading = re.match(r"###\s+2\.\d+\s+(\w+)\s+—", raw)
        if heading:
            current = heading.group(1).lower()
            if current not in PALETTE_NAMES:
                raise ValueError(f"unknown palette {current!r}")
            palettes[current] = {"Light": {}, "Dark": {}, "Amoled": {}}
            continue
        if current is None or not raw.startswith("|"):
            continue
        cells = [c.strip() for c in raw.strip().strip("|").split("|")]
        if len(cells) != 4 or cells[0] not in TOKENS + OPTIONAL:
            continue
        for mode, cell in zip(MODES, cells[1:]):
            value = cell.strip("`")
            palettes[current][mode][cells[0]] = oklch_to_argb(value)
    for name in PALETTE_NAMES:
        for mode in MODES:
            missing = [t for t in TOKENS if t not in palettes[name][mode]]
            if missing:
                raise ValueError(f"{name}/{mode} missing tokens: {missing}")
    return palettes


def kotlin_field(token: str) -> str:
    parts = token.split("-")
    return parts[0] + "".join(p.title() for p in parts[1:])


def emit(palettes: dict) -> str:
    lines = [
        "package com.ezfinance.app.ui.theme",
        "",
        "import androidx.compose.runtime.Immutable",
        "import androidx.compose.ui.graphics.Color",
        "",
        "/**",
        " * Generated from `DESIGN.md` §2.1–§2.6 by tools/generate_colors.py.",
        " * Do not edit by hand: regenerate after changing the locked oklch palettes.",
        " */",
        "enum class Palette { FOREST, FROST, LAVA, SPACE, CYBER, AURORA }",
        "",
        "@Immutable",
        "data class EZColors(",
    ]
    for token in TOKENS:
        lines.append(f"    val {kotlin_field(token)}: Color,")
    lines.append("    val chartSecondary: Color? = null,")
    lines.append("    /** Contrast pair for solid accent fills; mirrors web --accent-foreground. */")
    lines.append("    val onAccent: Color,")
    lines.append(")")
    lines.append("")
    lines.append("object PaletteTokens {")
    for name in PALETTE_NAMES:
        for mode in MODES:
            lines.append(f"    val {name}{mode} = EZColors(")
            for token in TOKENS:
                lines.append(f"        {kotlin_field(token)} = {palettes[name][mode][token]},")
            if "chart-secondary" in palettes[name][mode]:
                lines.append(f"        chartSecondary = {palettes[name][mode]['chart-secondary']},")
            if mode == "Light":
                on_accent = "surface" if name in {"forest", "frost", "lava"} else "text"
            else:
                on_accent = "bg"
            lines.append(f"        onAccent = {palettes[name][mode][on_accent]},")
            lines.append("    )")
        lines.append("")
    lines.append("    fun get(palette: Palette, dark: Boolean, amoled: Boolean): EZColors = when (palette) {")
    for name in PALETTE_NAMES:
        enum_name = name.upper()
        lines.append(f"        Palette.{enum_name} -> if (dark) (if (amoled) {name}Amoled else {name}Dark) else {name}Light")
    lines.append("    }")
    lines.append("}")
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    data = parse()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(emit(data), encoding="utf-8")
    print(f"wrote {OUT.relative_to(ROOT)}: {len(data)} palettes x {len(MODES)} modes")
