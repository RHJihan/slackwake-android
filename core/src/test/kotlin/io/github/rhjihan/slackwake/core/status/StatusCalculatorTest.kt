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

    @Test fun `ready while present`() {
        val s = StatusCalculator.compute(enabled = true, armed = false, allowListActive = true, problems = emptyList())
        assertEquals(MonitorState.READY, s.state)
        assertEquals(StatusDetail.READY, s.detail)
        assertNull(s.problem)
    }

    @Test fun `active text calls out an active allow-list`() {
        assertEquals(StatusDetail.ACTIVE_ALL, StatusCalculator.compute(true, true, false, emptyList()).detail)
        assertEquals(StatusDetail.ACTIVE_KEYWORDS_ONLY, StatusCalculator.compute(true, true, true, emptyList()).detail)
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

    @Test fun `a blocking problem makes it not ready, over schedule and presence`() {
        val outside = ScheduleStatus.Outside(null)
        for (problem in Problem.entries.filter { it.blocksAlerts }) {
            val s = StatusCalculator.compute(true, true, false, listOf(problem), schedule = outside)
            assertEquals(MonitorStatus(MonitorState.NOT_READY, StatusDetail.NOT_READY, problem, outside), s)
        }
    }

    @Test fun `a non-blocking problem is shown but keeps the state`() {
        for (problem in Problem.entries.filterNot { it.blocksAlerts }) {
            assertEquals(MonitorState.READY, StatusCalculator.compute(true, false, false, listOf(problem)).state)
            assertEquals(MonitorState.ACTIVE, StatusCalculator.compute(true, true, false, listOf(problem)).state)
        }
    }

    @Test fun `only missing or disconnected notification access blocks alerts`() {
        assertEquals(
            setOf(Problem.LISTENER_ACCESS_MISSING, Problem.LISTENER_DISCONNECTED),
            Problem.entries.filter { it.blocksAlerts }.toSet(),
        )
    }

    @Test fun `duration parts`() {
        assertEquals(DurationParts(6, 15), DurationParts.of(375))
        assertEquals(DurationParts(0, 45), DurationParts.of(45))
        assertFalse(DurationParts.showFriendly(60))
        assertTrue(DurationParts.showFriendly(61))
    }

    @Test fun `outside the schedule is its own state`() {
        val outside = ScheduleStatus.Outside(null)
        val s = StatusCalculator.compute(enabled = true, armed = false, allowListActive = false, problems = emptyList(), schedule = outside)
        assertEquals(MonitorStatus(MonitorState.SCHEDULED, StatusDetail.OFF_SCHEDULE, null, outside), s)
        val off = StatusCalculator.compute(enabled = false, armed = false, allowListActive = false, problems = emptyList(), schedule = outside)
        assertEquals("disabled wins over schedule", MonitorState.DISABLED, off.state)
    }

    @Test fun `schedule status is kept unless monitoring is disabled`() {
        val time = ZonedDateTime.of(2026, 11, 30, 9, 0, 0, 0, ZoneOffset.UTC)
        val outside = ScheduleStatus.Outside(time)
        assertEquals(outside, StatusCalculator.compute(true, false, false, emptyList(), schedule = outside).schedule)
        val inside = ScheduleStatus.Inside(time)
        val active = StatusCalculator.compute(true, true, false, emptyList(), schedule = inside)
        assertEquals(MonitorState.ACTIVE, active.state)
        assertEquals(inside, active.schedule)
        assertNull(StatusCalculator.compute(false, true, false, emptyList(), schedule = inside).schedule)
    }
}
