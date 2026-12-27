package com.slatelauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.domain.RailResolver
import com.slatelauncher.ui.theme.SlateColors

/**
 * 29-slot (A–Z, #, ↺, ★) individual thumb rail anchored strictly below the Widget Deck.
 *
 * - Places larger ↺ (Recent) and ★ (Favorites) buttons at the very bottom under natural thumb rest.
 * - Pure 1-bit white/black surface (no grey fills to avoid fast-mode dithering/ghosting).
 * - Excludes its full rect from Android 16 edge Back gestures (exempt from 200dp cap as HOME).
 * - Updates the app list live on finger-down and as you scrub vertically.
 */
@Composable
fun ThumbRail(
    activeRailKey: String,
    populatedKeys: Set<String>,
    installedOnly: Boolean,
    onSelectKey: (String) -> Unit
) {
    val slots = remember(populatedKeys, installedOnly) {
        RailResolver.visibleSlots(populatedKeys, installedOnly)
    }
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun resolvedKeyAtY(y: Float): String {
        val fraction = (y / railHeightPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        val raw = RailResolver.slotAtFraction(slots, fraction)
        return RailResolver.resolvePopulatedKey(raw, populatedKeys)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
            .systemGestureExclusion()
            .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
            .pointerInput(slots, populatedKeys) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var lastResolved = resolvedKeyAtY(down.position.y)
                    onSelectKey(lastResolved)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        val resolved = resolvedKeyAtY(change.position.y)
                        if (resolved != lastResolved) {
                            lastResolved = resolved
                            onSelectKey(resolved)
                        }
                        change.consume()
                    }
                }
            }
    ) {
        slots.forEach { slot ->
            val isSpecial = slot == RailResolver.HOME_KEY || slot == RailResolver.RECENT_KEY
            val isEmpty = !isSpecial && slot !in populatedKeys
            val isSelected = activeRailKey == slot

            if (slot == RailResolver.RECENT_KEY) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(SlateColors.Ink)
                )
            } else if (slot == RailResolver.HOME_KEY) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SlateColors.Ink)
                )
            }

            Box(
                modifier = Modifier
                    .weight(RailResolver.slotWeight(slot))
                    .fillMaxWidth()
                    .background(if (isSelected) SlateColors.Ink else SlateColors.Paper),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = slot,
                    color = when {
                        isSelected -> SlateColors.Paper
                        isEmpty -> SlateColors.RuleSoft
                        else -> SlateColors.Ink
                    },
                    fontSize = when {
                        isSpecial -> 17.sp
                        installedOnly -> 11.sp
                        isEmpty -> 9.sp
                        else -> 10.sp
                    },
                    fontWeight = if (isEmpty && !isSelected) FontWeight.Normal else FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
