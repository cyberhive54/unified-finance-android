package com.ezfinance.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Generated from `DESIGN.md` §2.1–§2.6 by tools/generate_colors.py.
 * Do not edit by hand: regenerate after changing the locked oklch palettes.
 */
enum class Palette { FOREST, FROST, LAVA, SPACE, CYBER, AURORA }

@Immutable
data class EZColors(
    val bg: Color,
    val surface: Color,
    val glass: Color,
    val text: Color,
    val textMuted: Color,
    val border: Color,
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val success: Color,
    val warning: Color,
    val destructive: Color,
    val chartSecondary: Color? = null,
    /** Contrast pair for solid accent fills; mirrors web --accent-foreground. */
    val onAccent: Color,
)

object PaletteTokens {
    val forestLight = EZColors(
        bg = Color(0xFFF5F9F7),
        surface = Color(0xFFFFFFFF),
        glass = Color(0x99FFFFFF),
        text = Color(0xFF19251F),
        textMuted = Color(0xFF616C67),
        border = Color(0xFFD2DAD6),
        accent = Color(0xFF007E4B),
        accentStrong = Color(0xFF006A38),
        accentSoft = Color(0xFFD6F4E1),
        success = Color(0xFF399D57),
        warning = Color(0xFFE1A035),
        destructive = Color(0xFFD73337),
        onAccent = Color(0xFFFFFFFF),
    )
    val forestDark = EZColors(
        bg = Color(0xFF0D1310),
        surface = Color(0xFF161F1B),
        glass = Color(0x8C1B2420),
        text = Color(0xFFE9F1ED),
        textMuted = Color(0xFF9CA8A2),
        border = Color(0xFF2F3B35),
        accent = Color(0xFF51BD85),
        accentStrong = Color(0xFF6CD79D),
        accentSoft = Color(0xFF193124),
        success = Color(0xFF5BBD74),
        warning = Color(0xFFF6B84D),
        destructive = Color(0xFFF75D59),
        onAccent = Color(0xFF0D1310),
    )
    val forestAmoled = EZColors(
        bg = Color(0xFF000000),
        surface = Color(0xFF020403),
        glass = Color(0x59020504),
        text = Color(0xFFEFF7F3),
        textMuted = Color(0xFFA9B4AF),
        border = Color(0xFF111815),
        accent = Color(0xFF5BD295),
        accentStrong = Color(0xFF74E9AA),
        accentSoft = Color(0xFF021409),
        success = Color(0xFF6CCD83),
        warning = Color(0xFFFFC55C),
        destructive = Color(0xFFFF6E68),
        onAccent = Color(0xFF000000),
    )

    val frostLight = EZColors(
        bg = Color(0xFFF5F9FB),
        surface = Color(0xFFFFFFFF),
        glass = Color(0x99FFFFFF),
        text = Color(0xFF182428),
        textMuted = Color(0xFF646E72),
        border = Color(0xFFD1D9DC),
        accent = Color(0xFF007FAA),
        accentStrong = Color(0xFF006B96),
        accentSoft = Color(0xFFD3F1FD),
        success = Color(0xFF3FA66B),
        warning = Color(0xFFE3AD4B),
        destructive = Color(0xFFD73337),
        onAccent = Color(0xFFFFFFFF),
    )
    val frostDark = EZColors(
        bg = Color(0xFF091114),
        surface = Color(0xFF111C21),
        glass = Color(0x8C152126),
        text = Color(0xFFEBF3F7),
        textMuted = Color(0xFF9EAAAF),
        border = Color(0xFF29383E),
        accent = Color(0xFF45BDE7),
        accentStrong = Color(0xFF63D8FF),
        accentSoft = Color(0xFF102D38),
        success = Color(0xFF5AC485),
        warning = Color(0xFFF5BD56),
        destructive = Color(0xFFFB605C),
        onAccent = Color(0xFF091114),
    )
    val frostAmoled = EZColors(
        bg = Color(0xFF000000),
        surface = Color(0xFF010405),
        glass = Color(0x59020507),
        text = Color(0xFFF0F8FC),
        textMuted = Color(0xFFAAB7BC),
        border = Color(0xFF0E161A),
        accent = Color(0xFF60D4FE),
        accentStrong = Color(0xFF71E5FF),
        accentSoft = Color(0xFF00111A),
        success = Color(0xFF6BD494),
        warning = Color(0xFFFFCA64),
        destructive = Color(0xFFFF716B),
        onAccent = Color(0xFF000000),
    )

