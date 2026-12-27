package com.slatelauncher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.data.AppEntry
import com.slatelauncher.data.AvailableAndroidWidget
import com.slatelauncher.data.IconPackInfo
import com.slatelauncher.data.LauncherSettings
import com.slatelauncher.domain.BuiltInWidgetKind
import com.slatelauncher.domain.WidgetSlot
import com.slatelauncher.ui.theme.SlateColors

sealed interface LauncherModal {
    data object Search : LauncherModal
    data object Settings : LauncherModal
    data object Favorites : LauncherModal
    data object IconPacks : LauncherModal
    data object ManageWidgets : LauncherModal
    data object AddWidget : LauncherModal
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModalSheetOverlay(
    modal: LauncherModal,
    allApps: List<AppEntry>,
    favoritePackages: Set<String>,
    availableIconPacks: List<IconPackInfo>,
    availableAndroidWidgets: List<AvailableAndroidWidget>,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onToggleFavorite: (AppEntry) -> Unit,
    onOpenFavoritesPicker: () -> Unit,
    onOpenIconPackPicker: () -> Unit,
    onSelectIconPack: (String?) -> Unit,
    onOpenWidgetManager: () -> Unit,
    onOpenAddWidgetPicker: () -> Unit,
    onAddBuiltInWidget: (BuiltInWidgetKind) -> Unit,
    onAddAndroidWidget: (AvailableAndroidWidget) -> Unit,
    onRemoveWidgetSlot: (WidgetSlot) -> Unit,
    onMoveWidgetSlot: (String, Int) -> Unit,
    onCycleWidgetRenderMode: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenQuickNote: () -> Unit,
    onToggleInstalledOnly: (Boolean) -> Unit,
    onToggleLeftHanded: (Boolean) -> Unit,
    onToggleVolumeAudioRelease: (Boolean) -> Unit,
    onToggleShowAppIcons: (Boolean) -> Unit,
    onChangeFontSizeSp: (Int) -> Unit,
    onOpenDeviceSpike: () -> Unit,
    onOpenDefaultHomePicker: () -> Unit,
    onOpenSlateSettings: () -> Unit,
    onFullRefresh: () -> Unit
) {
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
            .systemBarsPadding()
            .imePadding()
    ) {
        when (modal) {
            is LauncherModal.ManageWidgets -> {
                ModalHeader("Manage Widgets (${settings.widgetSlots.size})", onDismiss)
                SlateSolidButton(
                    "+ Add Widget",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    onClick = onOpenAddWidgetPicker
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))

                if (settings.widgetSlots.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("No widgets configured", color = SlateColors.InkMuted, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        items(settings.widgetSlots, key = { it.slotId }) { slot ->
                            val idx = settings.widgetSlots.indexOf(slot)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = slot.label,
                                        color = SlateColors.Ink,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Text(
                                        if (slot is WidgetSlot.BuiltIn) "Built-in" else "Android",
                                        color = SlateColors.InkMuted,
                                        fontSize = 13.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (idx > 0) {
                                        SlateOutlinedButton("↑", Modifier.width(44.dp)) { onMoveWidgetSlot(slot.slotId, -1) }
                                    } else Spacer(Modifier.width(44.dp))
                                    if (idx < settings.widgetSlots.lastIndex) {
                                        SlateOutlinedButton("↓", Modifier.width(44.dp)) { onMoveWidgetSlot(slot.slotId, 1) }
                                    } else Spacer(Modifier.width(44.dp))
                                    if (slot is WidgetSlot.AppWidget) {
                                        SlateOutlinedButton(slot.renderMode.label, Modifier.weight(1f)) {
                                            onCycleWidgetRenderMode(slot.appWidgetId)
                                        }
                                    } else Spacer(Modifier.weight(1f))
                                    SlateOutlinedButton("Remove") { onRemoveWidgetSlot(slot) }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                        }
                    }
                }
            }

            is LauncherModal.AddWidget -> {
                var query by remember { mutableStateOf("") }
                val existingBuiltIns = settings.widgetSlots.filterIsInstance<WidgetSlot.BuiltIn>().map { it.kind }.toSet()
                val missingBuiltIns = BuiltInWidgetKind.entries.filter { it !in existingBuiltIns }
                val filteredAndroid = remember(query, availableAndroidWidgets) {
                    val trimmed = query.trim()
                    if (trimmed.isEmpty()) availableAndroidWidgets
                    else availableAndroidWidgets.filter {
                        it.appLabel.contains(trimmed, ignoreCase = true) ||
                            it.widgetLabel.contains(trimmed, ignoreCase = true)
                    }
                }

                ModalHeader("Add Widget", onDismiss)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .border(1.dp, SlateColors.Ink, RoundedCornerShape(2.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (query.isEmpty()) {
                        Text("Filter Android widgets", color = SlateColors.InkMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(SlateColors.Ink),
                        textStyle = TextStyle(color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (missingBuiltIns.isNotEmpty() && query.isBlank()) {
                        item(key = "header_builtin") {
                            Text(
                                text = "Built-in widgets",
                                color = SlateColors.InkMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        items(missingBuiltIns, key = { "builtin_${it.id}" }) { kind ->
                            IconPackOptionRow(
                                title = kind.defaultLabel,
                                subtitle = "",
                                selected = false,
                                onClick = { onAddBuiltInWidget(kind) }
                            )
                        }
                    }

                    item(key = "header_android") {
                        Text(
                            text = "Android widgets (${filteredAndroid.size}) · may ghost on e-ink",
                            color = SlateColors.InkMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    items(
                        filteredAndroid,
                        key = { "${it.providerInfo.provider.flattenToShortString()}:${it.widgetLabel}" }
                    ) { w ->
                        IconPackOptionRow(
                            title = w.displayTitle,
                            subtitle = w.providerInfo.provider.packageName,
                            selected = false,
                            onClick = { onAddAndroidWidget(w) }
                        )
                    }
                }
            }

            is LauncherModal.IconPacks -> {
                ModalHeader("Icon Pack", onDismiss)
                Text(
                    text = "Choose an ADW, Nova or Inkline pack. Missing icons use monochrome system icons.",
                    color = SlateColors.InkMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    item(key = "system_default") {
                        val selected = settings.iconPackPackage == null
                        IconPackOptionRow(
                            title = "System (Monochrome)",
                            subtitle = "Built-in app icons with e-ink contrast boost",
                            selected = selected,
                            onClick = { onSelectIconPack(null) }
                        )
                    }
                    items(availableIconPacks, key = { it.packageName }) { pack ->
                        val selected = settings.iconPackPackage == pack.packageName
                        IconPackOptionRow(
                            title = pack.label,
                            subtitle = pack.packageName,
                            selected = selected,
                            onClick = { onSelectIconPack(pack.packageName) }
                        )
                    }
                }
            }

            is LauncherModal.Favorites -> {
                ModalHeader("Favorites (${favoritePackages.size})", onDismiss)
                Text(
                    text = "Tap an app to add or remove it.",
                    color = SlateColors.InkMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    items(allApps, key = { it.componentKey }) { app ->
                        val isFav = app.packageName in favoritePackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .background(if (isFav) SlateColors.Ink else SlateColors.Paper)
                                .clickable { onToggleFavorite(app) }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (settings.showAppIcons) {
                                AppIconBadge(entry = app, iconPackPackage = settings.iconPackPackage, onDarkBackground = isFav)
                                Spacer(Modifier.width(12.dp))
                            }
                            Text(
                                text = app.label,
                                color = if (isFav) SlateColors.Paper else SlateColors.Ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isFav) "★" else "☆",
                                color = if (isFav) SlateColors.Paper else SlateColors.InkMuted,
                                fontSize = 17.sp,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                    }
                }
            }

            is LauncherModal.Search -> {
                var query by remember { mutableStateOf("") }
                ModalHeader("Search Apps", onDismiss)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .border(1.dp, SlateColors.Ink, RoundedCornerShape(2.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (query.isEmpty()) {
                        Text("App name · Long-press to favorite", color = SlateColors.InkMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(SlateColors.Ink),
                        textStyle = TextStyle(color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val matches = remember(query, allApps) {
                    val trimmed = query.trim()
                    if (trimmed.isEmpty()) allApps.take(8)
                    else allApps.filter { it.label.contains(trimmed, ignoreCase = true) }.take(10)
                }

                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (matches.isEmpty()) {
                        item { Text("No matching apps", Modifier.padding(16.dp), color = SlateColors.InkMuted) }
                    }
                    items(matches, key = { it.componentKey }) { app ->
                        val isFav = app.packageName in favoritePackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .combinedClickable(
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFavorite(app)
                                    }
                                )
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (settings.showAppIcons) {
                                AppIconBadge(entry = app, iconPackPackage = settings.iconPackPackage)
                                Spacer(Modifier.width(12.dp))
                            }
                            Text(
                                text = app.label,
                                color = SlateColors.Ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isFav) "★" else app.bucketKey,
                                color = if (isFav) SlateColors.Ink else SlateColors.InkMuted,
                                fontSize = if (isFav) 16.sp else 12.sp
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SlateOutlinedButton("Favorites", onClick = onOpenFavoritesPicker)
                    SlateOutlinedButton("Settings", onClick = onOpenSlateSettings)
                    SlateOutlinedButton("GC16", onClick = onFullRefresh)
                }
            }

            is LauncherModal.Settings -> {
                val activePackLabel = availableIconPacks
                    .firstOrNull { it.packageName == settings.iconPackPackage }
                    ?.label
                    ?: if (settings.iconPackPackage != null) settings.iconPackPackage else "System (Monochrome)"

                ModalHeader("Slate Settings", onDismiss)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SlateOutlinedButton("Widgets", onClick = onOpenWidgetManager)
                        SlateOutlinedButton("Favorites", onClick = onOpenFavoritesPicker)
                        SlateOutlinedButton("Search", onClick = onOpenSearch)
                        SlateOutlinedButton("Note", onClick = onOpenQuickNote)
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                    SettingToggleRow(
                        title = "Show app icons",
                        subtitle = "",
                        checked = settings.showAppIcons,
                        onToggle = { onToggleShowAppIcons(!settings.showAppIcons) }
                    )
                    if (settings.showAppIcons) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenIconPackPicker() }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Icon pack", color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(activePackLabel, color = SlateColors.InkMuted, fontSize = 13.sp)
                            }
                            SlateOutlinedButton("Choose", onClick = onOpenIconPackPicker)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("App list text size", color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Aa", color = SlateColors.Ink, fontSize = settings.listFontSizeSp.sp)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SlateOutlinedButton("−") {
                                onChangeFontSizeSp((settings.listFontSizeSp - 2).coerceAtLeast(16))
                            }
                            Text(
                                text = "${settings.listFontSizeSp} sp",
                                color = SlateColors.Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            SlateOutlinedButton("+") {
                                onChangeFontSizeSp((settings.listFontSizeSp + 2).coerceAtMost(28))
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                    SettingToggleRow(
                        title = "Installed-only rail",
                        subtitle = "Hide empty letters for taller touch targets",
                        checked = settings.installedOnlyRail,
                        onToggle = { onToggleInstalledOnly(!settings.installedOnlyRail) }
                    )
                    SettingToggleRow(
                        title = "Left-handed rail",
                        subtitle = "Move A–Z to the left edge",
                        checked = settings.leftHanded,
                        onToggle = { onToggleLeftHanded(!settings.leftHanded) }
                    )
                    SettingToggleRow(
                        title = "Volume keys for audio",
                        subtitle = "Adjust volume while media plays",
                        checked = settings.releaseVolumeOnAudio,
                        onToggle = { onToggleVolumeAudioRelease(!settings.releaseVolumeOnAudio) }
                    )
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
                    Text(
                        text = "Missing an app? Unfreeze it in BOOX App Management.",
                        color = SlateColors.InkMuted,
                        fontSize = 13.sp
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SlateOutlinedButton("Default Home", onClick = onOpenDefaultHomePicker)
                        SlateOutlinedButton("Device Spike", onClick = onOpenDeviceSpike)
                        SlateOutlinedButton("GC16 Refresh", onClick = onFullRefresh)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModalHeader(title: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f), color = SlateColors.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        SlateOutlinedButton("Close", onClick = onClose)
    }
    Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) Text(subtitle, color = SlateColors.InkMuted, fontSize = 13.sp)
        }
        Box(
            modifier = Modifier
                .border(1.dp, SlateColors.Ink, RoundedCornerShape(2.dp))
                .background(if (checked) SlateColors.Ink else SlateColors.Paper, RoundedCornerShape(2.dp))
                .width(56.dp)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) SlateColors.Paper else SlateColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun IconPackOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) SlateColors.Ink else SlateColors.Paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = if (selected) SlateColors.Paper else SlateColors.Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) Text(
                text = subtitle,
                color = if (selected) SlateColors.Paper else SlateColors.InkMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (selected) "✓" else "",
            color = if (selected) SlateColors.Paper else SlateColors.Ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(SlateColors.RuleSoft))
}
