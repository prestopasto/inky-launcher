package com.slatelauncher.domain

/**
 * Pure Kotlin parser & lookup table for Android icon pack `appfilter.xml` mappings.
 *
 * Supports:
 * - Exact component mappings: `ComponentInfo{pkg/pkg.Activity}` or `ComponentInfo{pkg/.Activity}`
 * - Package-only mappings: `ComponentInfo{pkg}` (used by Inkline & modern icon packs)
 * - Dynamic calendar prefixes: `<calendar component="..." prefix="calendar_" />`
 */
data class AppFilterMap(
    val byComponent: Map<String, String>,
    val byPackage: Map<String, String>,
    val calendarByComponent: Map<String, String> = emptyMap(),
    val calendarByPackage: Map<String, String> = emptyMap()
) {
    val totalEntries: Int get() = byComponent.size + byPackage.size

    fun resolveDrawable(
        packageName: String,
        activityName: String,
        dayOfMonth: Int = 1
    ): String? {
        val fullActivity = if (activityName.startsWith(".")) "$packageName$activityName" else activityName
        val fullKey = "$packageName/$fullActivity"

        calendarByComponent[fullKey]?.let { prefix -> return "$prefix$dayOfMonth" }
        byComponent[fullKey]?.let { return it }

        calendarByPackage[packageName]?.let { prefix -> return "$prefix$dayOfMonth" }
        byPackage[packageName]?.let { return it }

        return null
    }

    companion object {
        val EMPTY = AppFilterMap(emptyMap(), emptyMap())
    }
}

object AppFilterParser {
    data class ParsedComponent(
        val packageName: String,
        val fullActivityName: String?
    )

    fun parseComponent(raw: String?): ParsedComponent? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val inner = if (trimmed.startsWith("ComponentInfo{") && trimmed.endsWith("}")) {
            trimmed.substring("ComponentInfo{".length, trimmed.length - 1).trim()
        } else {
            trimmed
        }
        if (inner.isEmpty()) return null

        val slash = inner.indexOf('/')
        if (slash < 0) {
            return ParsedComponent(packageName = inner, fullActivityName = null)
        }
        val pkg = inner.substring(0, slash).trim()
        val actRaw = inner.substring(slash + 1).trim()
        if (pkg.isEmpty()) return null
        if (actRaw.isEmpty()) return ParsedComponent(packageName = pkg, fullActivityName = null)

        val fullAct = when {
            actRaw.startsWith(".") -> "$pkg$actRaw"
            !actRaw.contains(".") -> "$pkg.$actRaw"
            else -> actRaw
        }
        return ParsedComponent(packageName = pkg, fullActivityName = fullAct)
    }

    /**
     * Parses raw `appfilter.xml` text (used for `assets/appfilter.xml` and JVM unit tests).
     */
    fun parseXmlText(xml: String): AppFilterMap {
        val byComponent = LinkedHashMap<String, String>()
        val byPackage = LinkedHashMap<String, String>()
        val calByComponent = LinkedHashMap<String, String>()
        val calByPackage = LinkedHashMap<String, String>()

        val tagRegex = Regex("<(item|calendar)\\b([^>]*)>")
        val attrRegex = Regex("""(\w+)\s*=\s*"([^"]*)"""")

        for (match in tagRegex.findAll(xml)) {
            val tag = match.groupValues[1]
            val attrs = HashMap<String, String>()
            for (attr in attrRegex.findAll(match.groupValues[2])) {
                attrs[attr.groupValues[1]] = attr.groupValues[2]
            }
            val parsed = parseComponent(attrs["component"]) ?: continue
            if (tag == "item") {
                val drawable = attrs["drawable"]?.trim().orEmpty()
                if (drawable.isEmpty()) continue
                if (parsed.fullActivityName != null) {
                    byComponent.putIfAbsent("${parsed.packageName}/${parsed.fullActivityName}", drawable)
                    byPackage.putIfAbsent(parsed.packageName, drawable)
                } else {
                    byPackage[parsed.packageName] = drawable
                }
            } else if (tag == "calendar") {
                val prefix = attrs["prefix"]?.trim().orEmpty()
                if (prefix.isEmpty()) continue
                if (parsed.fullActivityName != null) {
                    calByComponent.putIfAbsent("${parsed.packageName}/${parsed.fullActivityName}", prefix)
                    calByPackage.putIfAbsent(parsed.packageName, prefix)
                } else {
                    calByPackage[parsed.packageName] = prefix
                }
            }
        }

        return AppFilterMap(
            byComponent = byComponent,
            byPackage = byPackage,
            calendarByComponent = calByComponent,
            calendarByPackage = calByPackage
        )
    }
}
