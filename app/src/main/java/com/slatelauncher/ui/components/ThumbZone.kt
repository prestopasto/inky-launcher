package com.slatelauncher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.data.AppEntry
import com.slatelauncher.domain.RailResolver
import com.slatelauncher.ui.theme.SlateColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThumbZone(
    activeLetterKey: String?,
    pinnedApps: List<AppEntry>,
    covers: Map<String, List<String>>,
    letterApps: List<AppEntry>,
    populatedKeys: Set<String>,
    focusIndex: Int,
    onLaunchApp: (AppEntry) -> Unit,
    onOpenCover: (AppEntry) -> Unit,
    onTogglePin: (AppEntry) -> Unit,
    onSelectLetterKey: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
    ) {
        if (activeLetterKey == null) {
            // Bottom-aligned pinned apps (zero idle focus highlight until hardware key pressed)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                pinnedApps.forEachIndexed { idx, app ->
                    val focused = idx == focusIndex
                    val hasCover = !covers[app.packageName].isNullOrEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .background(
                                color = if (focused) SlateColors.Ink else SlateColors.Paper,
                                shape = RoundedCornerShape(5.dp)
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .combinedClickable(
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = {
                                        if (hasCover) onOpenCover(app) else onTogglePin(app)
                                    }
                                )
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = app.label,
                                color = if (focused) SlateColors.Paper else SlateColors.Ink,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (hasCover) {
                            // Dedicated 48dp divided Cover touch zone
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(28.dp)
                                    .background(if (focused) SlateColors.Paper else SlateColors.RuleSoft)
                            )
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .fillMaxHeight()
                                    .clickable { onOpenCover(app) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "◢",
                                    color = if (focused) SlateColors.Paper else SlateColors.Ink,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        } else {
            // Bottom-aligned A–Z results with ‹ Prev | Next › populated-letter recovery
            val prevKey = RailResolver.neighborPopulated(activeLetterKey, populatedKeys, -1)
            val nextKey = RailResolver.neighborPopulated(activeLetterKey, populatedKeys, +1)

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(SlateColors.Ink, RoundedCornerShape(3.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeLetterKey,
                                color = SlateColors.Paper,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${letterApps.size} ${if (letterApps.size == 1) "app" else "apps"}",
                            color = SlateColors.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (prevKey != null) {
                            NeighborChip("‹ $prevKey") { onSelectLetterKey(prevKey) }
                        }
                        if (nextKey != null) {
                            NeighborChip("$nextKey ›") { onSelectLetterKey(nextKey) }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))

                // Up to 7 crisp bottom-aligned rows (no continuous scroll needed for single-letter buckets)
                letterApps.take(7).forEachIndexed { idx, app ->
                    val focused = idx == focusIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .background(if (focused) SlateColors.Ink else SlateColors.Paper)
                            .combinedClickable(
                                onClick = { onLaunchApp(app) },
                                onLongClick = { onTogglePin(app) }
                            )
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = app.label,
                            color = if (focused) SlateColors.Paper else SlateColors.Ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (idx < letterApps.take(7).lastIndex) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
                    }
                }
            }
        }
    }
}

@Composable
private fun NeighborChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .border(1.5.dp, SlateColors.Ink, RoundedCornerShape(3.dp))
            .background(SlateColors.Paper, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = SlateColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
