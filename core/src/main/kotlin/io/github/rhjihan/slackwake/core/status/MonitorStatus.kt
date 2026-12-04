// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Md. Rifat Hasan Jihan

package io.github.rhjihan.slackwake.core.status

import io.github.rhjihan.slackwake.core.schedule.ScheduleStatus

/**
 * Tile subtitle / status-pill state, in the user's terms (Windows: Active / Idle /
 * Disabled). The app is normally seen while the phone is in use, so READY is the usual
 * state on screen; ACTIVE is the locked, unattended phone.
 */
enum class MonitorState {
    /** Away long enough: the next Slack ping raises the alert. */
    ACTIVE,

    /** On, but the user is using the phone: alerts start once they're away. */
    READY,

    /** On, but outside the monitoring schedule. */
    SCHEDULED,

    /** On, but a [Problem.blocksAlerts] problem means no ping can raise an alert. */
    NOT_READY,

    /** Monitoring switched off. */
    DISABLED,
}

/**
 * A prerequisite that stops alerts from working as intended, most severe first.
 * [blocksAlerts]: no Slack ping can raise an alert at all (rather than a weaker one).
 */
enum class Problem(
    val blocksAlerts: Boolean,
) {
    /** Notification listener access not granted: nothing can be detected. */
    LISTENER_ACCESS_MISSING(blocksAlerts = true),

    /** Access granted but the system has not (re)bound the listener yet. */
    LISTENER_DISCONNECTED(blocksAlerts = true),

    /** POST_NOTIFICATIONS denied (13+): only the sound will alert. */
    NOTIFICATIONS_BLOCKED(blocksAlerts = false),

    /** Alerts channel turned off/down by the user in system settings. */
    ALERT_CHANNEL_BLOCKED(blocksAlerts = false),

    /** Full-screen intent not allowed (14+): alerts fall back to a heads-up notification. */
    FULL_SCREEN_DENIED(blocksAlerts = false),
}

/** Which status sentence to show; mapped to string resources by the app. */
enum class StatusDetail {
    DISABLED,

    /** Port of "Idle: alerts paused while using the computer". */
    READY,

    /** Android-only: monitoring is on but the current time is outside the schedule. */
    OFF_SCHEDULE,

    /** Android-only: on, but a blocking problem (shown with it) stops every alert. */
    NOT_READY,

    /** Port of "Active: overlay armed for the next Slack ping". */
    ACTIVE_ALL,

    /** Port of "Active: overlay armed only for pings matching your keywords". */
    ACTIVE_KEYWORDS_ONLY,
}

data class MonitorStatus(
    val state: MonitorState,
    val detail: StatusDetail,
    /** Most severe outstanding problem, surfaced instead of / next to the detail. */
    val problem: Problem?,
    /** Where "Monitor on a schedule" stands; null when it is off or monitoring is disabled. */
    val schedule: ScheduleStatus? = null,
)

/** Port of MainViewModel.ComputeStatusText. */
object StatusCalculator {
    fun compute(
        enabled: Boolean,
        armed: Boolean,
        allowListActive: Boolean,
        problems: Collection<Problem>,
        schedule: ScheduleStatus? = null,
    ): MonitorStatus {
        // Disabled ignores the schedule, so none is reported.
        if (!enabled) return MonitorStatus(MonitorState.DISABLED, StatusDetail.DISABLED, null)
        val problem = Problem.entries.firstOrNull { it in problems }
        // Most actionable first: a blocking problem outranks the schedule and presence.
        return when {
            problem?.blocksAlerts == true -> MonitorStatus(MonitorState.NOT_READY, StatusDetail.NOT_READY, problem, schedule)
            schedule is ScheduleStatus.Outside -> MonitorStatus(MonitorState.SCHEDULED, StatusDetail.OFF_SCHEDULE, problem, schedule)
            !armed -> MonitorStatus(MonitorState.READY, StatusDetail.READY, problem, schedule)
            allowListActive -> MonitorStatus(MonitorState.ACTIVE, StatusDetail.ACTIVE_KEYWORDS_ONLY, problem, schedule)
            else -> MonitorStatus(MonitorState.ACTIVE, StatusDetail.ACTIVE_ALL, problem, schedule)
        }
    }
}

/** Minutes/seconds breakdown for the auto-stop caption (Windows FormatDuration). */
data class DurationParts(
    val minutes: Int,
    val seconds: Int,
) {
    companion object {
        fun of(totalSeconds: Int) = DurationParts(totalSeconds / 60, totalSeconds % 60)

        /** Only worth spelling out past a minute (ShowAlertMaxDurationFriendly). */
        fun showFriendly(totalSeconds: Int) = totalSeconds > 60
    }
}
