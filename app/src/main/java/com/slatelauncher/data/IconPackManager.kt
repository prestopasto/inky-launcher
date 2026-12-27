package com.slatelauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat
import com.slatelauncher.domain.AppFilterMap
import com.slatelauncher.domain.AppFilterParser
import org.xmlpull.v1.XmlPullParser
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

data class IconPackInfo(
    val packageName: String,
    val label: String
)

class LoadedIconPack(
    val packageName: String,
    val resources: Resources,
    val filterMap: AppFilterMap
) {
    fun loadDrawable(entry: AppEntry): Drawable? {
        val day = LocalDate.now().dayOfMonth
        val drawableName = filterMap.resolveDrawable(entry.packageName, entry.activityName, day)
            ?: return null
        return loadNamedDrawable(drawableName)
    }

    fun loadDrawableForPackage(targetPackage: String): Drawable? {
        val day = LocalDate.now().dayOfMonth
        val drawableName = filterMap.resolveDrawable(targetPackage, "", day) ?: return null
        return loadNamedDrawable(drawableName)
    }

    private fun loadNamedDrawable(drawableName: String): Drawable? {
        val resId = resources.getIdentifier(drawableName, "drawable", packageName)
            .takeIf { it != 0 }
            ?: resources.getIdentifier(drawableName, "mipmap", packageName)
                .takeIf { it != 0 }
            ?: return null
        return runCatching { ResourcesCompat.getDrawable(resources, resId, null) }.getOrNull()
    }
}

/**
 * Discovers installed Android icon pack APKs (ADW / Nova / Apex / GO / Inkline)
 * and parses their `res/xml/appfilter.xml` or `assets/appfilter.xml`.
 */
object IconPackManager {
    private val THEME_ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme"
    )

    private val loadedPacks = ConcurrentHashMap<String, LoadedIconPack>()

    fun discoverIconPacks(context: Context): List<IconPackInfo> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, IconPackInfo>()

        for (action in THEME_ACTIONS) {
            val intent = Intent(action)
            val resolved = runCatching {
                pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            }.getOrDefault(emptyList())

            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || pkg in found) continue
                val label = runCatching {
                    ri.loadLabel(pm).toString().takeIf { it.isNotBlank() }
                }.getOrNull() ?: pkg
                found[pkg] = IconPackInfo(packageName = pkg, label = label)
            }
        }

        return found.values.sortedBy { it.label.lowercase() }
    }

    fun getLoadedPack(context: Context, packPackage: String?): LoadedIconPack? {
        if (packPackage.isNullOrBlank()) return null
        loadedPacks[packPackage]?.let { return it }

        val pm = context.packageManager
        val res = runCatching { pm.getResourcesForApplication(packPackage) }.getOrNull() ?: return null
        val map = loadAppFilter(res, packPackage)
        val loaded = LoadedIconPack(packPackage, res, map)
        loadedPacks[packPackage] = loaded
        return loaded
    }

    fun invalidatePack(packPackage: String? = null) {
        if (packPackage == null) loadedPacks.clear() else loadedPacks.remove(packPackage)
    }

    private fun loadAppFilter(res: Resources, packPackage: String): AppFilterMap {
        // 1. Prefer compiled res/xml/appfilter.xml
        val xmlId = res.getIdentifier("appfilter", "xml", packPackage)
        if (xmlId != 0) {
            runCatching {
                res.getXml(xmlId).use { parser ->
                    return parseCompiledXml(parser)
                }
            }
        }

        // 2. Fallback to assets/appfilter.xml
        runCatching {
            res.assets.open("appfilter.xml").bufferedReader().use { reader ->
                return AppFilterParser.parseXmlText(reader.readText())
            }
        }

        return AppFilterMap.EMPTY
    }

    private fun parseCompiledXml(parser: XmlPullParser): AppFilterMap {
        val byComponent = LinkedHashMap<String, String>()
        val byPackage = LinkedHashMap<String, String>()
        val calByComponent = LinkedHashMap<String, String>()
        val calByPackage = LinkedHashMap<String, String>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "item" -> {
                        val comp = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")?.trim().orEmpty()
                        val parsed = AppFilterParser.parseComponent(comp)
                        if (parsed != null && drawable.isNotEmpty()) {
                            if (parsed.fullActivityName != null) {
                                byComponent.putIfAbsent("${parsed.packageName}/${parsed.fullActivityName}", drawable)
                                byPackage.putIfAbsent(parsed.packageName, drawable)
                            } else {
                                byPackage[parsed.packageName] = drawable
                            }
                        }
                    }
                    "calendar" -> {
                        val comp = parser.getAttributeValue(null, "component")
                        val prefix = parser.getAttributeValue(null, "prefix")?.trim().orEmpty()
                        val parsed = AppFilterParser.parseComponent(comp)
                        if (parsed != null && prefix.isNotEmpty()) {
                            if (parsed.fullActivityName != null) {
                                calByComponent.putIfAbsent("${parsed.packageName}/${parsed.fullActivityName}", prefix)
                                calByPackage.putIfAbsent(parsed.packageName, prefix)
                            } else {
                                calByPackage[parsed.packageName] = prefix
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return AppFilterMap(
            byComponent = byComponent,
            byPackage = byPackage,
            calendarByComponent = calByComponent,
            calendarByPackage = calByPackage
        )
    }
}
