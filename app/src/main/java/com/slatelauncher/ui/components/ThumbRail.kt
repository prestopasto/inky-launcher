package com.slatelauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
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
 * Borderless 29-slot (A–Z, #, ↺, ★) individual thumb rail anchored strictly below the Widget Deck.
 *
 * - Selected ↺ (Recent) and ★ (Favorites) buttons highlight as crisp solid-black circles.
 * - Selected letters highlight as crisp solid-black rounded pills/circles.
 * - Excludes its full rect from Android 16 edge Back gestures (exempt from 200dp cap as HOME).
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

            Box(
                modifier = Modifier
                    .weight(RailResolver.slotWeight(slot))
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (slot == RailResolver.RECENT_KEY) {
                    // Subtle centered separator mark between A–Z,# and the two bottom anchor buttons
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .width(16.dp)
                            .height(1.dp)
                            .background(SlateColors.RuleSoft)
                    )
                }

                if (isSpecial) {
                    val home = slot == RailResolver.HOME_KEY
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = if (isSelected) SlateColors.Ink else SlateColors.Paper,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (home) Icons.Filled.Star else Icons.Filled.Replay,
                            contentDescription = if (home) "Favorites" else "Recent apps",
                            tint = if (isSelected) SlateColors.Paper else SlateColors.Ink,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 7.dp)
                            .fillMaxHeight()
                            .width(30.dp)
                            .background(
                                color = if (isSelected) SlateColors.Ink else SlateColors.Paper,
                                shape = RoundedCornerShape(50)
                            ),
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
                                installedOnly -> 13.sp
                                isEmpty -> 10.sp
                                else -> 12.sp
                            },
                            fontWeight = if (isEmpty && !isSelected) FontWeight.Medium else FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
