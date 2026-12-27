package com.inkylauncher.ui.components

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
import com.inkylauncher.data.AppEntry
import com.inkylauncher.data.AvailableAndroidWidget
import com.inkylauncher.data.IconPackInfo
import com.inkylauncher.data.LauncherSettings
import com.inkylauncher.domain.BuiltInWidgetKind
import com.inkylauncher.domain.WidgetSlot
import com.inkylauncher.ui.theme.InkyColors

sealed interface LauncherModal {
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
    onSelectWidgetSlot: (Int) -> Unit,
    onToggleInstalledOnly: (Boolean) -> Unit,
    onToggleLeftHanded: (Boolean) -> Unit,
    onToggleVolumeAudioRelease: (Boolean) -> Unit,
    onToggleShowAppIcons: (Boolean) -> Unit,
    onChangeFontSizeSp: (Int) -> Unit,
    onOpenDeviceSpike: () -> Unit,
    onOpenDefaultHomePicker: () -> Unit,
    onFullRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(InkyColors.Paper)
            .systemBarsPadding()
            .imePadding()
    ) {
        when (modal) {
            is LauncherModal.ManageWidgets -> {
                ModalHeader("Manage Widgets (${settings.widgetSlots.size})", onDismiss)
                InkySolidButton(
                    "+ Add Widget",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    onClick = onOpenAddWidgetPicker
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))

                if (settings.widgetSlots.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("No widgets configured", color = InkyColors.InkMuted, fontSize = 14.sp)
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectWidgetSlot(idx) }
                                        .padding(vertical = 2.dp)
                                ) {
                                    Text(
                                        text = slot.label,
                                        color = InkyColors.Ink,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Text(
                                        if (slot is WidgetSlot.BuiltIn) "Built-in" else "Android",
                                        color = InkyColors.InkMuted,
                                        fontSize = 13.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (idx > 0) {
                                        InkyOutlinedButton("↑", Modifier.width(44.dp)) { onMoveWidgetSlot(slot.slotId, -1) }
                                    } else Spacer(Modifier.width(44.dp))
                                    if (idx < settings.widgetSlots.lastIndex) {
                                        InkyOutlinedButton("↓", Modifier.width(44.dp)) { onMoveWidgetSlot(slot.slotId, 1) }
                                    } else Spacer(Modifier.width(44.dp))
                                    if (slot is WidgetSlot.AppWidget) {
                                        InkyOutlinedButton(slot.renderMode.label, Modifier.weight(1f)) {
                                            onCycleWidgetRenderMode(slot.appWidgetId)
                                        }
                                    } else Spacer(Modifier.weight(1f))
                                    InkyOutlinedButton("Remove") { onRemoveWidgetSlot(slot) }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
                        }
                    }
                }
            }

            is LauncherModal.AddWidget -> {
                var query by remember { mutableStateOf("") }
                val existingBuiltIns = settings.widgetSlots.filterIsInstance<WidgetSlot.BuiltIn>().map { it.kind }.toSet()
                val descriptions = mapOf(
                    BuiltInWidgetKind.DESK_CLOCK to "Time and current weather",
                    BuiltInWidgetKind.NEXT_SIX_HOURS to "Time and hourly weather forecast"
                )
                val missingBuiltIns = BuiltInWidgetKind.entries.filter { kind ->
                    kind !in existingBuiltIns && (
                        kind.defaultLabel.contains(query.trim(), ignoreCase = true) ||
                            descriptions[kind].orEmpty().contains(query.trim(), ignoreCase = true)
                        )
                }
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
                        .border(1.dp, InkyColors.Ink, RoundedCornerShape(2.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (query.isEmpty()) {
                        Text("Filter widgets", color = InkyColors.InkMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(InkyColors.Ink),
                        textStyle = TextStyle(color = InkyColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (missingBuiltIns.isNotEmpty()) {
                        item(key = "header_builtin") {
                            Text(
                                text = "Built-in widgets",
                                color = InkyColors.InkMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        items(missingBuiltIns, key = { "builtin_${it.id}" }) { kind ->
                            IconPackOptionRow(
                                title = kind.defaultLabel,
                                subtitle = descriptions[kind].orEmpty(),
                                selected = false,
                                onClick = { onAddBuiltInWidget(kind) }
                            )
                        }
                    }

                    item(key = "header_android") {
                        Text(
                            text = "Android widgets (${filteredAndroid.size}) · may ghost on e-ink",
                            color = InkyColors.InkMuted,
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
                    color = InkyColors.InkMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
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
                    color = InkyColors.InkMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    items(allApps, key = { it.componentKey }) { app ->
                        val isFav = app.packageName in favoritePackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .background(if (isFav) InkyColors.Ink else InkyColors.Paper)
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
                                color = if (isFav) InkyColors.Paper else InkyColors.Ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isFav) "★" else "☆",
                                color = if (isFav) InkyColors.Paper else InkyColors.InkMuted,
                                fontSize = 17.sp,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
                    }
                }
            }

            is LauncherModal.Settings -> {
                val activePackLabel = availableIconPacks
                    .firstOrNull { it.packageName == settings.iconPackPackage }
                    ?.label
                    ?: if (settings.iconPackPackage != null) settings.iconPackPackage else "System (Monochrome)"

                ModalHeader("Inky Settings", onDismiss)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkyOutlinedButton("Widgets", onClick = onOpenWidgetManager)
                        InkyOutlinedButton("Favorites", onClick = onOpenFavoritesPicker)
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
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
                                Text("Icon pack", color = InkyColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(activePackLabel, color = InkyColors.InkMuted, fontSize = 13.sp)
                            }
                            InkyOutlinedButton("Choose", onClick = onOpenIconPackPicker)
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
                            Text("App list text size", color = InkyColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Aa", color = InkyColors.Ink, fontSize = settings.listFontSizeSp.sp)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InkyOutlinedButton("−") {
                                onChangeFontSizeSp((settings.listFontSizeSp - 2).coerceAtLeast(16))
                            }
                            Text(
                                text = "${settings.listFontSizeSp} sp",
                                color = InkyColors.Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            InkyOutlinedButton("+") {
                                onChangeFontSizeSp((settings.listFontSizeSp + 2).coerceAtMost(28))
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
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
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
                    Text(
                        text = "Missing an app? Unfreeze it in BOOX App Management.",
                        color = InkyColors.InkMuted,
                        fontSize = 13.sp
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkyOutlinedButton("Default Home", onClick = onOpenDefaultHomePicker)
                        InkyOutlinedButton("Device Spike", onClick = onOpenDeviceSpike)
                        InkyOutlinedButton("GC16 Refresh", onClick = onFullRefresh)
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
        Text(title, modifier = Modifier.weight(1f), color = InkyColors.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        InkyOutlinedButton("Close", onClick = onClose)
    }
    Box(Modifier.fillMaxWidth().height(1.5.dp).background(InkyColors.Ink))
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
            Text(title, color = InkyColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) Text(subtitle, color = InkyColors.InkMuted, fontSize = 13.sp)
        }
        Box(
            modifier = Modifier
                .border(1.dp, InkyColors.Ink, RoundedCornerShape(2.dp))
                .background(if (checked) InkyColors.Ink else InkyColors.Paper, RoundedCornerShape(2.dp))
                .width(56.dp)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) InkyColors.Paper else InkyColors.Ink,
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
            .background(if (selected) InkyColors.Ink else InkyColors.Paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = if (selected) InkyColors.Paper else InkyColors.Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) Text(
                text = subtitle,
                color = if (selected) InkyColors.Paper else InkyColors.InkMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (selected) "✓" else "",
            color = if (selected) InkyColors.Paper else InkyColors.Ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(InkyColors.RuleSoft))
}
