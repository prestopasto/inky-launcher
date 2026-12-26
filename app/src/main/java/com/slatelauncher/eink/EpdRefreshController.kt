package com.slatelauncher.eink

import android.view.View

data class EpdProbeReport(
    val epdControllerFound: Boolean,
    val updateModeEnumFound: Boolean,
    val availableMethods: List<String>
)

/**
 * Abstraction for BOOX per-View e-ink EPD refresh modes.
 *
 * Onyx refresh modes bind to individual Android Views, so Slate hosts the Widget Deck,
 * Thumb Zone, A–Z Rail, and Fixed Loupe in separate ComposeView containers.
 * All hidden Onyx SDK calls are isolated behind reflection with a safe no-op/flash fallback.
 */
interface EpdRefreshController {
    fun setFastMode(view: View)
    fun setQualityMode(view: View)
    fun requestFullRefresh(view: View, fallbackFlash: () -> Unit)
    fun probe(): EpdProbeReport
}

class OnyxEpdRefreshController : EpdRefreshController {
    private val epdClass: Class<*>? = runCatching {
        Class.forName("com.onyx.android.sdk.api.device.epd.EpdController")
    }.getOrNull()

    private val updateModeClass: Class<*>? = runCatching {
        Class.forName("com.onyx.android.sdk.api.device.epd.UpdateMode")
    }.getOrNull()

    private fun enumValue(name: String): Any? {
        val cls = updateModeClass ?: return null
        return runCatching { cls.enumConstants?.firstOrNull { it.toString() == name } }.getOrNull()
    }

    override fun setFastMode(view: View) {
        val cls = epdClass ?: return
        val mode = enumValue("DU") ?: enumValue("ANIMATION_QUALITY") ?: enumValue("ANIMATION") ?: return
        runCatching {
            val method = cls.getMethod("setViewDefaultUpdateMode", View::class.java, updateModeClass)
            method.invoke(null, view, mode)
        }
    }

    override fun setQualityMode(view: View) {
        val cls = epdClass ?: return
        val mode = enumValue("REGAL") ?: enumValue("GC") ?: return
        runCatching {
            val method = cls.getMethod("setViewDefaultUpdateMode", View::class.java, updateModeClass)
            method.invoke(null, view, mode)
        }
    }

    override fun requestFullRefresh(view: View, fallbackFlash: () -> Unit) {
        val cls = epdClass
        if (cls != null) {
            val invoked = runCatching {
                val gcMode = enumValue("GC")
                if (gcMode != null) {
                    val invalidate = cls.getMethod("invalidate", View::class.java, updateModeClass)
                    invalidate.invoke(null, view, gcMode)
                    true
                } else {
                    val refresh = cls.getMethod("refreshScreen", View::class.java)
                    refresh.invoke(null, view)
                    true
                }
            }.getOrDefault(false)
            if (invoked) return
        }
        fallbackFlash()
    }

    override fun probe(): EpdProbeReport {
        val methods = epdClass?.declaredMethods
            ?.map { "${it.name}(${it.parameterTypes.joinToString(",") { p -> p.simpleName }})" }
            ?.distinct()
            ?.sorted()
            ?.take(20)
            ?: emptyList()
        return EpdProbeReport(
            epdControllerFound = epdClass != null,
            updateModeEnumFound = updateModeClass != null,
            availableMethods = methods
        )
    }
}
