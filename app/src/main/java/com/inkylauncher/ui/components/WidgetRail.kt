package com.inkylauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.inkylauncher.data.AndroidWidgetHostController
import com.inkylauncher.data.AppIconCache
import com.inkylauncher.data.rememberPackageIcon
import com.inkylauncher.domain.BuiltInWidgetKind
import com.inkylauncher.domain.WidgetSlot
import com.inkylauncher.ui.theme.InkyColors
import com.inkylauncher.ui.theme.InkyIcons

/**
 * Upper half of the unified "One Rail" spine.
 *
 * - Settings gear stays tap-only at the top so scrubbing upward never opens Settings accidentally.
 * - Widget buttons below support both single tap AND vertical press-and-scrub (matching the A–Z rail).
 * - Up to 5 widgets appear directly; 6+ widgets show the first 4 plus ⋯ for the in-place switcher.
 */
@Composable
fun WidgetRail(
    slots: List<WidgetSlot>,
    activeSlotIndex: Int,
    showingSwitcher: Boolean,
    isAudioPlaying: Boolean,
    iconPackPackage: String?,
    widgetHostController: AndroidWidgetHostController,
    onSelectSlotIndex: (Int) -> Unit,
    onShowSwitcher: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    val safeIdx = if (slots.isEmpty()) -1 else activeSlotIndex.coerceIn(0, slots.lastIndex)
    val showOverflow = slots.size > 5
    val directCount = when {
        slots.size <= 1 -> 0
        showOverflow -> 4
        else -> slots.size
    }
    val interactiveCount = directCount + if (showOverflow) 1 else 0
    var buttonsHeightPx by remember { mutableIntStateOf(1) }

    fun buttonIndexAtY(y: Float): Int {
        if (interactiveCount <= 0) return -1
        val clamped = y.coerceIn(0f, (buttonsHeightPx - 1).coerceAtLeast(0).toFloat())
        return ((clamped / buttonsHeightPx.coerceAtLeast(1)) * interactiveCount)
            .toInt()
            .coerceIn(0, interactiveCount - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(InkyColors.Paper),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Persistent quiet Settings gear at top of spine (tap-only)
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable { onOpenSettings() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = InkyIcons.Settings,
                contentDescription = "Settings",
                tint = InkyColors.Ink,
                modifier = Modifier.size(20.dp)
            )
        }

        if (interactiveCount > 0) {
            Spacer(Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .systemGestureExclusion()
                    .onSizeChanged { buttonsHeightPx = it.height.coerceAtLeast(1) }
                    .pointerInput(interactiveCount, showOverflow, showingSwitcher) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val initialIdx = buttonIndexAtY(down.position.y)
                            var lastIdx = initialIdx
                            var moved = false

                            // If tapping ⋯ while switcher is already open, close on release unless scrubbed away
                            val togglingOffOverflow = showOverflow && initialIdx == directCount && showingSwitcher
                            if (!togglingOffOverflow) {
                                if (showOverflow && initialIdx == directCount) {
                                    onShowSwitcher(true)
                                } else if (initialIdx in 0 until directCount) {
                                    onShowSwitcher(false)
                                    onSelectSlotIndex(initialIdx)
                                }
                            }
                            down.consume()

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    if (togglingOffOverflow && !moved) {
                                        onShowSwitcher(false)
                                    }
                                    break
                                }
                                val idx = buttonIndexAtY(change.position.y)
                                if (idx != lastIdx) {
                                    moved = true
                                    lastIdx = idx
                                    if (showOverflow && idx == directCount) {
                                        onShowSwitcher(true)
                                    } else if (idx in 0 until directCount) {
                                        onShowSwitcher(false)
                                        onSelectSlotIndex(idx)
                                    }
                                }
                                change.consume()
                            }
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                for (idx in 0 until directCount) {
                    val slot = slots[idx]
                    val selected = !showingSwitcher && idx == safeIdx
                    val isAudio = slot is WidgetSlot.BuiltIn && slot.kind == BuiltInWidgetKind.AUDIO

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = if (selected) InkyColors.Ink else InkyColors.Paper,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            WidgetSlotIcon(
                                slot = slot,
                                selected = selected,
                                iconPackPackage = iconPackPackage,
                                widgetHostController = widgetHostController
                            )

                            if (isAudio && isAudioPlaying) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-3).dp, y = 4.dp)
                                        .size(5.dp)
                                        .background(
                                            color = if (selected) InkyColors.Paper else InkyColors.Ink,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                }

                if (showOverflow) {
                    val overflowActive = showingSwitcher || safeIdx >= directCount
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = if (overflowActive) InkyColors.Ink else InkyColors.Paper,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = InkyIcons.MoreHoriz,
                                contentDescription = "More widgets",
                                tint = if (overflowActive) InkyColors.Paper else InkyColors.Ink,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WidgetSlotIcon(
    slot: WidgetSlot,
    selected: Boolean,
    iconPackPackage: String?,
    widgetHostController: AndroidWidgetHostController
) {
    val tint = if (selected) InkyColors.Paper else InkyColors.Ink
    when (slot) {
        is WidgetSlot.BuiltIn -> {
            val icon = when (slot.kind) {
                BuiltInWidgetKind.DESK_CLOCK -> InkyIcons.DeskClock
                BuiltInWidgetKind.NEXT_SIX_HOURS -> InkyIcons.Sun
                BuiltInWidgetKind.TODAY -> InkyIcons.Clock
                BuiltInWidgetKind.READING -> InkyIcons.Book
                BuiltInWidgetKind.AUDIO -> InkyIcons.Headphones
                BuiltInWidgetKind.AGENDA -> InkyIcons.Checklist
            }
            Icon(
                imageVector = icon,
                contentDescription = slot.label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }

        is WidgetSlot.AppWidget -> {
            val pkg = slot.providerPackage.ifBlank {
                widgetHostController.getBoundInfo(slot.appWidgetId)?.provider?.packageName.orEmpty()
            }
            val loaded = rememberPackageIcon(pkg, iconPackPackage)
            if (loaded != null) {
                val filter = when {
                    selected -> AppIconCache.invertedMonochromeFilter
                    loaded.fromIconPack -> null
                    else -> AppIconCache.einkMonochromeFilter
                }
                Image(
                    bitmap = loaded.bitmap,
                    contentDescription = slot.label,
                    contentScale = ContentScale.Fit,
                    colorFilter = filter,
                    modifier = Modifier.size(21.dp)
                )
            } else {
                Icon(
                    imageVector = InkyIcons.WidgetGrid,
                    contentDescription = slot.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