    val lavaLight = EZColors(
        bg = Color(0xFFF6F9FB),
        surface = Color(0xFFFFFFFF),
        glass = Color(0x99FFFFFF),
        text = Color(0xFF2A221E),
        textMuted = Color(0xFF766C68),
        border = Color(0xFFDED8D3),
        accent = Color(0xFFDD5400),
        accentStrong = Color(0xFFCA3200),
        accentSoft = Color(0xFFFFE7D2),
        success = Color(0xFF5BAE5F),
        warning = Color(0xFFF3BA25),
        destructive = Color(0xFFDF202E),
        onAccent = Color(0xFFFFFFFF),
    )
    val lavaDark = EZColors(
        bg = Color(0xFF150E0A),
        surface = Color(0xFF231915),
        glass = Color(0x8C291E19),
        text = Color(0xFFF8F0EA),
        textMuted = Color(0xFFB4A8A0),
        border = Color(0xFF42332C),
        accent = Color(0xFFFF8F52),
        accentStrong = Color(0xFFFFAB6B),
        accentSoft = Color(0xFF422518),
        success = Color(0xFF6EC272),
        warning = Color(0xFFFEC84B),
        destructive = Color(0xFFFF5860),
        onAccent = Color(0xFF150E0A),
    )
    val lavaAmoled = EZColors(
        bg = Color(0xFF000000),
        surface = Color(0xFF060302),
        glass = Color(0x59070402),
        text = Color(0xFFFDF5EF),
        textMuted = Color(0xFFC1B5AD),
        border = Color(0xFF1C1411),
        accent = Color(0xFFFFA366),
        accentStrong = Color(0xFFFFB878),
        accentSoft = Color(0xFF200901),
        success = Color(0xFF7DD281),
        warning = Color(0xFFFFD256),
        destructive = Color(0xFFFF6A6F),
        onAccent = Color(0xFF000000),
    )

    val spaceLight = EZColors(
        bg = Color(0xFFF7F8FB),
        surface = Color(0xFFFFFFFF),
        glass = Color(0x99FFFFFF),
        text = Color(0xFF1D222B),
        textMuted = Color(0xFF676C75),
        border = Color(0xFFD4D7E0),
        accent = Color(0xFF0E84B7),
        accentStrong = Color(0xFF006FA3),
        accentSoft = Color(0xFFD9EEFF),
        success = Color(0xFF35AA76),
        warning = Color(0xFFE4B24D),
        destructive = Color(0xFFD72D34),
        chartSecondary = Color(0xFFBE64D2),
        onAccent = Color(0xFF1D222B),
    )
    val spaceDark = EZColors(
        bg = Color(0xFF090D16),
        surface = Color(0xFF131823),
        glass = Color(0x8C171D29),
        text = Color(0xFFECF1F7),
        textMuted = Color(0xFFA0A8B3),
        border = Color(0xFF2D3443),
        accent = Color(0xFF65CDF3),
        accentStrong = Color(0xFF79E0FF),
        accentSoft = Color(0xFF17273C),
        success = Color(0xFF51C890),
        warning = Color(0xFFF6C159),
        destructive = Color(0xFFFD5E5A),
        chartSecondary = Color(0xFFD87EED),
        onAccent = Color(0xFF090D16),
    )
    val spaceAmoled = EZColors(
        bg = Color(0xFF000000),
        surface = Color(0xFF020306),
        glass = Color(0x59020408),
        text = Color(0xFFF1F6FC),
        textMuted = Color(0xFFADB5C0),
        border = Color(0xFF10141B),
        accent = Color(0xFF79E0FF),
        accentStrong = Color(0xFF87EEFF),
        accentSoft = Color(0xFF020C1D),
        success = Color(0xFF63D89F),
        warning = Color(0xFFFFCE67),
        destructive = Color(0xFFFF6F69),
        chartSecondary = Color(0xFFE98DFE),
        onAccent = Color(0xFF000000),
    )

