package com.slatelauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.slatelauncher.data.AndroidWidgetHostController
import com.slatelauncher.data.AppIconCache
import com.slatelauncher.data.rememberPackageIcon
import com.slatelauncher.domain.BuiltInWidgetKind
import com.slatelauncher.domain.WidgetSlot
import com.slatelauncher.ui.theme.SlateColors
import com.slatelauncher.ui.theme.SlateIcons

/**
 * Upper half of the unified "One Rail" spine.
 *
 * - Sits directly above the A–Z, #, ↺, ★ thumb rail in the exact same 44dp vertical column.
 * - Uses the exact same 36dp solid-black CircleShape active indicator as ★ and ↺.
 * - Up to 5 widgets get direct 1-tap slots; 6+ widgets show the first 4 plus a ⋯ index button.
 * - With 1 widget installed, only the quiet Settings gear remains.
 */
@Composable
fun WidgetRail(
    slots: List<WidgetSlot>,
    activeSlotIndex: Int,
    isAudioPlaying: Boolean,
    iconPackPackage: String?,
    widgetHostController: AndroidWidgetHostController,
    onSelectSlotIndex: (Int) -> Unit,
    onOpenWidgetManager: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val safeIdx = if (slots.isEmpty()) -1 else activeSlotIndex.coerceIn(0, slots.lastIndex)
    val showOverflow = slots.size > 5
    val directCount = when {
        slots.size <= 1 -> 0
        showOverflow -> 4
        else -> slots.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (directCount == 0) Arrangement.Top else Arrangement.SpaceBetween
    ) {
        // Persistent quiet Settings gear at top of spine
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable { onOpenSettings() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = SlateIcons.Settings,
                contentDescription = "Settings",
                tint = SlateColors.Ink,
                modifier = Modifier.size(20.dp)
            )
        }

        // Direct 1-tap widget icons
        for (idx in 0 until directCount) {
            val slot = slots[idx]
            val selected = idx == safeIdx
            val isAudio = slot is WidgetSlot.BuiltIn && slot.kind == BuiltInWidgetKind.AUDIO

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (selected) SlateColors.Ink else SlateColors.Paper,
                        shape = CircleShape
                    )
                    .clickable { onSelectSlotIndex(idx) },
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
                                color = if (selected) SlateColors.Paper else SlateColors.Ink,
                                shape = CircleShape
                            )
                    )
                }
            }
        }

        // Overflow button (⋯) when 6+ widgets are installed
        if (showOverflow) {
            val overflowActive = safeIdx >= directCount
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (overflowActive) SlateColors.Ink else SlateColors.Paper,
                        shape = CircleShape
                    )
                    .clickable { onOpenWidgetManager() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SlateIcons.MoreHoriz,
                    contentDescription = "All widgets",
                    tint = if (overflowActive) SlateColors.Paper else SlateColors.Ink,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun WidgetSlotIcon(
    slot: WidgetSlot,
    selected: Boolean,
    iconPackPackage: String?,
    widgetHostController: AndroidWidgetHostController
) {
    val tint = if (selected) SlateColors.Paper else SlateColors.Ink
    when (slot) {
        is WidgetSlot.BuiltIn -> {
            val icon = when (slot.kind) {
                BuiltInWidgetKind.TODAY -> SlateIcons.Clock
                BuiltInWidgetKind.READING -> SlateIcons.Book
                BuiltInWidgetKind.AUDIO -> SlateIcons.Headphones
                BuiltInWidgetKind.AGENDA -> SlateIcons.Checklist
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
                    imageVector = SlateIcons.WidgetGrid,
                    contentDescription = slot.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
