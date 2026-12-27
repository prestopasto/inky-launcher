package com.slatelauncher.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.viewinterop.AndroidView
import com.slatelauncher.data.AndroidWidgetHostController
import com.slatelauncher.data.AppEntry
import com.slatelauncher.data.CalendarState
import com.slatelauncher.data.QuickTask
import com.slatelauncher.domain.BuiltInWidgetKind
import com.slatelauncher.domain.WidgetSlot
import com.slatelauncher.ui.theme.SlateColors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun WidgetDeck(
    slots: List<WidgetSlot>,
    activeSlotIndex: Int,
    now: LocalDateTime,
    calendarState: CalendarState,
    readingApps: List<AppEntry>,
    lastReadingApp: AppEntry?,
    isAudioPlaying: Boolean,
    tasks: List<QuickTask>,
    widgetHostController: AndroidWidgetHostController,
    onSelectSlotIndex: (Int) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onToggleTask: (Long) -> Unit,
    onMediaAction: (String) -> Unit,
    onRemoveUnavailableWidget: (WidgetSlot.AppWidget) -> Unit,
    onOpenWidgetManager: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val safeIdx = if (slots.isEmpty()) -1 else activeSlotIndex.coerceIn(0, slots.lastIndex)
    val activeSlot = slots.getOrNull(safeIdx)
    var dragAccum by remember { mutableFloatStateOf(0f) }

    // Only allow horizontal flick switching on built-in widgets so hosted Android widgets keep their touches
    val flickModifier = if (activeSlot is WidgetSlot.BuiltIn && slots.size > 1) {
        Modifier.pointerInput(safeIdx, slots.size) {
            detectHorizontalDragGestures(
                onDragStart = { dragAccum = 0f },
                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                onDragEnd = {
                    if (dragAccum < -64f) {
                        onSelectSlotIndex((safeIdx + 1) % slots.size)
                    } else if (dragAccum > 64f) {
                        onSelectSlotIndex((safeIdx - 1 + slots.size) % slots.size)
                    }
                    dragAccum = 0f
                }
            )
        }
    } else Modifier

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(flickModifier)
        ) {
            val deckWidthDp = maxWidth.value.toInt().coerceAtLeast(1)
            val deckHeightDp = maxHeight.value.toInt().coerceAtLeast(1)

            when (activeSlot) {
                null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No widgets in top deck", color = SlateColors.InkMuted, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        SlateOutlinedButton("Add Widget", onClick = onOpenWidgetManager)
                    }
                }

                is WidgetSlot.BuiltIn -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        when (activeSlot.kind) {
                            BuiltInWidgetKind.TODAY -> TodayWidget(
                                now = now,
                                calendarState = calendarState,
                                onRequestCalendarPermission = onRequestCalendarPermission
                            )
                            BuiltInWidgetKind.READING -> ReadingWidget(
                                lastReadingApp = lastReadingApp,
                                readingApps = readingApps,
                                onLaunchApp = onLaunchApp
                            )
                            BuiltInWidgetKind.AUDIO -> AudioWidget(
                                isAudioPlaying = isAudioPlaying,
                                onMediaAction = onMediaAction
                            )
                            BuiltInWidgetKind.AGENDA -> AgendaWidget(
                                calendarState = calendarState,
                                tasks = tasks,
                                onRequestCalendarPermission = onRequestCalendarPermission,
                                onToggleTask = onToggleTask
                            )
                        }
                    }
                }

                is WidgetSlot.AppWidget -> {
                    HostedAndroidWidget(
                        slot = activeSlot,
                        widthDp = deckWidthDp,
                        heightDp = deckHeightDp,
                        widgetHostController = widgetHostController,
                        onRemoveUnavailable = { onRemoveUnavailableWidget(activeSlot) }
                    )
                }
            }
        }

        // Bottom widget switcher strip + persistent Settings button (always 1 tap away on any widget)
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
                .background(SlateColors.Paper),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                slots.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onOpenWidgetManager() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Add Widget", color = SlateColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                slots.size <= 4 -> {
                    slots.forEachIndexed { idx, slot ->
                        val selected = idx == safeIdx
                        val isAudioTab = slot is WidgetSlot.BuiltIn && slot.kind == BuiltInWidgetKind.AUDIO
                        val title = if (isAudioTab && isAudioPlaying) "${slot.label} •" else slot.label
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(if (selected) SlateColors.Ink else SlateColors.Paper)
                                .clickable { onSelectSlotIndex(idx) }
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (selected) SlateColors.Paper else SlateColors.Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (idx < slots.lastIndex) {
                            Box(Modifier.width(1.dp).fillMaxHeight().background(SlateColors.Ink))
                        }
                    }
                }
                else -> {
                    // Compact pager when 5+ widgets are configured
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .fillMaxHeight()
                            .clickable { onSelectSlotIndex((safeIdx - 1 + slots.size) % slots.size) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("‹", color = SlateColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(SlateColors.Ink))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onOpenWidgetManager() }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${activeSlot?.label.orEmpty()} · ${safeIdx + 1}/${slots.size}",
                            color = SlateColors.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(SlateColors.Ink))
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .fillMaxHeight()
                            .clickable { onSelectSlotIndex((safeIdx + 1) % slots.size) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("›", color = SlateColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Persistent Settings anchor on the right edge of the widget bar
            Box(Modifier.width(1.dp).fillMaxHeight().background(SlateColors.Ink))
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight()
                    .background(SlateColors.Paper)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Text("⚙", color = SlateColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
private fun HostedAndroidWidget(
    slot: WidgetSlot.AppWidget,
    widthDp: Int,
    heightDp: Int,
    widgetHostController: AndroidWidgetHostController,
    onRemoveUnavailable: () -> Unit
) {
    val hostView = remember(slot.appWidgetId, slot.renderMode, widthDp, heightDp) {
        widgetHostController.getOrCreateHostView(
            appWidgetId = slot.appWidgetId,
            renderMode = slot.renderMode,
            widthDp = widthDp,
            heightDp = heightDp
        )
    }

    if (hostView == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${slot.label} widget is unavailable",
                color = SlateColors.Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            SlateOutlinedButton("Remove", onClick = onRemoveUnavailable)
        }
        return
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp),
        factory = { ctx ->
            FrameLayout(ctx).apply {
                clipChildren = true
                clipToPadding = true
            }
        },
        update = { container ->
            if (container.childCount == 1 && container.getChildAt(0) === hostView) {
                return@AndroidView
            }
            (hostView.parent as? ViewGroup)?.removeView(hostView)
            container.removeAllViews()
            container.addView(
                hostView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
    )
}

@Composable
private fun TodayWidget(
    now: LocalDateTime,
    calendarState: CalendarState,
    onRequestCalendarPermission: () -> Unit
) {
    val timeText = remember(now) { now.format(DateTimeFormatter.ofPattern("h:mm")) }
    val dateText = remember(now) { now.format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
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