    val cyberLight = EZColors(
        bg = Color(0xFFF6F9FB),
        surface = Color(0xFFFFFFFF),
        glass = Color(0x94FFFFFF),
        text = Color(0xFF1D2229),
        textMuted = Color(0xFF646970),
        border = Color(0xFFD3D8DE),
        accent = Color(0xFF6B9800),
        accentStrong = Color(0xFF568300),
        accentSoft = Color(0xFFE8F7D2),
        success = Color(0xFF5EB749),
        warning = Color(0xFFF9BD01),
        destructive = Color(0xFFDF202E),
        chartSecondary = Color(0xFFD33ABB),
        onAccent = Color(0xFF1D2229),
    )
    val cyberDark = EZColors(
        bg = Color(0xFF070B11),
        surface = Color(0xFF111820),
        glass = Color(0x8C151C26),
        text = Color(0xFFEEF2F7),
        textMuted = Color(0xFFA2A8B1),
        border = Color(0xFF2B343E),
        accent = Color(0xFFB0E800),
        accentStrong = Color(0xFFB8FA49),
        accentSoft = Color(0xFF232D0C),
        success = Color(0xFF79D963),
        warning = Color(0xFFFFCB3F),
        destructive = Color(0xFFFF5866),
        chartSecondary = Color(0xFFF65EDC),
        onAccent = Color(0xFF070B11),
    )
    val cyberAmoled = EZColors(
        bg = Color(0xFF000000),
        surface = Color(0xFF010205),
        glass = Color(0x59020306),
        text = Color(0xFFF3F7FC),
        textMuted = Color(0xFFAEB5BD),
        border = Color(0xFF0F1319),
        accent = Color(0xFFBDF520),
        accentStrong = Color(0xFFC2FF56),
        accentSoft = Color(0xFF081000),
        success = Color(0xFF89EA74),
        warning = Color(0xFFFFD54C),
        destructive = Color(0xFFFF6975),
        chartSecondary = Color(0xFFFF6FED),
        onAccent = Color(0xFF000000),
    )

    val auroraLight = EZColors(
        bg = Color(0xFFF5F9F9),
        surface = Color(0xFFFFFFFF),
        glass = Color(0x99FFFFFF),
        text = Color(0xFF192424),
        textMuted = Color(0xFF636D6D),
        border = Color(0xFFD0DADA),
        accent = Color(0xFF009476),
        accentStrong = Color(0xFF007F61),
        accentSoft = Color(0xFFD1F5EA),
        success = Color(0xFF43B474),
        warning = Color(0xFFEDB345),
        destructive = Color(0xFFDB2B33),
        chartSecondary = Color(0xFFE65FB3),
        onAccent = Color(0xFF192424),
    )
    val auroraDark = EZColors(
        bg = Color(0xFF060F10),
        surface = Color(0xFF0D1B1C),
        glass = Color(0x8C102021),
        text = Color(0xFFE9F2F3),
        textMuted = Color(0xFF9BA9AA),
        border = Color(0xFF253839),
        accent = Color(0xFF34DBB9),
        accentStrong = Color(0xFF51EFCC),
        accentSoft = Color(0xFF092F26),
        success = Color(0xFF5FCE8C),
        warning = Color(0xFFFDC357),
        destructive = Color(0xFFFF5E63),
        chartSecondary = Color(0xFFFF78CC),
        onAccent = Color(0xFF060F10),
    )
    val auroraAmoled = EZColors(
        bg = Color(0xFF000000),
        surface = Color(0xFF010404),
        glass = Color(0x59010505),
        text = Color(0xFFEEF7F8),
        textMuted = Color(0xFFA8B6B7),
        border = Color(0xFF0C1616),
        accent = Color(0xFF4DEBC9),
        accentStrong = Color(0xFF62FCD9),
        accentSoft = Color(0xFF00120C),
        success = Color(0xFF71DF9C),
        warning = Color(0xFFFFD065),
        destructive = Color(0xFFFF6F72),
        chartSecondary = Color(0xFFFF89DD),
        onAccent = Color(0xFF000000),
    )

    fun get(palette: Palette, dark: Boolean, amoled: Boolean): EZColors = when (palette) {
        Palette.FOREST -> if (dark) (if (amoled) forestAmoled else forestDark) else forestLight
        Palette.FROST -> if (dark) (if (amoled) frostAmoled else frostDark) else frostLight
        Palette.LAVA -> if (dark) (if (amoled) lavaAmoled else lavaDark) else lavaLight
        Palette.SPACE -> if (dark) (if (amoled) spaceAmoled else spaceDark) else spaceLight
        Palette.CYBER -> if (dark) (if (amoled) cyberAmoled else cyberDark) else cyberLight
        Palette.AURORA -> if (dark) (if (amoled) auroraAmoled else auroraDark) else auroraLight
    }
}
