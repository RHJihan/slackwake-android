// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Md. Rifat Hasan Jihan

package io.github.rhjihan.slackwake.core.status

import io.github.rhjihan.slackwake.core.schedule.ScheduleStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class StatusCalculatorTest {
    @Test fun `disabled hides problems`() {
        val s = StatusCalculator.compute(enabled = false, armed = true, allowListActive = true, problems = Problem.entries)
        assertEquals(MonitorStatus(MonitorState.DISABLED, StatusDetail.DISABLED, null), s)
    }

    @Test fun `paused while present`() {
        val s = StatusCalculator.compute(enabled = true, armed = false, allowListActive = true, problems = emptyList())
        assertEquals(MonitorState.PAUSED, s.state)
        assertEquals(StatusDetail.PAUSED_PRESENT, s.detail)
        assertNull(s.problem)
    }

    @Test fun `armed text calls out an active allow-list`() {
        assertEquals(StatusDetail.ARMED_ALL, StatusCalculator.compute(true, true, false, emptyList()).detail)
        assertEquals(StatusDetail.ARMED_KEYWORDS_ONLY, StatusCalculator.compute(true, true, true, emptyList()).detail)
    }

    @Test fun `most severe problem wins regardless of input order`() {
        val s =
            StatusCalculator.compute(
                true,
                true,
                false,
                listOf(Problem.FULL_SCREEN_DENIED, Problem.LISTENER_ACCESS_MISSING),
            )
        assertEquals(Problem.LISTENER_ACCESS_MISSING, s.problem)
    }

    @Test fun `duration parts`() {
        assertEquals(DurationParts(6, 15), DurationParts.of(375))
        assertEquals(DurationParts(0, 45), DurationParts.of(45))
        assertFalse(DurationParts.showFriendly(60))
        assertTrue(DurationParts.showFriendly(61))
    }

    @Test fun `outside the schedule is paused with its own sentence`() {
        val outside = ScheduleStatus.Outside(null)
        val s = StatusCalculator.compute(enabled = true, armed = false, allowListActive = false, problems = emptyList(), schedule = outside)
        assertEquals(MonitorStatus(MonitorState.PAUSED, StatusDetail.PAUSED_OFF_SCHEDULE, null, outside), s)
        val off = StatusCalculator.compute(enabled = false, armed = false, allowListActive = false, problems = emptyList(), schedule = outside)
        assertEquals("disabled wins over schedule", MonitorState.DISABLED, off.state)
    }

    @Test fun `schedule status is kept unless monitoring is disabled`() {
        val time = ZonedDateTime.of(2026, 11, 30, 9, 0, 0, 0, ZoneOffset.UTC)
        val outside = ScheduleStatus.Outside(time)
        assertEquals(outside, StatusCalculator.compute(true, false, false, emptyList(), schedule = outside).schedule)
        val inside = ScheduleStatus.Inside(time)
        val armed = StatusCalculator.compute(true, true, false, emptyList(), schedule = inside)
        assertEquals(MonitorState.ARMED, armed.state)
        assertEquals(inside, armed.schedule)
        assertNull(StatusCalculator.compute(false, true, false, emptyList(), schedule = inside).schedule)
    }
}
