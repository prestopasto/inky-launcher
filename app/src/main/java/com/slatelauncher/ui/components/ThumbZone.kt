package com.slatelauncher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    pinnedApps: List<AppEntry>,
    covers: Map<String, List<String>>,
    letterApps: List<AppEntry>,
    focusIndex: Int,
    onLaunchApp: (AppEntry) -> Unit,
    onOpenCover: (AppEntry) -> Unit,
    onTogglePin: (AppEntry) -> Unit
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
            // Clean bottom-aligned app list (live-updated as you scrub the thumb rail)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                letterApps.forEachIndexed { idx, app ->
                    val focused = idx == focusIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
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
                    if (idx < letterApps.lastIndex) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
                    }
                }
            }
        }
    }
}
