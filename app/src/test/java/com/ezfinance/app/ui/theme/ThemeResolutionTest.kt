package com.ezfinance.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeResolutionTest {

    @Test
    fun `system mode follows the OS while fixed modes do not`() {
        assertFalse(resolveDark(ThemeMode.LIGHT, systemInDarkTheme = true))
        assertTrue(resolveDark(ThemeMode.DARK, systemInDarkTheme = false))
        assertFalse(resolveDark(ThemeMode.SYSTEM, systemInDarkTheme = false))
        assertTrue(resolveDark(ThemeMode.SYSTEM, systemInDarkTheme = true))
    }

    @Test
    fun `amoled only applies in dark mode`() {
        val light = resolveTokens(Palette.FOREST, ThemeMode.LIGHT, false, amoled = true)
        assertEquals(Color(0xFFF5F9F7), light.bg)

        val dark = resolveTokens(Palette.FOREST, ThemeMode.DARK, false, amoled = false)
        val amoled = resolveTokens(Palette.FOREST, ThemeMode.DARK, false, amoled = true)
        assertEquals(Color(0xFF0D1310), dark.bg)
        assertEquals(Color.Black, amoled.bg)
        assertEquals(Color(0xFF51BD85), dark.accent)
    }

    @Test
    fun `forest light tokens are converted exactly from locked oklch`() {
        val t = PaletteTokens.forestLight
        assertEquals(Color(0xFFF5F9F7), t.bg)
        assertEquals(Color(0xFFFFFFFF), t.surface)
        assertEquals(Color(0x99FFFFFF), t.glass)
        assertEquals(Color(0xFF19251F), t.text)
        assertEquals(Color(0xFF007E4B), t.accent)
        assertEquals(Color.White, t.onAccent)
    }

    @Test
    fun `all six palettes generate three distinct token sets`() {
        Palette.entries.forEach { palette ->
            val light = PaletteTokens.get(palette, dark = false, amoled = false)
            val dark = PaletteTokens.get(palette, dark = true, amoled = false)
            val amoled = PaletteTokens.get(palette, dark = true, amoled = true)
            assertTrue("$palette accent must differ by mode", light.accent != dark.accent)
            assertTrue("$palette AMOLED must be pure black", dark.bg != amoled.bg)
        }
        val accents = Palette.entries.map { PaletteTokens.get(it, false, false).accent }.toSet()
        assertEquals("palettes must not share a light accent", 6, accents.size)
    }

    @Test
    fun `chart secondary exists only where the locked palettes define it`() {
        assertNull(PaletteTokens.forestLight.chartSecondary)
        assertNull(PaletteTokens.frostDark.chartSecondary)
        assertNotNull(PaletteTokens.spaceLight.chartSecondary)
        assertNotNull(PaletteTokens.cyberDark.chartSecondary)
        assertNotNull(PaletteTokens.auroraAmoled.chartSecondary)
    }

    @Test
    fun `accent foreground follows the locked per palette decision`() {
        assertEquals(Color.White, PaletteTokens.forestLight.onAccent)
        assertEquals(Color.White, PaletteTokens.frostLight.onAccent)
        assertEquals(Color.White, PaletteTokens.lavaLight.onAccent)
        assertEquals(PaletteTokens.spaceLight.text, PaletteTokens.spaceLight.onAccent)
        assertEquals(PaletteTokens.cyberLight.text, PaletteTokens.cyberLight.onAccent)
        assertEquals(PaletteTokens.auroraLight.text, PaletteTokens.auroraLight.onAccent)
        assertEquals(PaletteTokens.forestDark.bg, PaletteTokens.forestDark.onAccent)
    }

    @Test
    fun `persisted enum strings fall back safely`() {
        assertEquals(Palette.FOREST, parsePalette(null))
        assertEquals(Palette.FOREST, parsePalette("NOT_A_PALETTE"))
        assertEquals(Palette.AURORA, parsePalette("AURORA"))
        assertEquals(ThemeMode.SYSTEM, parseMode(null))
        assertEquals(ThemeMode.SYSTEM, parseMode("nonsense"))
        assertEquals(ThemeMode.DARK, parseMode("DARK"))
    }
}
