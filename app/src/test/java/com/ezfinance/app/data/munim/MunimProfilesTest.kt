package com.ezfinance.app.data.munim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimProfilesTest {

    @Test
    fun `twelve presets with verified base urls and current models`() {
        assertEquals(12, MunimPreset.entries.size)
        assertEquals("https://api.openai.com/v1", MunimPreset.OPENAI.baseUrl)
        assertEquals("gpt-6.2-sol", MunimPreset.OPENAI.defaultModel)
        assertEquals("https://api.anthropic.com/v1", MunimPreset.ANTHROPIC.baseUrl)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai", MunimPreset.GEMINI.baseUrl)
        assertEquals("https://openrouter.ai/api/v1", MunimPreset.OPENROUTER.baseUrl)
        assertEquals("https://api.deepseek.com", MunimPreset.DEEPSEEK.baseUrl)
        assertEquals("https://api.groq.com/openai/v1", MunimPreset.GROQ.baseUrl)
        assertTrue(MunimPreset.QWEN.baseEditable)
        assertTrue(MunimPreset.OPENROUTER.dynamicModels)
        assertTrue(MunimPreset.CUSTOM_OPENAI.custom)
        assertTrue(MunimPreset.CUSTOM_ANTHROPIC.custom)
        assertTrue(MunimPreset.OPENAI.vision)
        assertFalse(MunimPreset.GROQ.vision)
        assertFalse(MunimPreset.DEEPSEEK.vision)
    }

    @Test
    fun `preset lookup maps the legacy CUSTOM id and falls back to OpenAI`() {
        assertEquals(MunimPreset.CUSTOM_OPENAI, MunimPreset.byId("CUSTOM"))
        assertEquals(MunimPreset.ANTHROPIC, MunimPreset.byId("ANTHROPIC"))
        assertEquals(MunimPreset.OPENAI, MunimPreset.byId("NOPE"))
        assertEquals(MunimPreset.OPENAI, MunimPreset.byId(""))
    }

    @Test
    fun `profiles serialize and parse round trip`() {
        val profiles = listOf(
            MunimProfile(id = "p1", presetId = "OPENAI", baseUrl = "https://api.openai.com/v1", model = "gpt-6-luna"),
            MunimProfile(id = "p2", presetId = "GROQ", baseUrl = "https://api.groq.com/openai/v1", model = "llama-3.1-8b-instant"),
        )
        assertEquals(profiles, parseProfiles(serializeProfiles(profiles)))
        assertEquals("OpenAI · gpt-6-luna", profiles[0].label)
    }

    @Test
    fun `parseProfiles tolerates null blank and garbage`() {
        assertEquals(emptyList<MunimProfile>(), parseProfiles(null))
        assertEquals(emptyList<MunimProfile>(), parseProfiles(""))
        assertEquals(emptyList<MunimProfile>(), parseProfiles("not json"))
    }

    @Test
    fun `image turns order vision capable profiles first stably`() {
        val text1 = MunimProfile("a", "DEEPSEEK", "https://api.deepseek.com", "deepseek-flash")
        val vision1 = MunimProfile("b", "OPENAI", "https://api.openai.com/v1", "gpt-6-luna")
        val text2 = MunimProfile("c", "GROQ", "https://api.groq.com/openai/v1", "llama-3.1-8b-instant")
        val vision2 = MunimProfile("d", "GEMINI", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.8-flash")
        val profiles = listOf(text1, vision1, text2, vision2)
        assertEquals(profiles, orderedProfiles(profiles, hasImages = false))
        // P0 hardening: with images attached, text-only profiles are dropped
        // entirely (they would 400 on image_url content) when vision exists.
        assertEquals(listOf(vision1, vision2), orderedProfiles(profiles, hasImages = true))
    }

    @Test
    fun `fallback predicate covers auth rate limit server and network errors`() {
        assertTrue(isFallbackError(null))
        assertTrue(isFallbackError(401))
        assertTrue(isFallbackError(403))
        assertTrue(isFallbackError(404))
        assertTrue(isFallbackError(429))
        assertTrue(isFallbackError(500))
        assertTrue(isFallbackError(503))
        assertFalse(isFallbackError(400))
        assertFalse(isFallbackError(422))
    }

    @Test
    fun `format instructions steer each mode`() {
        assertTrue(formatInstructionFor(MunimFormatMode.AUTO).contains("Markdown table"))
        assertTrue(formatInstructionFor(MunimFormatMode.TABLES).contains("Markdown table"))
        assertTrue(formatInstructionFor(MunimFormatMode.JSON).contains("json"))
        assertTrue(formatInstructionFor(MunimFormatMode.CSV).contains("csv"))
        assertTrue(formatInstructionFor(MunimFormatMode.PLAIN).contains("plain sentences"))
    }

    @Test
    fun `composeUserMessage quotes docs and collects image urls`() {
        val payloads = listOf(
            MunimAttachmentPayload(name = "receipt.png", isImage = true, dataUrl = "data:image/jpeg;base64,AAA", text = null),
            MunimAttachmentPayload(name = "spends.csv", isImage = false, dataUrl = null, text = "merchant,amount\nSwiggy,640"),
            MunimAttachmentPayload(name = "bill.pdf", isImage = false, dataUrl = null, text = null),
        )
        val (text, urls) = composeUserMessage("add this", payloads)
        assertEquals(listOf("data:image/jpeg;base64,AAA"), urls)
        assertTrue(text.startsWith("add this"))
        assertTrue(text.contains("[Attached file: spends.csv]"))
        assertTrue(text.contains("Swiggy,640"))
        assertTrue(text.contains("[Attached file: bill.pdf]"))
    }

    @Test
    fun `usage sums across steps and resolves totals`() {
        assertEquals(null, addUsage(null, null))
        val first = addUsage(null, MunimUsage(inputTokens = 812, outputTokens = 64, totalTokens = 876))
        assertEquals(MunimUsage(812, 64, 876), first)
        val summed = addUsage(first, MunimUsage(inputTokens = 300, outputTokens = 42, totalTokens = null))
        assertEquals(1112, summed?.inputTokens)
        assertEquals(106, summed?.outputTokens)
        assertEquals(1218, summed?.resolvedTotal())
        val partial = addUsage(MunimUsage(null, 5, null), MunimUsage(10, null, null))
        assertEquals(MunimUsage(10, 5, 15), partial)
        assertEquals(15, partial?.resolvedTotal())
    }
}
