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

data class ScrubState(
    val active: Boolean = false,
    val resolvedKey: String = RailResolver.HOME_KEY,
    val rawKey: String = RailResolver.HOME_KEY
)

/**
 * 28-slot (★, A–Z, #) individual thumb rail anchored strictly below the Widget Deck.
 *
 * - Pure 1-bit white/black surface (no grey fills to avoid fast-mode dithering/ghosting).
 * - Excludes its full rect from Android 16 edge Back gestures (exempt from 200dp cap as HOME).
 * - Finger-down immediately displays the fixed-position e-ink loupe; 1:1 vertical scrub updates
 *   only the loupe view, committing the list once on finger-up.
 */
@Composable
fun ThumbRail(
    activeLetterKey: String?,
    populatedKeys: Set<String>,
    installedOnly: Boolean,
    scrubState: ScrubState,
    onScrubChanged: (ScrubState) -> Unit,
    onCommitKey: (String) -> Unit
) {
    val slots = remember(populatedKeys, installedOnly) {
        RailResolver.visibleSlots(populatedKeys, installedOnly)
    }
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun keyAtY(y: Float): Pair<String, String> {
        val clamped = y.coerceIn(0f, (railHeightPx - 1).coerceAtLeast(0).toFloat())
        val idx = ((clamped / railHeightPx.coerceAtLeast(1)) * slots.size)
            .toInt()
            .coerceIn(0, slots.lastIndex)
        val raw = slots[idx]
        val resolved = RailResolver.resolvePopulatedKey(raw, populatedKeys)
        return raw to resolved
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
                    val (downRaw, downResolved) = keyAtY(down.position.y)
                    var lastResolved = downResolved
                    onScrubChanged(ScrubState(active = true, resolvedKey = downResolved, rawKey = downRaw))
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            onScrubChanged(ScrubState(active = false))
                            onCommitKey(lastResolved)
                            break
                        }
                        val (raw, resolved) = keyAtY(change.position.y)
                        lastResolved = resolved
                        onScrubChanged(ScrubState(active = true, resolvedKey = resolved, rawKey = raw))
                        change.consume()
                    }
                }
            }
    ) {
        slots.forEach { slot ->
            val isHome = slot == RailResolver.HOME_KEY
            val isEmpty = !isHome && slot !in populatedKeys
            val isSelected = if (scrubState.active) {
                scrubState.resolvedKey == slot
            } else {
                (isHome && activeLetterKey == null) || (!isHome && activeLetterKey == slot)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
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
                        isHome -> 12.sp
                        installedOnly -> 11.sp
                        isEmpty -> 9.sp
                        else -> 10.sp
                    },
                    fontWeight = if (isEmpty && !isSelected) FontWeight.Normal else FontWeight.Bold,
                    maxLines = 1
                )
            }
            if (isHome) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SlateColors.Ink)
                )
            }
        }
    }
}
