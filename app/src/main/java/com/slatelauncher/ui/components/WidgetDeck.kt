package com.slatelauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.data.AppEntry
import com.slatelauncher.data.CalendarState
import com.slatelauncher.data.QuickTask
import com.slatelauncher.ui.theme.SlateColors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class WidgetTab(val label: String) {
    TODAY("Today"),
    READING("Reading"),
    AUDIO("Audio"),
    AGENDA("Agenda")
}

@Composable
fun WidgetDeck(
    activeTab: WidgetTab,
    now: LocalDateTime,
    calendarState: CalendarState,
    readingApps: List<AppEntry>,
    lastReadingApp: AppEntry?,
    isAudioPlaying: Boolean,
    tasks: List<QuickTask>,
    onSelectTab: (WidgetTab) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onToggleTask: (Long) -> Unit,
    onMediaAction: (String) -> Unit,
    onOpenDeviceSpike: () -> Unit
) {
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
            .pointerInput(activeTab) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                    onDragEnd = {
                        if (dragAccum < -64f) {
                            val tabs = WidgetTab.entries
                            onSelectTab(tabs[(tabs.indexOf(activeTab) + 1) % tabs.size])
                        } else if (dragAccum > 64f) {
                            val tabs = WidgetTab.entries
                            onSelectTab(tabs[(tabs.indexOf(activeTab) - 1 + tabs.size) % tabs.size])
                        }
                        dragAccum = 0f
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            when (activeTab) {
                WidgetTab.TODAY -> TodayWidget(
                    now = now,
                    calendarState = calendarState,
                    onRequestCalendarPermission = onRequestCalendarPermission,
                    onOpenDeviceSpike = onOpenDeviceSpike
                )
                WidgetTab.READING -> ReadingWidget(
                    lastReadingApp = lastReadingApp,
                    readingApps = readingApps,
                    onLaunchApp = onLaunchApp
                )
                WidgetTab.AUDIO -> AudioWidget(
                    isAudioPlaying = isAudioPlaying,
                    onMediaAction = onMediaAction
                )
                WidgetTab.AGENDA -> AgendaWidget(
                    calendarState = calendarState,
                    tasks = tasks,
                    onRequestCalendarPermission = onRequestCalendarPermission,
                    onToggleTask = onToggleTask
                )
            }
        }

        // Crisp 1-bit tab switcher strip (full width)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(SlateColors.Ink)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(SlateColors.Paper)
        ) {
            WidgetTab.entries.forEachIndexed { idx, tab ->
                val selected = tab == activeTab
                val title = if (tab == WidgetTab.AUDIO && isAudioPlaying) "${tab.label} •" else tab.label
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selected) SlateColors.Ink else SlateColors.Paper)
                        .clickable { onSelectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (selected) SlateColors.Paper else SlateColors.Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                if (idx < WidgetTab.entries.lastIndex) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(SlateColors.Ink)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(SlateColors.Ink)
        )
    }
}

