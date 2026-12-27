package com.inkylauncher.domain

enum class BuiltInWidgetKind(val id: String, val defaultLabel: String) {
    TODAY("today", "Today"),
    READING("reading", "Reading"),
    AUDIO("audio", "Audio"),
    AGENDA("agenda", "Agenda"),
    DESK_CLOCK("desk_clock", "Desk clock"),
    NEXT_SIX_HOURS("next_six_hours", "Next six hours");

    companion object {
        fun fromId(id: String): BuiltInWidgetKind? = entries.firstOrNull { it.id == id }
    }
}

enum class WidgetRenderMode(val id: String, val label: String) {
    ORIGINAL("original", "Original"),
    HIGH_CONTRAST("contrast", "High Contrast"),
    INVERT("invert", "Invert");

    fun next(): WidgetRenderMode {
        val list = entries
        return list[(list.indexOf(this) + 1) % list.size]
    }

    companion object {
        fun fromId(id: String): WidgetRenderMode =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

sealed interface WidgetSlot {
    val slotId: String
    val label: String

    data class BuiltIn(
        val kind: BuiltInWidgetKind
    ) : WidgetSlot {
        override val slotId: String get() = "builtin:${kind.id}"
        override val label: String get() = kind.defaultLabel
    }

    data class AppWidget(
        val appWidgetId: Int,
        override val label: String,
        val renderMode: WidgetRenderMode = WidgetRenderMode.ORIGINAL,
        val providerPackage: String = ""
    ) : WidgetSlot {
        override val slotId: String get() = "appwidget:$appWidgetId"
    }
}

/**
 * Compact, dependency-free serializer for the ordered top widget stack.
 */
object WidgetStackCodec {
    fun defaultSlots(): List<WidgetSlot> = listOf(
        WidgetSlot.BuiltIn(BuiltInWidgetKind.TODAY),
        WidgetSlot.BuiltIn(BuiltInWidgetKind.READING),
        WidgetSlot.BuiltIn(BuiltInWidgetKind.AUDIO),
        WidgetSlot.BuiltIn(BuiltInWidgetKind.AGENDA)
    )

    fun encode(slots: List<WidgetSlot>): String =
        slots.joinToString("\n") { slot ->
            when (slot) {
                is WidgetSlot.BuiltIn -> "B|${slot.kind.id}"
                is WidgetSlot.AppWidget -> {
                    val safeLabel = slot.label.replace("|", " ").replace("\n", " ").trim().ifEmpty { "Widget" }
                    val safePkg = slot.providerPackage.replace("|", "").replace("\n", "").trim()
                    if (safePkg.isEmpty()) {
                        "A|${slot.appWidgetId}|${slot.renderMode.id}|$safeLabel"
                    } else {
                        "A|${slot.appWidgetId}|${slot.renderMode.id}|$safeLabel|$safePkg"
                    }
                }
            }
        }

    fun decode(raw: String?): List<WidgetSlot> {
        if (raw == null) return defaultSlots()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("|", limit = 5)
            when (parts.firstOrNull()) {
                "B" -> {
                    val kind = parts.getOrNull(1)?.let(BuiltInWidgetKind::fromId) ?: return@mapNotNull null
                    WidgetSlot.BuiltIn(kind)
                }
                "A" -> {
                    val id = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                    val mode = parts.getOrNull(2)?.let(WidgetRenderMode::fromId) ?: WidgetRenderMode.ORIGINAL
                    val label = parts.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "Widget"
                    val pkg = parts.getOrNull(4)?.trim().orEmpty()
                    WidgetSlot.AppWidget(appWidgetId = id, label = label, renderMode = mode, providerPackage = pkg)
                }
                else -> null
            }
        }
    }
}
