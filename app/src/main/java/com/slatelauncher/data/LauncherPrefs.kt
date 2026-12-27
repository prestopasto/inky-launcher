package com.slatelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.slatelauncher.domain.WidgetRenderMode
import com.slatelauncher.domain.WidgetSlot
import com.slatelauncher.domain.WidgetStackCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.slateDataStore by preferencesDataStore(name = "slate_launcher_prefs")

data class QuickTask(
    val id: Long,
    val title: String,
    val done: Boolean
)

data class LauncherSettings(
    val installedOnlyRail: Boolean = false,
    val leftHanded: Boolean = false,
    val ignoreLeadingThe: Boolean = true,
    val releaseVolumeOnAudio: Boolean = true,
    val showAppIcons: Boolean = true,
    val listFontSizeSp: Int = 20,
    val pinnedPackages: List<String> = emptyList(),
    val recentPackages: List<String> = emptyList(),
    val lastReadingPackage: String? = null,
    val iconPackPackage: String? = null,
    val widgetSlots: List<WidgetSlot> = WidgetStackCodec.defaultSlots(),
    val tasks: List<QuickTask> = defaultTasks()
) {
    companion object {
        fun defaultTasks() = listOf(
            QuickTask(1L, "Test default launcher persistence", false),
            QuickTask(2L, "Map left key to Slate Quick Note", false)
        )
    }
}

class LauncherPrefs(private val context: Context) {
    private object Keys {
        val INSTALLED_ONLY_RAIL = booleanPreferencesKey("installed_only_rail")
        val LEFT_HANDED = booleanPreferencesKey("left_handed")
        val IGNORE_LEADING_THE = booleanPreferencesKey("ignore_leading_the")
        val RELEASE_VOLUME_ON_AUDIO = booleanPreferencesKey("release_volume_on_audio")
        val SHOW_APP_ICONS = booleanPreferencesKey("show_app_icons")
        val LIST_FONT_SIZE_SP = intPreferencesKey("list_font_size_sp")
        val PINNED_PACKAGES = stringPreferencesKey("pinned_packages")
        val RECENT_PACKAGES = stringPreferencesKey("recent_packages")
        val LAST_READING_PACKAGE = stringPreferencesKey("last_reading_package")
        val ICON_PACK_PACKAGE = stringPreferencesKey("icon_pack_package")
        val WIDGET_SLOTS = stringPreferencesKey("widget_slots")
        val TASKS = stringPreferencesKey("tasks")
    }

    val settings: Flow<LauncherSettings> = context.slateDataStore.data.map { prefs ->
        LauncherSettings(
            installedOnlyRail = prefs[Keys.INSTALLED_ONLY_RAIL] ?: false,
            leftHanded = prefs[Keys.LEFT_HANDED] ?: false,
            ignoreLeadingThe = prefs[Keys.IGNORE_LEADING_THE] ?: true,
            releaseVolumeOnAudio = prefs[Keys.RELEASE_VOLUME_ON_AUDIO] ?: true,
            showAppIcons = prefs[Keys.SHOW_APP_ICONS] ?: true,
            listFontSizeSp = (prefs[Keys.LIST_FONT_SIZE_SP] ?: 20).coerceIn(16, 28),
            pinnedPackages = decodeList(prefs[Keys.PINNED_PACKAGES]),
            recentPackages = decodeList(prefs[Keys.RECENT_PACKAGES]),
            lastReadingPackage = prefs[Keys.LAST_READING_PACKAGE],
            iconPackPackage = prefs[Keys.ICON_PACK_PACKAGE]?.takeIf { it.isNotBlank() },
            widgetSlots = WidgetStackCodec.decode(prefs[Keys.WIDGET_SLOTS]),
            tasks = prefs[Keys.TASKS]?.let(::decodeTasks) ?: LauncherSettings.defaultTasks()
        )
    }

    suspend fun setInstalledOnlyRail(enabled: Boolean) {
        context.slateDataStore.edit { it[Keys.INSTALLED_ONLY_RAIL] = enabled }
    }

    suspend fun setLeftHanded(enabled: Boolean) {
        context.slateDataStore.edit { it[Keys.LEFT_HANDED] = enabled }
    }

    suspend fun setIgnoreLeadingThe(enabled: Boolean) {
        context.slateDataStore.edit { it[Keys.IGNORE_LEADING_THE] = enabled }
    }

    suspend fun setReleaseVolumeOnAudio(enabled: Boolean) {
        context.slateDataStore.edit { it[Keys.RELEASE_VOLUME_ON_AUDIO] = enabled }
    }