@Composable
private fun TodayWidget(
    now: LocalDateTime,
    calendarState: CalendarState,
    onRequestCalendarPermission: () -> Unit,
    onOpenDeviceSpike: () -> Unit
) {
    val timeText = remember(now) { now.format(DateTimeFormatter.ofPattern("h:mm")) }
    val dateText = remember(now) { now.format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Text(
                    text = timeText,
                    color = SlateColors.Ink,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 44.sp,
                    letterSpacing = (-1.5).sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = dateText,
                    color = SlateColors.Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.clickable { onOpenDeviceSpike() }
            ) {
                Text(
                    text = "Palma 3",
                    color = SlateColors.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Device Spike ↗",
                    color = SlateColors.InkMuted,
                    fontSize = 11.sp
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SlateColors.RuleSoft)
            )
            Spacer(Modifier.height(8.dp))

            when (calendarState) {
                is CalendarState.PermissionMissing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Calendar access not granted",
                            color = SlateColors.InkMuted,
                            fontSize = 12.sp
                        )
                        SlateOutlinedButton("Grant", onClick = onRequestCalendarPermission)
                    }
                }
                is CalendarState.Loaded -> {
                    if (calendarState.events.isEmpty()) {
                        Text(
                            text = "No upcoming events in the next 48 hours",
                            color = SlateColors.InkMuted,
                            fontSize = 12.sp
                        )
                    } else {
                        calendarState.events.take(2).forEach { ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (ev.dayLabel == "Today") ev.timeLabel else "${ev.dayLabel} ${ev.timeLabel}",
                                    color = SlateColors.Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(86.dp),
                                    maxLines = 1
                                )
                                Text(
                                    text = ev.title,
                                    color = SlateColors.Ink,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingWidget(
    lastReadingApp: AppEntry?,
    readingApps: List<AppEntry>,
    onLaunchApp: (AppEntry) -> Unit
) {
    val primary = lastReadingApp ?: readingApps.firstOrNull()
    val others = readingApps.filter { it.componentKey != primary?.componentKey }.take(3)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Continue Reading", color = SlateColors.InkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Last used", color = SlateColors.InkMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            if (primary != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = primary.label,
                            color = SlateColors.Ink,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("Tap Resume to reopen session", color = SlateColors.InkMuted, fontSize = 12.sp)
                    }
                    SlateSolidButton("Resume", onClick = { onLaunchApp(primary) })
                }
            } else {
                Text(
                    text = "Launch a reading app (Kindle, KOReader, Libby) to track it here.",
                    color = SlateColors.InkMuted,
                    fontSize = 13.sp
                )
            }
        }

        if (others.isNotEmpty()) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { app ->
                        SlateOutlinedButton(app.label, onClick = { onLaunchApp(app) })
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioWidget(
    isAudioPlaying: Boolean,
    onMediaAction: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Audio", color = SlateColors.InkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(if (isAudioPlaying) "Playing" else "Idle", color = SlateColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isAudioPlaying) "Active media session" else "No audio playing",
                color = SlateColors.Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isAudioPlaying) "Volume keys control system audio" else "Volume keys navigate launcher",
                color = SlateColors.InkMuted,
                fontSize = 12.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f)) {
                SlateOutlinedButton("Prev", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("PREV") })
            }
            Box(Modifier.weight(1.4f)) {
                if (isAudioPlaying) {
                    SlateSolidButton("Pause", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("PLAY_PAUSE") })
                } else {
                    SlateOutlinedButton("Play", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("PLAY_PAUSE") })
                }
            }
            Box(Modifier.weight(1f)) {
                SlateOutlinedButton("Next", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("NEXT") })
            }
        }
    }
}

@Composable
private fun AgendaWidget(
    calendarState: CalendarState,
    tasks: List<QuickTask>,
    onRequestCalendarPermission: () -> Unit,
    onToggleTask: (Long) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Agenda", color = SlateColors.InkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (calendarState is CalendarState.PermissionMissing) {
                Text(
                    text = "Grant Calendar",
                    color = SlateColors.Ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onRequestCalendarPermission() }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (calendarState is CalendarState.Loaded) {
                calendarState.events.take(2).forEach { ev ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${ev.timeLabel} · ${ev.title}",
                            color = SlateColors.Ink,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(ev.dayLabel, color = SlateColors.InkMuted, fontSize = 11.sp)
                    }
                }
            }

            tasks.take(2).forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleTask(task.id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .border(1.5.dp, SlateColors.Ink),
                        contentAlignment = Alignment.Center
                    ) {
                        if (task.done) {
                            Text("✓", color = SlateColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = task.title,
                        color = if (task.done) SlateColors.InkMuted else SlateColors.Ink,
                        fontSize = 12.5.sp,
                        textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SlateOutlinedButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .border(1.5.dp, SlateColors.Ink, RoundedCornerShape(4.dp))
            .background(SlateColors.Paper, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = SlateColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun SlateSolidButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(SlateColors.Ink, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = SlateColors.Paper, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
