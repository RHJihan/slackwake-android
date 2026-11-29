// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Md. Rifat Hasan Jihan

package io.github.rhjihan.slackwake.ui.settings

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import io.github.rhjihan.slackwake.R
import io.github.rhjihan.slackwake.core.schedule.ScheduleStatus
import io.github.rhjihan.slackwake.core.settings.AppSettings
import io.github.rhjihan.slackwake.ui.theme.StatusColors
import kotlinx.coroutines.delay
import java.text.DateFormatSymbols
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// How schedule times read across the app: the schedule editor, the home screen and
// backup dates all format through here, so they agree on 12/24-hour, AM/PM casing and
// day names.

/** "9:00 AM" or "09:00", following the phone's 12/24-hour setting. */
internal fun formatMinute(
    context: Context,
    minuteOfDay: Int,
    locale: Locale,
): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else DateFormat.getBestDateTimePattern(locale, "hmm a")
    return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(DateTimeFormatter.ofPattern(pattern, locale)).withUpperCaseDayPeriod(locale)
}

/**
 * The locale's AM/PM marker in upper case ("9:00 am" → "9:00 AM", "a.m." → "A.M."), so
 * times read the same everywhere in the app. Apply to a formatted time only, never to text
 * with words (a month name could contain the marker). Caseless scripts are unchanged.
 */
internal fun String.withUpperCaseDayPeriod(locale: Locale): String {
    val markers =
        listOf(LocalTime.MIDNIGHT, LocalTime.NOON).map { DateTimeFormatter.ofPattern("a", locale).format(it) } +
            DateFormatSymbols.getInstance(locale).amPmStrings
    return markers.filter { it.isNotEmpty() }.distinct().fold(this) { text, m -> text.replace(m, m.uppercase(locale)) }
}

/** "9:00 AM" when [time] falls on [today], else "Mon 9:00 AM". */
internal fun formatDayTime(
    context: Context,
    time: LocalDateTime,
    today: LocalDate,
    locale: Locale,
): String {
    val clock = formatMinute(context, time.hour * 60 + time.minute, locale)
    return if (time.toLocalDate() == today) clock else "${time.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} $clock"
}

/**
 * "1 hr, 5 min" / "2 days, 3 hr" / "45 min": time until [start], rounded up to the minute
 * and cut to its two largest units, in the locale's standard short units (ICU).
 */
internal fun formatTimeUntil(
    now: ZonedDateTime,
    start: ZonedDateTime,
    locale: Locale,
): String {
    val minutes = ((Duration.between(now, start).toMillis() + 59_999) / 60_000).coerceAtLeast(1)
    val days = minutes / (24 * 60)
    val hours = minutes % (24 * 60) / 60
    val mins = minutes % 60
    val parts =
        when {
            days > 0 -> listOf(Measure(days, MeasureUnit.DAY), Measure(hours, MeasureUnit.HOUR))
            hours > 0 -> listOf(Measure(hours, MeasureUnit.HOUR), Measure(mins, MeasureUnit.MINUTE))
            else -> listOf(Measure(mins, MeasureUnit.MINUTE))
        }.filterIndexed { i, m -> i == 0 || m.number.toLong() != 0L }
    return MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT).formatMeasures(*parts.toTypedArray())
}

/** Wall-clock time that updates at every minute boundary while on screen. */
@Composable
internal fun rememberMinuteClock(): ZonedDateTime {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(Duration.between(now, now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)).toMillis().coerceAtLeast(1))
        }
    }
    return now
}

/**
 * Home screen line under the status card, from the schedule's [status]:
 * - outside: "Next scheduled start in 1 hr, 5 min · Mon 8:00 PM (9:00 AM New York)"
 * - inside: "Inside schedule hours until Tue 8:00 AM (Mon 9:00 PM New York)"
 *
 * Times are in the phone's zone; when the schedule keeps another zone, the same moment
 * there follows in parentheses, its day added only when it differs. The countdown follows
 * a live minute clock. Drawn like the schedule summary in Settings (icon + text), the clock
 * colored by [ScheduleStatus.color].
 *
 * With nothing to say (no schedule, monitoring disabled, or no change ahead) the line is
 * blank but keeps its height, sized for the longest text it could show in this language
 * and font size, so switching the schedule or crossing a window edge doesn't shift the
 * screen.
 */
@Composable
internal fun ScheduleStatusLine(
    s: AppSettings,
    status: ScheduleStatus?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ROOT
    val now = rememberMinuteClock()
    val zone = s.scheduleZone(now.zone)
    // Same rules = same clock (an alias of the phone's zone counts as the phone's).
    val ownZone = zone.rules != now.zone.rules
    val city = describeZone(zone.id, locale, now.toInstant()).city

    /** [time] in the phone's zone, plus the same moment in the schedule's zone if it differs. */
    @Composable
    fun line(
        time: ZonedDateTime,
        wait: String?,
        today: LocalDate = now.withZoneSameInstant(time.zone).toLocalDate(),
    ): String {
        val here = formatDayTime(context, time.toLocalDateTime(), today, locale)
        val there = formatDayTime(context, time.withZoneSameInstant(zone).toLocalDateTime(), time.toLocalDate(), locale)
        return when {
            wait != null && ownZone -> stringResource(R.string.schedule_next_start_in_zone, wait, here, there, city)
            wait != null -> stringResource(R.string.schedule_next_start_in, wait, here)
            ownZone -> stringResource(R.string.schedule_inside_until_zone, here, there, city)
            else -> stringResource(R.string.schedule_inside_until, here)
        }
    }

    // Longest case of either form: the widest short day name on both sides, 12 o'clock,
    // longest countdown. Laid out invisibly underneath to reserve the height.
    val widestDay = DayOfWeek.entries.maxBy { it.getDisplayName(TextStyle.SHORT, locale).length }
    val sample =
        now
            .toLocalDate()
            .with(TemporalAdjusters.next(widestDay))
            .atTime(LocalTime.NOON)
            .atZone(now.zone)
    val longestWait = listOf(now.plusDays(6).plusHours(23), now.plusHours(23).plusMinutes(59)).map { formatTimeUntil(now, it, locale) }.maxBy { it.length }
    val sampleToday = sample.toLocalDate().minusDays(1)
    val longest = listOf(line(sample, longestWait, sampleToday), line(sample, null, sampleToday))

    val text =
        when (status) {
            is ScheduleStatus.Outside -> status.nextStart?.let { line(it, formatTimeUntil(now, it, locale)) }
            is ScheduleStatus.Inside -> status.until?.let { line(it, null) }
            null -> null
        }

    Row(modifier.testTag("schedule_status"), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Schedule,
            contentDescription = null,
            tint = status?.color() ?: Color.Unspecified,
            modifier = Modifier.alpha(if (text != null) 1f else 0f),
        )
        Box(Modifier.padding(start = 8.dp)) {
            // Invisible and silent: only reserve the height.
            longest.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
            }
            if (text != null) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The status palette, so the clock reads like the status bell above it: green inside the
 * schedule (alerts can fire, as when Armed), amber outside it (on hold, as when Paused).
 */
internal fun ScheduleStatus.color(): Color =
    when (this) {
        is ScheduleStatus.Inside -> StatusColors.Armed
        is ScheduleStatus.Outside -> StatusColors.Paused
    }
