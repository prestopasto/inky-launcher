package com.inkylauncher.data

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream

/** A forecast obtained at [fetchedAt], with temperatures in degrees Celsius. */
data class WeatherReport(val fetchedAt: Long, val hours: List<WeatherHour>)

/** [time] is an instant in epoch milliseconds and [symbol] is a MET Norway symbol code. */
data class WeatherHour(val time: Long, val celsius: Double, val symbol: String)

/**
 * A location-scoped, persistent cache for MET Norway's Locationforecast API.
 * Call [refresh] only while the launcher is in use. Requests reveal the selected
 * coordinates and the device's IP address to MET Norway.
 */
class WeatherRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)
    private val userAgent = run {
        val version = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "unknown"
        "InkyLauncher/$version (https://github.com/prestopasto/inky-launcher)"
    }

    /** Returns the most recently obtained forecast, including one that is out of date. */
    fun cached(lat: Double, lon: Double): WeatherReport? {
        val point = weatherCoordinates(lat, lon) ?: return null
        return load(point).report
    }

    /**
     * Uses cached data when a request is not yet permitted or cannot be completed.
     * The API's expiration and minimum request interval apply across app restarts.
     */
    suspend fun refresh(lat: Double, lon: Double): WeatherReport? = withContext(Dispatchers.IO) {
        val point = weatherCoordinates(lat, lon) ?: return@withContext null
        // The lock is shared by repository instances so both widgets reuse a request.
        requestLock.withLock {
            var entry = load(point)
            val requestedAt = System.currentTimeMillis()
            if (requestedAt < entry.nextRequestAt) return@withLock entry.report

            val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivity != null && connectivity.activeNetwork == null) return@withLock entry.report

            // Record the attempt before opening the connection, so a process restart
            // cannot immediately repeat a request that reached the server.
            entry = entry.copy(nextRequestAt = safeAdd(requestedAt, MIN_REQUEST_INTERVAL_MS))
            save(point, entry)
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=${point.lat}&lon=${point.lon}")
                val request = (url.openConnection() as HttpURLConnection).also { connection = it }
                request.connectTimeout = 10_000
                request.readTimeout = 15_000
                request.instanceFollowRedirects = true
                request.setRequestProperty("User-Agent", userAgent)
                request.setRequestProperty("Accept", "application/json")
                request.setRequestProperty("Accept-Encoding", "gzip, deflate")
                if (entry.report != null && !entry.lastModified.isNullOrBlank()) {
                    request.setRequestProperty("If-Modified-Since", entry.lastModified)
                }

                val status = request.responseCode
                val receivedAt = System.currentTimeMillis()
                val nextRequestAt = nextWeatherRequestAt(
                    requestedAt = requestedAt,
                    receivedAt = receivedAt,
                    expiresAt = request.getHeaderFieldDate("Expires", 0),
                    cacheControl = request.getHeaderField("Cache-Control"),
                    ageSeconds = request.getHeaderField("Age")?.toLongOrNull() ?: 0
                ).coerceAtLeast(retryAfterTime(request.getHeaderField("Retry-After"), receivedAt))
                // Retain the server's wait interval even if reading its body fails.
                entry = entry.copy(nextRequestAt = nextRequestAt)
                when (status) {
                    HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_NOT_AUTHORITATIVE -> {
                        if (status == HttpURLConnection.HTTP_NOT_AUTHORITATIVE) {
                            Log.w(TAG, "MET Norway reports that the Locationforecast API is deprecated")
                        }
                        val report = readResponse(request)?.let { parseWeatherForecast(it, receivedAt) }
                        entry = if (report != null) {
                            WeatherCacheEntry(report, nextRequestAt, request.getHeaderField("Last-Modified"))
                        } else {
                            entry.copy(nextRequestAt = nextRequestAt)
                        }
                    }
                    HttpURLConnection.HTTP_NOT_MODIFIED -> {
                        // A 304 validates the cached forecast but does not change when
                        // its contents were obtained, so keep the original as-of time.
                        entry = entry.copy(
                            nextRequestAt = nextRequestAt,
                            lastModified = request.getHeaderField("Last-Modified") ?: entry.lastModified
                        )
                    }
                    else -> {
                        if (status == 429) Log.w(TAG, "MET Norway is throttling weather requests")
                        entry = entry.copy(nextRequestAt = nextRequestAt)
                    }
                }
                save(point, entry)
            } catch (failure: IOException) {
                // These failures happen before a request can reach the server. In
                // other cases preserve the longer interval in case it did arrive.
                if (failure is UnknownHostException || failure is NoRouteToHostException || failure is ConnectException) {
                    entry = entry.copy(nextRequestAt = safeAdd(System.currentTimeMillis(), NETWORK_RETRY_MS))
                }
                save(point, entry)
            } finally {
                connection?.disconnect()
            }
            entry.report
        }
    }

    private fun load(point: WeatherCoordinates): WeatherCacheEntry =
        decodeWeatherCache(preferences.getString(point.key, null))

    private fun save(point: WeatherCoordinates, entry: WeatherCacheEntry) {
        preferences.edit().putString(point.key, encodeWeatherCache(entry)).commit()
    }

    companion object {
        const val ATTRIBUTION = "Weather data from MET Norway"
        const val ATTRIBUTION_URL = "https://api.met.no/weatherapi/locationforecast/2.0/documentation"
        const val LICENSE_URL = "https://creativecommons.org/licenses/by/4.0/"
        private const val TAG = "WeatherRepository"
        private val requestLock = Mutex()
    }
}

internal const val MIN_REQUEST_INTERVAL_MS = 3L * 60L * 60L * 1000L
private const val NETWORK_RETRY_MS = 5L * 60L * 1000L
private const val MAX_RESPONSE_CHARACTERS = 2 * 1024 * 1024

