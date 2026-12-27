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

data class LoadedAppIcon(
    val bitmap: ImageBitmap,
    val fromIconPack: Boolean
)

/**
 * In-memory app icon loader & cache tuned for monochrome E Ink Carta.
 *
 * When an icon pack is active, icons provided by the pack are rendered crisp & unmodified;
 * unthemed fallback apps receive our high-contrast monochrome filter so they blend seamlessly.
 */
object AppIconCache {
    private val cache = ConcurrentHashMap<String, LoadedAppIcon>()

    /** High-contrast monochrome filter for unthemed/system icons on Carta. */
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

    /** Inverted high-contrast monochrome filter for rendering dark icons inside a black circle. */
    val invertedMonochromeFilter: ColorFilter = run {
        val sat = ColorMatrix().apply { setToSaturation(0f) }
        val inv = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        sat.timesAssign(inv)
        ColorFilter.colorMatrix(sat)
    }

    private fun cacheKey(entry: AppEntry, iconPackPackage: String?): String =
        "${iconPackPackage ?: "system"}:${entry.componentKey}"

    fun peek(entry: AppEntry, iconPackPackage: String?): LoadedAppIcon? =
        cache[cacheKey(entry, iconPackPackage)]

    fun clear() {
        cache.clear()
    }

    suspend fun load(
        context: Context,
        entry: AppEntry,
        iconPackPackage: String?,
        sizePx: Int = 96
    ): LoadedAppIcon? {
        val key = cacheKey(entry, iconPackPackage)
        cache[key]?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val packDrawable: Drawable? = IconPackManager
                    .getLoadedPack(context, iconPackPackage)
                    ?.loadDrawable(entry)

                val fromPack = packDrawable != null
                val drawable: Drawable = packDrawable
                    ?: context.packageManager.getApplicationIcon(entry.packageName)

                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(canvas)

                LoadedAppIcon(
                    bitmap = bitmap.asImageBitmap(),
                    fromIconPack = fromPack
                ).also { cache[key] = it }
            }.getOrNull()
        }
    }
    suspend fun loadForPackage(
        context: Context,
        packageName: String,
        iconPackPackage: String?,
        sizePx: Int = 72
    ): LoadedAppIcon? {
        if (packageName.isBlank()) return null
        val key = "${iconPackPackage ?: "system"}:pkg:$packageName"
        cache[key]?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val packDrawable: Drawable? = IconPackManager
                    .getLoadedPack(context, iconPackPackage)
                    ?.loadDrawableForPackage(packageName)

                val fromPack = packDrawable != null
                val drawable: Drawable = packDrawable
                    ?: context.packageManager.getApplicationIcon(packageName)

                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(canvas)

                LoadedAppIcon(
                    bitmap = bitmap.asImageBitmap(),
                    fromIconPack = fromPack
                ).also { cache[key] = it }
            }.getOrNull()
        }
    }

    fun peekPackage(packageName: String, iconPackPackage: String?): LoadedAppIcon? =
        cache["${iconPackPackage ?: "system"}:pkg:$packageName"]
}

@Composable
fun rememberPackageIcon(packageName: String?, iconPackPackage: String?): LoadedAppIcon? {
    if (packageName.isNullOrBlank()) return null
    val context = LocalContext.current
    var icon by remember(packageName, iconPackPackage) {
        mutableStateOf(AppIconCache.peekPackage(packageName, iconPackPackage))
    }
    LaunchedEffect(packageName, iconPackPackage) {
        if (icon == null) {
            icon = AppIconCache.loadForPackage(context, packageName, iconPackPackage)
        }
    }
    return icon
}

@Composable
fun rememberAppIcon(entry: AppEntry, iconPackPackage: String?): LoadedAppIcon? {
    val context = LocalContext.current
    var icon by remember(entry.componentKey, iconPackPackage) {
        mutableStateOf(AppIconCache.peek(entry, iconPackPackage))
    }
    LaunchedEffect(entry.componentKey, iconPackPackage) {
        if (icon == null) {
            icon = AppIconCache.load(context, entry, iconPackPackage)
        }
    }
    return icon
}
