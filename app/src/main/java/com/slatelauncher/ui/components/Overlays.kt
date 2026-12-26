package com.slatelauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.data.AppEntry
import com.slatelauncher.data.LauncherSettings
import com.slatelauncher.domain.RailResolver
import com.slatelauncher.ui.theme.SlateColors
import kotlinx.coroutines.delay

/**
 * Fixed-position e-ink loupe rendered inside its own Android View host so fast EPD refresh
 * applies only to this rectangle without leaving vertical ghost trails.
 */
@Composable
fun FixedLoupe(
    scrubState: ScrubState,
    previewApps: List<AppEntry>
) {
    if (!scrubState.active) return

    var showDwellPreview by remember(scrubState.resolvedKey) { mutableStateOf(false) }
    LaunchedEffect(scrubState.resolvedKey) {
        showDwellPreview = false
        if (scrubState.resolvedKey != RailResolver.HOME_KEY) {
            delay(150)
            showDwellPreview = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, SlateColors.Ink, RoundedCornerShape(6.dp))
            .background(SlateColors.Ink, RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = if (scrubState.resolvedKey == RailResolver.HOME_KEY) "★ Home" else scrubState.resolvedKey,
                color = SlateColors.Paper,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    scrubState.resolvedKey == RailResolver.HOME_KEY -> "Pinned apps"
                    scrubState.rawKey != scrubState.resolvedKey -> "Expanded from ${scrubState.rawKey}"
                    else -> "Release to open"
                },
                color = SlateColors.Paper,
                fontSize = 11.sp
            )
        }

        if (showDwellPreview && previewApps.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${scrubState.resolvedKey} · ${previewApps.take(5).joinToString(", ") { it.label }}",
                color = SlateColors.Paper,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BottomDock(
    activeModal: LauncherModal?,
    onSearch: () -> Unit,
    onRecent: () -> Unit,
    onQuickNote: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(SlateColors.Paper)) {
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            DockCell("Search", active = activeModal is LauncherModal.Search, onClick = onSearch, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(SlateColors.Ink))
            DockCell("Recent", active = activeModal is LauncherModal.Recent, onClick = onRecent, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(SlateColors.Ink))
            DockCell("Quick Note", active = false, onClick = onQuickNote, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DockCell(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (active) SlateColors.Ink else SlateColors.Paper)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) SlateColors.Paper else SlateColors.Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

sealed interface LauncherModal {
    data class Cover(val primaryApp: AppEntry, val members: List<AppEntry>) : LauncherModal
    data object Search : LauncherModal
    data object Recent : LauncherModal
    data object Settings : LauncherModal
}

@Composable
fun ModalSheetOverlay(
    modal: LauncherModal,
    allApps: List<AppEntry>,
    recentApps: List<AppEntry>,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onToggleInstalledOnly: (Boolean) -> Unit,
    onToggleLeftHanded: (Boolean) -> Unit,
    onToggleVolumeAudioRelease: (Boolean) -> Unit,
    onOpenDeviceSpike: () -> Unit,
    onOpenDefaultHomePicker: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onFullRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
    ) {
        when (modal) {
            is LauncherModal.Cover -> {
                ModalHeader("${modal.primaryApp.label} Cover", onDismiss)
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    modal.members.forEach { app ->
                        ModalAppRow(app.label, "Launch") { onLaunchApp(app) }
                    }
                }
            }

            is LauncherModal.Recent -> {
                ModalHeader("Recent (frozen on Home)", onDismiss)
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (recentApps.isEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("Launch apps to populate Recent", color = SlateColors.InkMuted, fontSize = 14.sp)
                        }
                    } else {
                        recentApps.forEach { app ->
                            ModalAppRow(app.label, "Recent") { onLaunchApp(app) }
                        }
                    }
                }
            }

            is LauncherModal.Search -> {
                var query by remember { mutableStateOf("") }
                ModalHeader("Search & Launcher", onDismiss)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .border(1.5.dp, SlateColors.Ink, RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (query.isEmpty()) {
                        Text("Type an app name…", color = SlateColors.InkMuted, fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(SlateColors.Ink),
                        textStyle = TextStyle(color = SlateColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val matches = remember(query, allApps) {
                    val trimmed = query.trim()
                    if (trimmed.isEmpty()) allApps.take(6)
                    else allApps.filter { it.label.contains(trimmed, ignoreCase = true) }.take(7)
                }

                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    matches.forEach { app ->
                        ModalAppRow(app.label, app.bucketKey) { onLaunchApp(app) }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SlateOutlinedButton("Launcher Settings", onClick = { onOpenSystemSettings() })
                        SlateOutlinedButton("Device Spike", onClick = onOpenDeviceSpike)
                        SlateOutlinedButton("GC16", onClick = onFullRefresh)
                    }
                }
            }

            is LauncherModal.Settings -> {
                ModalHeader("Slate Settings", onDismiss)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingToggleRow(
                        title = "Installed-only rail",
                        subtitle = "Hide empty letters for taller touch targets",
                        checked = settings.installedOnlyRail,
                        onToggle = { onToggleInstalledOnly(!settings.installedOnlyRail) }
                    )
                    SettingToggleRow(
                        title = "Left-handed rail",
                        subtitle = "Move A–Z thumb rail to the left edge",
                        checked = settings.leftHanded,
                        onToggle = { onToggleLeftHanded(!settings.leftHanded) }
                    )
                    SettingToggleRow(
                        title = "Release Volume keys for audio",
                        subtitle = "Let Volume keys control volume while media plays",
                        checked = settings.releaseVolumeOnAudio,
                        onToggle = { onToggleVolumeAudioRelease(!settings.releaseVolumeOnAudio) }
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
                    Text(
                        text = "Missing an app? BOOX freezes unused apps by default, which hides them from third-party launchers. Unfreeze them in BOOX App Management.",
                        color = SlateColors.InkMuted,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        SlateOutlinedButton("Close", onClick = onClose)
    }
    Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))
}

@Composable
private fun ModalAppRow(label: String, trailing: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = SlateColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(trailing, color = SlateColors.InkMuted, fontSize = 12.sp)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(SlateColors.RuleSoft))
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
            Text(title, color = SlateColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = SlateColors.InkMuted, fontSize = 12.sp)
        }
        Box(
            modifier = Modifier
                .border(1.5.dp, SlateColors.Ink, RoundedCornerShape(4.dp))
                .background(if (checked) SlateColors.Ink else SlateColors.Paper, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) SlateColors.Paper else SlateColors.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
