// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Md. Rifat Hasan Jihan

package io.github.rhjihan.slackwake.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rhjihan.slackwake.core.schedule.ScheduleStatus
import io.github.rhjihan.slackwake.core.settings.AppSettings
import io.github.rhjihan.slackwake.ui.theme.StatusColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduleTextTest {
    @get:Rule val compose = createComposeRule()

    private val now = ZonedDateTime.of(2026, 11, 29, 12, 0, 0, 0, ZoneOffset.UTC)

    @Test fun `day period is upper case whatever the locale's casing`() {
        // en-GB and en-IN use lower-case "am"/"pm" in CLDR.
        for (locale in listOf(Locale.US, Locale.UK, Locale.forLanguageTag("en-IN"), Locale.forLanguageTag("en-AU"))) {
            val formatted = LocalTime.of(21, 5).format(DateTimeFormatter.ofPattern("h:mm a", locale))
            val upper = formatted.withUpperCaseDayPeriod(locale)
            assertEquals(locale.toString(), formatted.uppercase(locale), upper)
        }
    }

    @Test fun `24-hour times are left alone`() {
        assertEquals("21:05", "21:05".withUpperCaseDayPeriod(Locale.UK))
    }

    @Test fun `time until keeps the two largest units and rounds up to the minute`() {
        assertEquals("1 hr, 5 min", formatTimeUntil(now, now.plusMinutes(65), Locale.US))
        assertEquals("1 hr", formatTimeUntil(now, now.plusHours(1), Locale.US))
        assertEquals("45 min", formatTimeUntil(now, now.plusMinutes(44).plusSeconds(10), Locale.US))
        assertEquals("2 days, 3 hr", formatTimeUntil(now, now.plusDays(2).plusHours(3).plusMinutes(20), Locale.US))
        assertEquals("1 day", formatTimeUntil(now, now.plusDays(1).plusMinutes(30), Locale.US))
    }

    @Test fun `schedule line keeps one height blank, outside and inside, and is silent while blank`() {
        val settings = AppSettings(scheduleEnabled = true, scheduleTimeZone = "America/New_York")
        var status by mutableStateOf<ScheduleStatus?>(null)
        compose.setContent { MaterialTheme { Column(Modifier.width(360.dp)) { ScheduleStatusLine(settings, status) } } }
        // Blank: space reserved, but nothing for TalkBack to read.
        compose.onNodeWithText("schedule", substring = true, ignoreCase = true).assertDoesNotExist()
        val height = compose.onNodeWithTag("schedule_status").getUnclippedBoundsInRoot().height
        assertTrue(height > 0.dp)

        status = ScheduleStatus.Outside(ZonedDateTime.now().plusHours(1))
        compose.onNodeWithText("Next scheduled start in", substring = true).assertExists()
        compose.onNodeWithTag("schedule_status").assertHeightIsEqualTo(height)

        status = ScheduleStatus.Inside(ZonedDateTime.now().plusHours(1))
        compose.onNodeWithText("Inside schedule hours until", substring = true).assertExists()
        compose.onNodeWithTag("schedule_status").assertHeightIsEqualTo(height)
    }

    @Test fun `schedule line names the schedule's zone only when it is not the phone's`() {
        var settings by mutableStateOf(AppSettings(scheduleEnabled = true, scheduleTimeZone = ""))
        val until = ZonedDateTime.now().plusHours(1)
        compose.setContent { MaterialTheme { ScheduleStatusLine(settings, ScheduleStatus.Inside(until)) } }
        compose.onNodeWithText("Inside schedule hours until", substring = true).assertExists()
        compose.onNodeWithText("(", substring = true).assertDoesNotExist()
        settings = settings.copy(scheduleTimeZone = if (until.zone.rules == ZoneId.of("Asia/Tokyo").rules) "America/New_York" else "Asia/Tokyo")
        compose.onNodeWithText("(", substring = true).assertExists()
    }

    @Test fun `two clocks - both name the weekday when their dates differ, else only when not today`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dhaka = ZoneId.of("Asia/Dhaka")
        val newYork = ZoneId.of("America/New_York")
        val now = LocalDateTime.of(2026, 11, 23, 10, 0).atZone(dhaka) // Mon in Dhaka, Sun 23:00 in New York

        // Mon 20:00 Dhaka = Mon 09:00 New York: same date. Monday is today in Dhaka only.
        val same = formatDualTime(context, LocalDateTime.of(2026, 11, 23, 20, 0).atZone(dhaka), newYork, now, Locale.US)
        assertFalse(same.primary, same.primary.startsWith("Mon"))
        assertTrue(same.secondary, same.secondary.startsWith("Mon"))

        // Tue 05:00 Dhaka = Mon 18:00 New York: different dates, so both are named.
        val split = formatDualTime(context, LocalDateTime.of(2026, 11, 24, 5, 0).atZone(dhaka), newYork, now, Locale.US)
        assertTrue(split.primary, split.primary.startsWith("Tue"))
        assertTrue(split.secondary, split.secondary.startsWith("Mon"))

        // Settings summary case: "until Sun 11:00 PM (Mon 10:00 AM your time)", even though
        // 11:00 PM is today in New York and 10:00 AM is today on the phone.
        val evening = LocalDateTime.of(2026, 11, 22, 23, 0).atZone(newYork)
        val atNine = LocalDateTime.of(2026, 11, 23, 9, 0).atZone(dhaka)
        val summary = formatDualTime(context, evening, dhaka, atNine, Locale.US)
        assertTrue(summary.primary, summary.primary.startsWith("Sun"))
        assertTrue(summary.secondary, summary.secondary.startsWith("Mon"))

        // Same date, today on both clocks: no weekdays at all.
        val plain = formatDualTime(context, LocalDateTime.of(2026, 11, 23, 11, 0).atZone(dhaka), dhaka, now, Locale.US)
        assertFalse(plain.primary.startsWith("Mon") || plain.secondary.startsWith("Mon"))
    }

    @Test fun `clock uses the status colors - green inside, amber outside`() {
        assertEquals(StatusColors.Positive, ScheduleStatus.Inside(null).color())
        assertEquals(StatusColors.Caution, ScheduleStatus.Outside(null).color())
    }
}