internal data class WeatherCoordinates(val lat: String, val lon: String) {
    val key: String get() = "$lat,$lon"
}

/** Truncate coordinates to the precision permitted by MET Norway. */
internal fun weatherCoordinates(lat: Double, lon: Double): WeatherCoordinates? {
    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    fun truncate(value: Double) = BigDecimal.valueOf(value).setScale(4, RoundingMode.DOWN).toPlainString()
    return WeatherCoordinates(truncate(lat), truncate(lon))
}

internal data class WeatherCacheEntry(
    val report: WeatherReport? = null,
    val nextRequestAt: Long = 0,
    val lastModified: String? = null
)

internal fun parseWeatherForecast(json: String, fetchedAt: Long): WeatherReport? = runCatching {
    val timeseries = JSONObject(json).getJSONObject("properties").getJSONArray("timeseries")
    val hours = buildList {
        for (index in 0 until timeseries.length()) {
            val item = timeseries.optJSONObject(index) ?: continue
            val time = runCatching { Instant.parse(item.getString("time")).toEpochMilli() }.getOrNull() ?: continue
            val data = item.optJSONObject("data") ?: continue
            val temperature = data.optJSONObject("instant")?.optJSONObject("details")
                ?.optDouble("air_temperature", Double.NaN) ?: continue
            if (!temperature.isFinite()) continue
            val symbol = listOf("next_1_hours", "next_6_hours", "next_12_hours")
                .firstNotNullOfOrNull { period ->
                    data.optJSONObject(period)?.optJSONObject("summary")
                        ?.optString("symbol_code")?.takeIf { it.isNotBlank() }
                }.orEmpty()
            add(WeatherHour(time, temperature, symbol))
        }
    }.distinctBy { it.time }.sortedBy { it.time }
    hours.takeIf { it.isNotEmpty() }?.let { WeatherReport(fetchedAt, it) }
}.getOrNull()

internal fun encodeWeatherCache(entry: WeatherCacheEntry): String {
    val json = JSONObject().put("nextRequestAt", entry.nextRequestAt)
    entry.lastModified?.let { json.put("lastModified", it) }
    entry.report?.let { report ->
        json.put("fetchedAt", report.fetchedAt)
        val hours = JSONArray()
        report.hours.forEach { hour ->
            hours.put(JSONObject().put("time", hour.time).put("celsius", hour.celsius).put("symbol", hour.symbol))
        }
        json.put("hours", hours)
    }
    return json.toString()
}

internal fun decodeWeatherCache(json: String?): WeatherCacheEntry {
    if (json.isNullOrBlank()) return WeatherCacheEntry()
    return runCatching {
        val value = JSONObject(json)
        val hours = value.optJSONArray("hours")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val celsius = item.optDouble("celsius", Double.NaN)
                    if (item.has("time") && celsius.isFinite()) {
                        add(WeatherHour(item.getLong("time"), celsius, item.optString("symbol")))
                    }
                }
            }
        }.orEmpty()
        WeatherCacheEntry(
            report = hours.takeIf { it.isNotEmpty() }?.let { WeatherReport(value.optLong("fetchedAt"), it) },
            nextRequestAt = value.optLong("nextRequestAt"),
            lastModified = value.optString("lastModified").takeIf { it.isNotBlank() }
        )
    }.getOrDefault(WeatherCacheEntry())
}

/** Three hours is the conservative minimum for every location, including outside the Nordic region. */
internal fun nextWeatherRequestAt(
    requestedAt: Long,
    receivedAt: Long,
    expiresAt: Long,
    cacheControl: String?,
    ageSeconds: Long
): Long {
    val maxAgeSeconds = cacheControl?.split(',')?.firstNotNullOfOrNull { directive ->
        val parts = directive.trim().split('=', limit = 2)
        if (parts.size == 2 && parts[0].trim().equals("max-age", ignoreCase = true)) {
            parts[1].trim().trim('"').toLongOrNull()?.coerceAtLeast(0)
        } else null
    } ?: 0
    val remainingSeconds = (maxAgeSeconds - ageSeconds.coerceAtLeast(0)).coerceAtLeast(0)
    val remainingMs = if (remainingSeconds > Long.MAX_VALUE / 1000) Long.MAX_VALUE else remainingSeconds * 1000
    return maxOf(safeAdd(requestedAt, MIN_REQUEST_INTERVAL_MS), expiresAt, safeAdd(receivedAt, remainingMs))
}

private fun retryAfterTime(value: String?, now: Long): Long {
    if (value.isNullOrBlank()) return 0
    value.trim().toLongOrNull()?.let { seconds ->
        val delay = if (seconds > Long.MAX_VALUE / 1000) Long.MAX_VALUE else seconds.coerceAtLeast(0) * 1000
        return safeAdd(now, delay)
    }
    return runCatching { ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        .getOrDefault(0)
}

private fun safeAdd(value: Long, increment: Long): Long =
    if (increment > 0 && value > Long.MAX_VALUE - increment) Long.MAX_VALUE else value + increment

private fun readResponse(connection: HttpURLConnection): String? {
    val contentEncoding = connection.getHeaderField("Content-Encoding")?.lowercase(Locale.ROOT)
    val source: InputStream = when (contentEncoding) {
        "gzip", "x-gzip" -> GZIPInputStream(connection.inputStream)
        "deflate" -> InflaterInputStream(connection.inputStream)
        else -> connection.inputStream
    }
    return source.bufferedReader(StandardCharsets.UTF_8).use { reader ->
        val result = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            val count = reader.read(buffer)
            if (count == -1) break
            if (result.length + count > MAX_RESPONSE_CHARACTERS) throw IOException("Weather response too large")
            result.append(buffer, 0, count)
        }
        result.toString()
    }
}
