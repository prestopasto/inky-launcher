package com.slatelauncher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.data.AppEntry
import com.slatelauncher.ui.theme.SlateColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThumbZone(
    activeLetterKey: String?,
    favoriteApps: List<AppEntry>,
    favoritePackages: Set<String>,
    letterApps: List<AppEntry>,
    focusIndex: Int,
    statusBanner: String?,
    onLaunchApp: (AppEntry) -> Unit,
    onToggleFavorite: (AppEntry) -> Unit,
    onOpenFavoritesPicker: () -> Unit
) {
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
    ) {
        if (activeLetterKey == null) {
            if (favoriteApps.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "No favorites yet",
                        color = SlateColors.Ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Long-press any app in A–Z to add it to ★, or pick them now.",
                        color = SlateColors.InkMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    SlateOutlinedButton("Pick Favorites", onClick = onOpenFavoritesPicker)
                }
            } else {
                // Alphabetical bottom-aligned favorites list
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    itemsIndexed(favoriteApps, key = { _, app -> app.componentKey }) { idx, app ->
                        val focused = idx == focusIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .background(
                                    color = if (focused) SlateColors.Ink else SlateColors.Paper,
                                    shape = RoundedCornerShape(5.dp)
                                )
                                .combinedClickable(
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFavorite(app)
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
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < favoriteApps.lastIndex) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
                        }
                    }
                }
            }
        } else {
            // Clean bottom-aligned app list (live-updated as you scrub the thumb rail)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                itemsIndexed(letterApps, key = { _, app -> app.componentKey }) { idx, app ->
                    val focused = idx == focusIndex
                    val isFav = app.packageName in favoritePackages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .background(if (focused) SlateColors.Ink else SlateColors.Paper)
                            .combinedClickable(
                                onClick = { onLaunchApp(app) },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleFavorite(app)
                                }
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
                        if (isFav) {
                            Text(
                                text = "★",
                                color = if (focused) SlateColors.Paper else SlateColors.Ink,
                                fontSize = 15.sp,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                    }
                    if (idx < letterApps.lastIndex) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
                    }
                }
            }
        }

        // High-contrast 1-bit confirmation banner at top of ThumbZone (never obscures bottom rows)
        if (!statusBanner.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .background(SlateColors.Ink, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = statusBanner,
                    color = SlateColors.Paper,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
