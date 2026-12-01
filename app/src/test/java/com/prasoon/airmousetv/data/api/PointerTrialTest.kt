package com.prasoon.airmousetv.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PointerTrialTest {

    private val sevenDays = (100L until 100L + POINTER_TRIAL_DAYS).toSet()

    @Test
    fun `a fresh install is in the trial with every day left`() {
        val state = PointerTrialState()
        assertEquals(PointerAccess.TRIAL, state.accessOn(today = 500))
        assertEquals(POINTER_TRIAL_DAYS, state.daysLeft)
        assertFalse(state.trialStarted)
    }

    @Test
    fun `days count only when the pointer is used, once per day`() {
        val state = PointerTrialState().afterUseOn(10).afterUseOn(10).afterUseOn(25)
        assertEquals(setOf(10L, 25L), state.usedDays)
        assertEquals(POINTER_TRIAL_DAYS - 2, state.daysLeft)
        assertTrue(state.trialStarted)
    }

    @Test
    fun `the trial locks on a new day once all days are used`() {
        val state = PointerTrialState(usedDays = sevenDays)
        assertEquals(PointerAccess.LOCKED, state.accessOn(today = 200))
        assertEquals(0, state.daysLeft)
    }

    @Test
    fun `the last trial day stays usable until it ends`() {
        val state = PointerTrialState(usedDays = sevenDays)
        assertEquals(PointerAccess.TRIAL, state.accessOn(today = sevenDays.max()))
    }

    @Test
    fun `setting the clock back to an earlier trial day doesn't reopen the trial`() {
        val state = PointerTrialState(usedDays = sevenDays)
        assertEquals(PointerAccess.LOCKED, state.accessOn(today = sevenDays.min()))
    }

    @Test
    fun `a locked day is not counted`() {
        val state = PointerTrialState(usedDays = sevenDays)
        assertSame(state, state.afterUseOn(200))
    }

    @Test
    fun `buying or an air mouse set up before 4_0 unlocks it, and no days are counted`() {
        assertEquals(PointerAccess.BOUGHT, PointerTrialState(bought = true, usedDays = sevenDays).accessOn(200))
        assertEquals(PointerAccess.KEPT_FREE, PointerTrialState(keptFree = true, usedDays = sevenDays).accessOn(200))
        val owner = PointerTrialState(bought = true)
        assertSame(owner, owner.afterUseOn(5))
    }

    @Test
    fun `the local day follows the time zone`() {
        // 2026-12-01 20:00 UTC is already 2 December in India (UTC+5:30)
        val millis = 1_796_155_200_000L
        val utcDay = localEpochDay(millis, 0)
        assertEquals(utcDay + 1, localEpochDay(millis, 5 * 3_600_000 + 30 * 60_000))
        assertEquals(utcDay, localEpochDay(millis, -5 * 3_600_000))
    }
}