    suspend fun setShowAppIcons(enabled: Boolean) {
        context.slateDataStore.edit { it[Keys.SHOW_APP_ICONS] = enabled }
    }

    suspend fun setListFontSizeSp(sizeSp: Int) {
        context.slateDataStore.edit { it[Keys.LIST_FONT_SIZE_SP] = sizeSp.coerceIn(16, 28) }
    }

    suspend fun setIconPackPackage(packageName: String?) {
        context.slateDataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) {
                prefs.remove(Keys.ICON_PACK_PACKAGE)
            } else {
                prefs[Keys.ICON_PACK_PACKAGE] = packageName
            }
        }
    }

    suspend fun addWidgetSlot(slot: WidgetSlot) {
        context.slateDataStore.edit { prefs ->
            val current = WidgetStackCodec.decode(prefs[Keys.WIDGET_SLOTS]).toMutableList()
            if (current.none { it.slotId == slot.slotId }) {
                current.add(slot)
                prefs[Keys.WIDGET_SLOTS] = WidgetStackCodec.encode(current)
            }
        }
    }

    suspend fun removeWidgetSlot(slotId: String) {
        context.slateDataStore.edit { prefs ->
            val current = WidgetStackCodec.decode(prefs[Keys.WIDGET_SLOTS]).filterNot { it.slotId == slotId }
            prefs[Keys.WIDGET_SLOTS] = WidgetStackCodec.encode(current)
        }
    }

    suspend fun moveWidgetSlot(slotId: String, delta: Int) {
        context.slateDataStore.edit { prefs ->
            val current = WidgetStackCodec.decode(prefs[Keys.WIDGET_SLOTS]).toMutableList()
            val idx = current.indexOfFirst { it.slotId == slotId }
            val target = idx + delta
            if (idx >= 0 && target in current.indices) {
                val item = current.removeAt(idx)
                current.add(target, item)
                prefs[Keys.WIDGET_SLOTS] = WidgetStackCodec.encode(current)
            }
        }
    }

    suspend fun cycleWidgetRenderMode(appWidgetId: Int) {
        context.slateDataStore.edit { prefs ->
            val updated = WidgetStackCodec.decode(prefs[Keys.WIDGET_SLOTS]).map { slot ->
                if (slot is WidgetSlot.AppWidget && slot.appWidgetId == appWidgetId) {
                    slot.copy(renderMode = slot.renderMode.next())
                } else slot
            }
            prefs[Keys.WIDGET_SLOTS] = WidgetStackCodec.encode(updated)
        }
    }

    /**
     * Toggles [packageName] in favorites. Returns true if added, false if removed.
     */
    suspend fun togglePin(packageName: String): Boolean {
        var added = false
        context.slateDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.PINNED_PACKAGES]).toMutableList()
            if (packageName in current) {
                current.remove(packageName)
                added = false
            } else {
                current.add(packageName)
                added = true
            }
            prefs[Keys.PINNED_PACKAGES] = encodeList(current)
        }
        return added
    }

    suspend fun recordLaunch(packageName: String, isReadingApp: Boolean) {
        context.slateDataStore.edit { prefs ->
            val recent = decodeList(prefs[Keys.RECENT_PACKAGES]).filterNot { it == packageName }
            prefs[Keys.RECENT_PACKAGES] = encodeList((listOf(packageName) + recent).take(6))
            if (isReadingApp) {
                prefs[Keys.LAST_READING_PACKAGE] = packageName
            }
        }
    }

    suspend fun toggleTask(taskId: Long) {
        context.slateDataStore.edit { prefs ->
            val current = prefs[Keys.TASKS]?.let(::decodeTasks) ?: LauncherSettings.defaultTasks()
            val updated = current.map { if (it.id == taskId) it.copy(done = !it.done) else it }
            prefs[Keys.TASKS] = encodeTasks(updated)
        }
    }

    private fun encodeList(list: List<String>): String = list.joinToString("\n")
    private fun decodeList(raw: String?): List<String> =
        raw?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    private fun encodeTasks(tasks: List<QuickTask>): String =
        tasks.joinToString("\n") { "${it.id}|${if (it.done) 1 else 0}|${it.title.replace("\n", " ")}" }

    private fun decodeTasks(raw: String): List<QuickTask> {
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("|", limit = 3)
            if (parts.size == 3) {
                QuickTask(
                    id = parts[0].toLongOrNull() ?: return@mapNotNull null,
                    done = parts[1] == "1",
                    title = parts[2]
                )
            } else null
        }
    }
}
