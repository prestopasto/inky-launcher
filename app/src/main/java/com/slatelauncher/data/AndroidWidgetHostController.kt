package com.slatelauncher.data

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.util.SizeF
import android.view.View
import com.slatelauncher.domain.WidgetRenderMode

data class AvailableAndroidWidget(
    val providerInfo: AppWidgetProviderInfo,
    val appLabel: String,
    val widgetLabel: String
) {
    val displayTitle: String
        get() = if (widgetLabel.equals(appLabel, ignoreCase = true) || widgetLabel.isBlank()) {
            appLabel
        } else {
            "$appLabel · $widgetLabel"
        }

    val shortTabLabel: String
        get() = appLabel.take(12).ifBlank { widgetLabel.take(12) }.ifBlank { "Widget" }
}

/**
 * Manages Android's standard AppWidgetHost for hosting arbitrary third-party launcher widgets
 * (Notion, Calendar, Weather, T3 Code, etc.) inside the top Widget Deck.
 */
class AndroidWidgetHostController(private val context: Context) {
    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetHost: AppWidgetHost = AppWidgetHost(context, HOST_ID)

    private val cachedHostViews = HashMap<Int, AppWidgetHostView>()
    private var listening = false

    fun startListening() {
        if (!listening) {
            runCatching { appWidgetHost.startListening() }
            listening = true
        }
    }

    fun stopListening() {
        if (listening) {
            runCatching { appWidgetHost.stopListening() }
            listening = false
        }
    }

    fun listInstalledWidgets(): List<AvailableAndroidWidget> {
        val pm = context.packageManager
        return runCatching { appWidgetManager.installedProviders }
            .getOrDefault(emptyList())
            .mapNotNull { info ->
                val pkg = info.provider?.packageName ?: return@mapNotNull null
                val appLabel = runCatching {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrDefault(pkg)
                val widgetLabel = runCatching { info.loadLabel(pm) }.getOrDefault("")
                AvailableAndroidWidget(
                    providerInfo = info,
                    appLabel = appLabel,
                    widgetLabel = widgetLabel
                )
            }
            .sortedWith(compareBy<AvailableAndroidWidget> { it.appLabel.lowercase() }.thenBy { it.widgetLabel.lowercase() })
    }

    fun allocateWidgetId(): Int = appWidgetHost.allocateAppWidgetId()

    fun tryBindDirectly(appWidgetId: Int, info: AppWidgetProviderInfo): Boolean {
        return runCatching {
            appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, info.profile, info.provider, null)
        }.getOrDefault(false)
    }

    fun getBoundInfo(appWidgetId: Int): AppWidgetProviderInfo? =
        runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()

    fun deleteWidgetId(appWidgetId: Int) {
        cachedHostViews.remove(appWidgetId)
        runCatching { appWidgetHost.deleteAppWidgetId(appWidgetId) }
    }

    fun getOrCreateHostView(
        appWidgetId: Int,
        renderMode: WidgetRenderMode,
        widthDp: Int,
        heightDp: Int
    ): AppWidgetHostView? {
        val info = getBoundInfo(appWidgetId) ?: return null
        val view = cachedHostViews.getOrPut(appWidgetId) {
            appWidgetHost.createView(context, appWidgetId, info).apply {
                setAppWidget(appWidgetId, info)
            }
        }
        applyRenderMode(view, renderMode)
        if (widthDp > 0 && heightDp > 0) {
            val w = widthDp.toFloat()
            val h = heightDp.toFloat()
            runCatching {
                view.updateAppWidgetSize(Bundle.EMPTY, listOf(SizeF(w, h)))
            }
        }
        return view
    }

    private fun applyRenderMode(view: View, mode: WidgetRenderMode) {
        when (mode) {
            WidgetRenderMode.ORIGINAL -> {
                view.setLayerType(View.LAYER_TYPE_NONE, null)
            }
            WidgetRenderMode.HIGH_CONTRAST -> {
                val sat = ColorMatrix().apply { setSaturation(0f) }
                val c = 1.35f
                val t = (1f - c) * 128f
                val contrast = ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                sat.postConcat(contrast)
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(sat) }
                view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
            }
            WidgetRenderMode.INVERT -> {
                val invert = ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(0f) }
                sat.postConcat(invert)
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(sat) }
                view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
            }
        }
    }

    companion object {
        const val HOST_ID = 0x51A7
    }
}
