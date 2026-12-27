package com.inkylauncher.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.inkylauncher.data.AndroidWidgetHostController
import com.inkylauncher.data.AppEntry
import com.inkylauncher.data.CalendarState
import com.inkylauncher.data.QuickTask
import com.inkylauncher.domain.BuiltInWidgetKind
import com.inkylauncher.domain.WidgetSlot
import com.inkylauncher.ui.theme.InkyColors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Borderless top widget canvas paired with [WidgetRail] on the right spine.
 *
 * - Zero outer box, zero bottom segmented chrome—sits directly on paper white aligned with
 *   the lower app list margin.
 * - Supports both pre-built e-ink widgets and arbitrary hosted Android AppWidgets.
 */
@Composable
fun WidgetDeck(
    slots: List<WidgetSlot>,
    activeSlotIndex: Int,
    showingSwitcher: Boolean,
    now: LocalDateTime,
    calendarState: CalendarState,
    readingApps: List<AppEntry>,
    lastReadingApp: AppEntry?,
    isAudioPlaying: Boolean,
    iconPackPackage: String?,
    tasks: List<QuickTask>,
    widgetHostController: AndroidWidgetHostController,
    onSelectSlotIndex: (Int) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onToggleTask: (Long) -> Unit,
    onMediaAction: (String) -> Unit,
    onRemoveUnavailableWidget: (WidgetSlot.AppWidget) -> Unit,
    onOpenWidgetManager: () -> Unit
) {
    val safeIdx = if (slots.isEmpty()) -1 else activeSlotIndex.coerceIn(0, slots.lastIndex)
    val activeSlot = slots.getOrNull(safeIdx)
    var dragAccum by remember { mutableFloatStateOf(0f) }

    // Allow horizontal flick switching only on built-in widgets so hosted Android widgets keep their touches
    val flickModifier = if (!showingSwitcher && activeSlot is WidgetSlot.BuiltIn && slots.size > 1) {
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(InkyColors.Paper)
            .then(flickModifier)
    ) {
        val deckWidthDp = maxWidth.value.toInt().coerceAtLeast(1)
        val deckHeightDp = maxHeight.value.toInt().coerceAtLeast(1)

        if (showingSwitcher) {
            InPlaceWidgetSwitcher(
                slots = slots,
                activeSlotIndex = safeIdx,
                iconPackPackage = iconPackPackage,
                widgetHostController = widgetHostController,
                onSelectSlotIndex = onSelectSlotIndex,
                onOpenWidgetManager = onOpenWidgetManager
            )
            return@BoxWithConstraints
        }

        when (activeSlot) {
            null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Text("No widgets added", color = InkyColors.InkMuted, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    InkyOutlinedButton("Add Widget", onClick = onOpenWidgetManager)
                }
            }

            is WidgetSlot.BuiltIn -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 10.dp)
                ) {
                    when (activeSlot.kind) {
                        BuiltInWidgetKind.DESK_CLOCK,
                        BuiltInWidgetKind.NEXT_SIX_HOURS -> WeatherSlot(
                            hourly = activeSlot.kind == BuiltInWidgetKind.NEXT_SIX_HOURS,
                            now = now
                        )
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
}

@Composable
private fun InPlaceWidgetSwitcher(
    slots: List<WidgetSlot>,
    activeSlotIndex: Int,
    iconPackPackage: String?,
    widgetHostController: AndroidWidgetHostController,
    onSelectSlotIndex: (Int) -> Unit,
    onOpenWidgetManager: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(InkyColors.Paper)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Widgets (${slots.size})",
                color = InkyColors.InkMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Manage",
                color = InkyColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable { onOpenWidgetManager() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(slots, key = { _, s -> s.slotId }) { idx, slot ->
                val selected = idx == activeSlotIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .background(
                            color = if (selected) InkyColors.Ink else InkyColors.Paper,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelectSlotIndex(idx) }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetSlotIcon(
                        slot = slot,
                        selected = selected,
                        iconPackPackage = iconPackPackage,
                        widgetHostController = widgetHostController
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = slot.label,
                        color = if (selected) InkyColors.Paper else InkyColors.Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) {
                        Text(
                            text = "✓",
                            color = InkyColors.Paper,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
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
                .padding(14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "${slot.label} widget unavailable",
                color = InkyColors.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            InkyOutlinedButton("Remove", onClick = onRemoveUnavailable)
        }
        return
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 6.dp),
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
                color = InkyColors.Ink,
                fontSize = 54.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 56.sp,
                letterSpacing = (-2).sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = dateText,
                color = InkyColors.Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            when (calendarState) {
                is CalendarState.PermissionMissing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Show upcoming events",
                            color = InkyColors.InkMuted,
                            fontSize = 14.sp
                        )
                        InkyOutlinedButton("Allow", onClick = onRequestCalendarPermission)
                    }
                }
                is CalendarState.Loaded -> {
                    if (calendarState.events.isEmpty()) {
                        Text(
                            text = "No upcoming events",
                            color = InkyColors.InkMuted,
                            fontSize = 14.sp
                        )
                    } else {
                        calendarState.events.take(3).forEach { ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (ev.dayLabel == "Today") ev.timeLabel else "${ev.dayLabel} ${ev.timeLabel}",
                                    color = InkyColors.Ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(86.dp),
                                    maxLines = 1
                                )
                                Text(
                                    text = ev.title,
                                    color = InkyColors.Ink,
                                    fontSize = 14.sp,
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
            Text("Continue Reading", color = InkyColors.InkMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (primary != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = primary.label,
                            color = InkyColors.Ink,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("Last used reader", color = InkyColors.InkMuted, fontSize = 13.sp)
                    }
                    InkySolidButton("Resume", onClick = { onLaunchApp(primary) })
                }
            } else {
                Text(
                    text = "Open Kindle, KOReader, or Libby to track your last reader here.",
                    color = InkyColors.InkMuted,
                    fontSize = 14.sp
                )
            }
        }

        if (others.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                others.forEach { app ->
                    InkyOutlinedButton(app.label, onClick = { onLaunchApp(app) })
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
                Text("Audio", color = InkyColors.InkMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(if (isAudioPlaying) "Playing" else "Idle", color = InkyColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isAudioPlaying) "Audio playing" else "Nothing playing",
                color = InkyColors.Ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isAudioPlaying) "Volume keys adjust audio" else "Volume keys move focus",
                color = InkyColors.InkMuted,
                fontSize = 13.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f)) {
                InkyOutlinedButton("Prev", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("PREV") })
            }
            Box(Modifier.weight(1.4f)) {
                if (isAudioPlaying) {
                    InkySolidButton("Pause", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("PLAY_PAUSE") })
                } else {
                    InkyOutlinedButton("Play", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("PLAY_PAUSE") })
                }
            }
            Box(Modifier.weight(1f)) {
                InkyOutlinedButton("Next", modifier = Modifier.fillMaxWidth(), onClick = { onMediaAction("NEXT") })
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Agenda", color = InkyColors.InkMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (calendarState is CalendarState.PermissionMissing) {
                InkyOutlinedButton("Allow", onClick = onRequestCalendarPermission)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (calendarState is CalendarState.Loaded) {
                calendarState.events.take(2).forEach { ev ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${ev.timeLabel} · ${ev.title}",
                            color = InkyColors.Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(ev.dayLabel, color = InkyColors.InkMuted, fontSize = 12.sp)
                    }
                }
            }

            tasks.take(3).forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleTask(task.id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .border(1.5.dp, InkyColors.Ink, RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (task.done) {
                            Text("✓", color = InkyColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = task.title,
                        color = if (task.done) InkyColors.InkMuted else InkyColors.Ink,
                        fontSize = 14.sp,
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
fun InkyOutlinedButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .widthIn(min = 38.dp)
            .border(1.5.dp, InkyColors.Ink, RoundedCornerShape(4.dp))
            .background(InkyColors.Paper, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = InkyColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun InkySolidButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .widthIn(min = 38.dp)
            .background(InkyColors.Ink, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = InkyColors.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
