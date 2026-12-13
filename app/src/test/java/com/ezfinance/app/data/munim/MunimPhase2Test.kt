package com.ezfinance.app.data.munim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPhase2Test {

    @Test
    fun `stream assembler joins text deltas and fragmented tool calls`() {
        val assembler = MunimStreamAssembler()
        assembler.accept("""{"choices":[{"delta":{"content":"Hel"},"finish_reason":null}]}""")
        assembler.accept("""{"choices":[{"delta":{"content":"lo"},"finish_reason":null}]}""")
        assembler.accept(
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"account_balances","arguments":""}}]},"finish_reason":null}]}""",
        )
        assembler.accept(
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"{}"}}]},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":42,"completion_tokens":7,"total_tokens":49}}""",
        )
        val done = assembler.accept("[DONE]")
        assertTrue(!done)
        val reply = assembler.toReply()
        assertEquals("Hello", reply.message.content)
        assertEquals("tool_calls", reply.finishReason)
        assertEquals(1, reply.message.toolCalls.size)
        assertEquals("call_1", reply.message.toolCalls[0].id)
        assertEquals("account_balances", reply.message.toolCalls[0].name)
        assertEquals("{}", reply.message.toolCalls[0].argumentsJson)
        assertEquals(49, reply.usage?.resolvedTotal())
    }

    @Test
    fun `stream assembler handles reasoning only and usage only chunks`() {
        val assembler = MunimStreamAssembler()
        assembler.accept("""{"choices":[{"delta":{"reasoning_content":"thinking"},"finish_reason":null}]}""")
        assembler.accept("""{"choices":[],"usage":{"prompt_tokens":10,"completion_tokens":1}}""")
        val reply = assembler.toReply()
        assertEquals("", reply.message.content)
        assertEquals(11, reply.usage?.resolvedTotal())
        assertNull(reply.finishReason)
    }

    @Test
    fun `retry after parses plain seconds only`() {
        assertEquals(12, parseRetryAfterSeconds("12"))
        assertEquals(30, parseRetryAfterSeconds(" 30 "))
        assertNull(parseRetryAfterSeconds(null))
        assertNull(parseRetryAfterSeconds("abc"))
        assertNull(parseRetryAfterSeconds("Wed, 21 Oct 2015 07:28:00 GMT"))
        assertNull(parseRetryAfterSeconds("-5"))
    }

    @Test
    fun `probed vision overrides the preset guess for image turns`() {
        val deepseek = MunimProfile("a", "DEEPSEEK", "https://api.deepseek.com", "deepseek-flash")
        val openai = MunimProfile("b", "OPENAI", "https://api.openai.com/v1", "gpt-6-luna")
        // DeepSeek probed vision-capable, OpenAI probed NOT: only DeepSeek stays.
        assertEquals(
            listOf(deepseek),
            orderedProfiles(listOf(deepseek, openai), hasImages = true) { id ->
                if (id == "a") true else false
            },
        )
        // No probe data: preset heuristic unchanged.
        assertEquals(listOf(openai), orderedProfiles(listOf(deepseek, openai), hasImages = true))
        // Text turns ignore probes entirely.
        assertEquals(
            listOf(deepseek, openai),
            orderedProfiles(listOf(deepseek, openai), hasImages = false) { false },
        )
    }
}
