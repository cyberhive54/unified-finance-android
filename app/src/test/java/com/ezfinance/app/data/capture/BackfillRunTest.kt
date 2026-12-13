package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackfillRunTest {

    @Test
    fun `percent is zero before counting or scanning`() {
        assertEquals(0, BackfillRunState().percent)
        assertEquals(0f, BackfillRunState().fraction)
        assertEquals(0, BackfillRunState(status = "running", totalCount = 100).percent)
    }

    @Test
    fun `percent tracks scanned over total and clamps`() {
        val state = BackfillRunState(status = "running", totalCount = 4790, scannedCount = 1179)
        assertEquals(24, state.percent)
        assertEquals(0.24f, state.fraction, 0.001f)
        assertEquals(100, state.copy(scannedCount = 99999).percent)
    }

    @Test
    fun `done always reports 100 percent`() {
        assertEquals(100, BackfillRunState(status = "done", totalCount = 10, scannedCount = 9).percent)
        assertEquals(1f, BackfillRunState(status = "done").fraction)
    }

    @Test
    fun `resumable statuses need a frozen range`() {
        for (status in listOf("running", "paused", "interrupted", "failed")) {
            assertTrue(
                status,
                BackfillRunState(status = status, rangeEndMs = 1000).isResumable,
            )
        }
        assertFalse(BackfillRunState(status = "done", rangeEndMs = 1000).isResumable)
        assertFalse(BackfillRunState(status = "idle", rangeEndMs = 1000).isResumable)
        assertFalse(BackfillRunState(status = "paused", rangeEndMs = 0).isResumable)
    }

    @Test
    fun `fresh selection covers the whole window only`() {
        val (selection, args) = backfillSelection(
            rangeStartMs = 100,
            rangeEndMs = 200,
            cursorMs = 0,
            cursorSmsId = 0,
        )
        assertEquals("date >= ? AND date < ?", selection)
        assertEquals(listOf("100", "200"), args.toList())
    }

    @Test
    fun `resumed selection continues after the exact cursor row`() {
        val (selection, args) = backfillSelection(
            rangeStartMs = 100,
            rangeEndMs = 200,
            cursorMs = 150,
            cursorSmsId = 42,
        )
        assertEquals("(date >= ? AND date < ?) AND (date > ? OR (date = ? AND _id > ?))", selection)
        assertEquals(listOf("100", "200", "150", "150", "42"), args.toList())
    }

    @Test
    fun `state overload delegates to the same selection`() {
        val state = BackfillRunState(
            rangeStartMs = 100,
            rangeEndMs = 200,
            cursorMs = 150,
            cursorSmsId = 42,
        )
        val fromState = backfillSelection(state)
        val direct = backfillSelection(100, 200, 150, 42)
        assertEquals(direct.first, fromState.first)
        assertEquals(direct.second.toList(), fromState.second.toList())
    }
}
