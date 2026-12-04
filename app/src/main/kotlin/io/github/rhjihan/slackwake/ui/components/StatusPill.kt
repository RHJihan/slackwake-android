// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Md. Rifat Hasan Jihan

package io.github.rhjihan.slackwake.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import io.github.rhjihan.slackwake.R
import io.github.rhjihan.slackwake.core.status.MonitorState
import io.github.rhjihan.slackwake.core.status.MonitorStatus
import io.github.rhjihan.slackwake.core.status.Problem
import io.github.rhjihan.slackwake.core.status.StatusDetail
import io.github.rhjihan.slackwake.ui.theme.StatusColors

fun MonitorState.label(): Int =
    when (this) {
        MonitorState.ACTIVE -> R.string.state_active
        MonitorState.READY -> R.string.state_ready
        MonitorState.SCHEDULED -> R.string.state_scheduled
        MonitorState.NOT_READY -> R.string.state_not_ready
        MonitorState.DISABLED -> R.string.state_disabled
    }

/** Solid bell only while alerts are live; outlined while on but waiting; slashed when off. */
fun MonitorState.icon(): Int =
    when (this) {
        MonitorState.ACTIVE -> R.drawable.ic_bell
        MonitorState.READY, MonitorState.SCHEDULED, MonitorState.NOT_READY -> R.drawable.ic_bell_outline
        MonitorState.DISABLED -> R.drawable.ic_bell_off
    }

fun MonitorState.color(): Color =
    when (this) {
        MonitorState.ACTIVE, MonitorState.READY -> StatusColors.Positive
        MonitorState.SCHEDULED, MonitorState.NOT_READY -> StatusColors.Caution
        MonitorState.DISABLED -> StatusColors.Disabled
    }

fun StatusDetail.text(): Int =
    when (this) {
        StatusDetail.DISABLED -> R.string.status_disabled
        StatusDetail.READY -> R.string.status_ready
        StatusDetail.OFF_SCHEDULE -> R.string.status_off_schedule
        StatusDetail.NOT_READY -> R.string.status_not_ready
        StatusDetail.ACTIVE_ALL -> R.string.status_active_all
        StatusDetail.ACTIVE_KEYWORDS_ONLY -> R.string.status_active_keywords
    }

fun Problem.text(): Int =
    when (this) {
        Problem.LISTENER_ACCESS_MISSING -> R.string.problem_listener_missing
        Problem.LISTENER_DISCONNECTED -> R.string.problem_listener_disconnected
        Problem.NOTIFICATIONS_BLOCKED -> R.string.problem_notifications_blocked
        Problem.ALERT_CHANNEL_BLOCKED -> R.string.problem_channel_blocked
        Problem.FULL_SCREEN_DENIED -> R.string.problem_full_screen_denied
    }

/**
 * The Windows status pill: colored bell + state word + explanatory sentence (+ problem).
 * The sentence line is always as tall as the longest sentence (in the current language
 * and font size), so the pill keeps one size as the state changes. A problem line still
 * adds height: it is a rare warning, meant to stand out.
 */
@Composable
fun StatusPill(
    status: MonitorStatus,
    modifier: Modifier = Modifier,
) {
    val state = stringResource(status.state.label())
    val detail = stringResource(status.detail.text())
    val problem = status.problem?.let { stringResource(it.text()) }
    val a11y = stringResource(R.string.status_a11y, state, listOfNotNull(detail, problem).joinToString(" "))
    Card(
        modifier =
            modifier.fillMaxWidth().clearAndSetSemantics {
                contentDescription = a11y
                liveRegion = LiveRegionMode.Polite
            },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(
                painterResource(status.state.icon()),
                contentDescription = null,
                tint = status.state.color(),
                modifier = Modifier.size(32.dp),
            )
            Column {
                Text(state, style = MaterialTheme.typography.titleMedium)
                Box {
                    // Invisible: only reserves the longest sentence's height (semantics are cleared above).
                    StatusDetail.entries.forEach {
                        Text(stringResource(it.text()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.alpha(0f))
                    }
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (problem != null) {
                    Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
