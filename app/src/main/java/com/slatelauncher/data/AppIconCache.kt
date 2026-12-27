package com.slatelauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory app icon loader & cache tuned for monochrome E Ink Carta.
 * Decodes icons asynchronously off the UI thread so live rail scrubbing stays instant.
 */
object AppIconCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    /** High-contrast monochrome filter so pastel/colorful Android icons read sharply on Carta. */
    val einkMonochromeFilter: ColorFilter = run {
        val sat = ColorMatrix().apply { setToSaturation(0f) }
        val c = 1.25f
        val t = (1f - c) * 128f
        val contrast = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        sat.timesAssign(contrast)
        ColorFilter.colorMatrix(sat)
    }

    fun peek(key: String): ImageBitmap? = cache[key]

    suspend fun load(context: Context, entry: AppEntry, sizePx: Int = 96): ImageBitmap? {
        cache[entry.componentKey]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val drawable: Drawable = pm.getApplicationIcon(entry.packageName)
                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(canvas)
                bitmap.asImageBitmap().also { cache[entry.componentKey] = it }
            }.getOrNull()
        }
    }
}

@Composable
fun rememberAppIcon(entry: AppEntry): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(entry.componentKey) { mutableStateOf(AppIconCache.peek(entry.componentKey)) }
    LaunchedEffect(entry.componentKey) {
        if (bitmap == null) {
            bitmap = AppIconCache.load(context, entry)
        }
    }
    return bitmap
}
