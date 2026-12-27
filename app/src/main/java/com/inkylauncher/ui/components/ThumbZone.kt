package com.inkylauncher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkylauncher.data.AppEntry
import com.inkylauncher.data.AppIconCache
import com.inkylauncher.data.rememberAppIcon
import com.inkylauncher.domain.RailResolver
import com.inkylauncher.ui.theme.InkyColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThumbZone(
    activeRailKey: String,
    favoriteApps: List<AppEntry>,
    recentApps: List<AppEntry>,
    favoritePackages: Set<String>,
    letterApps: List<AppEntry>,
    iconPackPackage: String?,
    showAppIcons: Boolean,
    listFontSizeSp: Int,
    focusIndex: Int,
    statusBanner: String?,
    onLaunchApp: (AppEntry) -> Unit,
    onOpenAppActions: (AppEntry) -> Unit,
    onOpenFavoritesPicker: () -> Unit
) {
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(InkyColors.Paper)
    ) {
        when (activeRailKey) {
            RailResolver.HOME_KEY -> {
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
                            color = InkyColors.Ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Long-press an app in A–Z to add it here.",
                            color = InkyColors.InkMuted,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        InkyOutlinedButton("Pick Favorites", onClick = onOpenFavoritesPicker)
                    }
                } else {
                    AppListColumn(
                        sectionKey = activeRailKey,
                        apps = favoriteApps,
                        favoritePackages = emptySet(),
                        iconPackPackage = iconPackPackage,
                        showAppIcons = showAppIcons,
                        listFontSizeSp = listFontSizeSp,
                        focusIndex = focusIndex,
                        onLaunchApp = onLaunchApp,
                        onLongPressApp = { app ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenAppActions(app)
                        }
                    )
                }
            }

            RailResolver.RECENT_KEY -> {
                if (recentApps.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "No recent apps yet",
                            color = InkyColors.Ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Open an app to see it here.",
                            color = InkyColors.InkMuted,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    AppListColumn(
                        sectionKey = activeRailKey,
                        apps = recentApps,
                        favoritePackages = favoritePackages,
                        iconPackPackage = iconPackPackage,
                        showAppIcons = showAppIcons,
                        listFontSizeSp = listFontSizeSp,
                        focusIndex = focusIndex,
                        onLaunchApp = onLaunchApp,
                        onLongPressApp = { app ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenAppActions(app)
                        }
                    )
                }
            }

            else -> {
                AppListColumn(
                    sectionKey = activeRailKey,
                    apps = letterApps,
                    favoritePackages = favoritePackages,
                    iconPackPackage = iconPackPackage,
                    showAppIcons = showAppIcons,
                    listFontSizeSp = listFontSizeSp,
                    focusIndex = focusIndex,
                    onLaunchApp = onLaunchApp,
                    onLongPressApp = { app ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenAppActions(app)
                    }
                )
            }
        }

        // High-contrast 1-bit confirmation banner at top of ThumbZone (never obscures bottom rows)
        if (!statusBanner.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .background(InkyColors.Ink, RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = statusBanner,
                    color = InkyColors.Paper,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppListColumn(
    sectionKey: String,
    apps: List<AppEntry>,
    favoritePackages: Set<String>,
    iconPackPackage: String?,
    showAppIcons: Boolean,
    listFontSizeSp: Int,
    focusIndex: Int,
    onLaunchApp: (AppEntry) -> Unit,
    onLongPressApp: (AppEntry) -> Unit
) {
    val rowHeight = (listFontSizeSp * 3f).dp.coerceAtLeast(48.dp)
    val badgeSize = (listFontSizeSp * 1.6f).dp.coerceIn(28.dp, 42.dp)
    val listState = remember(sectionKey) { LazyListState() }

    LaunchedEffect(sectionKey, focusIndex, apps.size) {
        if (focusIndex in apps.indices) {
            val layoutInfo = listState.layoutInfo
            val fullyVisible = layoutInfo.visibleItemsInfo.any { item ->
                item.index == focusIndex &&
                    item.offset >= layoutInfo.viewportStartOffset &&
                    item.offset + item.size <= layoutInfo.viewportEndOffset
            }
            if (!fullyVisible) {
                listState.scrollToItem(focusIndex)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        itemsIndexed(apps, key = { _, app -> app.componentKey }) { idx, app ->
            val focused = idx == focusIndex
            val showStar = app.packageName in favoritePackages
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .background(
                        color = if (focused) InkyColors.Ink else InkyColors.Paper,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .combinedClickable(
                        onClick = { onLaunchApp(app) },
                        onLongClick = { onLongPressApp(app) }
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showAppIcons) {
                    AppIconBadge(
                        entry = app,
                        iconPackPackage = iconPackPackage,
                        badgeSize = badgeSize,
                        onDarkBackground = focused
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    text = app.label,
                    color = if (focused) InkyColors.Paper else InkyColors.Ink,
                    fontSize = listFontSizeSp.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (showStar) {
                    Text(
                        text = "★",
                        color = if (focused) InkyColors.Paper else InkyColors.Ink,
                        fontSize = (listFontSizeSp - 2).coerceAtLeast(14).sp,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }
            if (idx < apps.lastIndex) {
                Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
            }
        }
    }
}

@Composable
fun AppIconBadge(
    entry: AppEntry,
    iconPackPackage: String? = null,
    badgeSize: androidx.compose.ui.unit.Dp = 34.dp,
    onDarkBackground: Boolean = false
) {
    val loaded = rememberAppIcon(entry, iconPackPackage)
    val badgeShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .size(badgeSize)
            .background(InkyColors.Paper, badgeShape)
            .then(
                if (onDarkBackground) Modifier.border(1.dp, InkyColors.Paper, badgeShape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (loaded != null) {
            Image(
                bitmap = loaded.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (loaded.fromIconPack) null else AppIconCache.einkMonochromeFilter,
                modifier = Modifier.size(badgeSize - 4.dp)
            )
        } else {
            Text(
                text = entry.bucketKey,
                color = InkyColors.InkMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
