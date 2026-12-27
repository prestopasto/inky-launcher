package com.inkylauncher.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkylauncher.data.WeatherHour
import com.inkylauncher.data.WeatherReport
import com.inkylauncher.ui.theme.InkyColors
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val HOUR_MILLIS = 60L * 60L * 1000L

/**
 * A clock that stays useful without network access. Both layouts share the same forecast,
 * and opening either layout goes to the shared weather settings.
 */
@Composable
fun WeatherWidget(
    hourly: Boolean,
    now: Long,
    report: WeatherReport?,
    city: String,
    fahrenheit: Boolean,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    val use24Hour = DateFormat.is24HourFormat(context)
    val locale = Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val clock = remember(now, zone) { Instant.ofEpochMilli(now).atZone(zone) }
    val hours = remember(report) { report?.hours.orEmpty().sortedBy { it.time } }
    // Locationforecast provides hourly forecast instants rather than live observations.
    // Do not present an out-of-date or future forecast as the current temperature.
    val current = remember(hours, now) {
        hours.lastOrNull { it.time <= now && now - it.time < 90 * 60 * 1000L }
    }
    val nextHours = remember(hours, now) {
        hours.asSequence()
            .filter { it.time > now && it.time <= now + 6 * HOUR_MILLIS }
            .distinctBy { it.time }
            .take(6)
            .toList()
    }
    val freshness = remember(report?.fetchedAt, clock.toLocalDate(), zone, use24Hour, locale) {
        report?.let { formatFreshness(it.fetchedAt, clock, use24Hour, locale, zone) }
    }
    val settingsLabel = if (city.isBlank()) "Set weather location" else "Weather settings"

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClickLabel = settingsLabel, onClick = onSettings)
    ) {
        val fontScale = LocalDensity.current.fontScale
        if (hourly) {
            HourlyClock(
                clock = clock,
                city = city,
                current = current,
                nextHours = nextHours,
                freshness = freshness,
                use24Hour = use24Hour,
                fahrenheit = fahrenheit,
                locale = locale,
                width = maxWidth,
                height = maxHeight,
                fontScale = fontScale
            )
        } else {
            DeskClock(
                clock = clock,
                city = city,
                current = current,
                freshness = freshness,
                use24Hour = use24Hour,
                fahrenheit = fahrenheit,
                locale = locale,
                width = maxWidth,
                height = maxHeight,
                fontScale = fontScale
            )
        }
    }
}

@Composable
private fun DeskClock(
    clock: ZonedDateTime,
    city: String,
    current: WeatherHour?,
    freshness: String?,
    use24Hour: Boolean,
    fahrenheit: Boolean,
    locale: Locale,
    width: Dp,
    height: Dp,
    fontScale: Float
) {
    val clockSize = minOf(width.value * 0.25f, height.value * 0.34f, 96f)
        .div(fontScale).coerceAtLeast(34f).sp
    val date = remember(clock.toLocalDate(), locale) {
        clock.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = date,
            color = InkyColors.Ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        ClockText(clock, use24Hour, locale, clockSize, serif = true)
        Spacer(Modifier.height(10.dp))
        if (current != null && city.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeatherIcon(current.symbol, 29.dp, describe = false)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${temperature(current.celsius, fahrenheit)}  ${weatherDescription(current.symbol)}",
                    color = InkyColors.Ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            WeatherUnavailable(city)
        }
        if (city.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Freshness(city, freshness, centered = true)
        }
    }
}

@Composable
private fun HourlyClock(
    clock: ZonedDateTime,
    city: String,
    current: WeatherHour?,
    nextHours: List<WeatherHour>,
    freshness: String?,
    use24Hour: Boolean,
    fahrenheit: Boolean,
    locale: Locale,
    width: Dp,
    height: Dp,
    fontScale: Float
) {
    val clockSize = minOf(width.value * 0.16f, height.value * 0.25f, 57f)
        .div(fontScale).coerceAtLeast(28f).sp
    val date = remember(clock.toLocalDate(), locale) {
        clock.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
    }
    val compact = width < 285.dp || height < 210.dp

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            ClockText(clock, use24Hour, locale, clockSize, serif = false)
            if (current != null && city.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(current.symbol, if (compact) 32.dp else 40.dp, describe = true)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = temperature(current.celsius, fahrenheit),
                        fontSize = if (compact) 30.sp else 36.sp,
                        fontWeight = FontWeight.Bold,
                        style = clockStyle,
                        maxLines = 1,
                        color = InkyColors.Ink
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = date,
                color = InkyColors.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (city.isNotBlank()) {
                Text(
                    text = city,
                    color = InkyColors.InkMuted,
                    fontSize = 12.sp,
                    textDecoration = TextDecoration.Underline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
        HorizontalDivider(thickness = 1.dp, color = InkyColors.Ink)
        Spacer(Modifier.height(if (compact) 6.dp else 9.dp))

        when {
            city.isBlank() -> WeatherUnavailable(city)
            nextHours.isEmpty() -> Text(
                text = "Forecast unavailable",
                color = InkyColors.InkMuted,
                fontSize = 14.sp
            )
            else -> Row(modifier = Modifier.fillMaxWidth()) {
                nextHours.forEach { hour ->
                    ForecastColumn(
                        hour = hour,
                        use24Hour = use24Hour,
                        fahrenheit = fahrenheit,
                        locale = locale,
                        compact = compact,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (city.isNotBlank() && freshness != null) {
            Spacer(Modifier.height(if (compact) 5.dp else 9.dp))
            Text(
                text = freshness,
                color = InkyColors.InkMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ClockText(
    clock: ZonedDateTime,
    use24Hour: Boolean,
    locale: Locale,
    size: TextUnit,
    serif: Boolean
) {
    val digits = remember(clock.hour, clock.minute, use24Hour, locale) {
        clock.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm", locale))
    }
    val meridiem = remember(clock.hour, locale) {
        clock.format(DateTimeFormatter.ofPattern("a", locale))
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = digits,
            modifier = Modifier.alignByBaseline(),
            color = InkyColors.Ink,
            fontSize = size,
            lineHeight = size,
            fontFamily = if (serif) FontFamily.Serif else FontFamily.Default,
            fontWeight = if (serif) FontWeight.Normal else FontWeight.Bold,
            letterSpacing = (if (serif) (-2).sp else (-1).sp),
            maxLines = 1,
            style = clockStyle
        )
        if (!use24Hour) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = meridiem,
                color = InkyColors.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.alignByBaseline()
            )
        }
    }
}

private val clockStyle = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    fontFeatureSettings = "tnum"
)

@Composable
private fun ForecastColumn(
    hour: WeatherHour,
    use24Hour: Boolean,
    fahrenheit: Boolean,
    locale: Locale,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val localHour = remember(hour.time) {
        Instant.ofEpochMilli(hour.time).atZone(ZoneId.systemDefault())
    }
    val hourLabel = remember(localHour, use24Hour, locale) {
        localHour.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "ha", locale))
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = hourLabel,
            color = InkyColors.Ink,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        WeatherIcon(hour.symbol, if (compact) 25.dp else 31.dp, describe = true)
        Spacer(Modifier.height(3.dp))
        Text(
            text = temperature(hour.celsius, fahrenheit),
            color = InkyColors.Ink,
            fontSize = if (compact) 15.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun WeatherUnavailable(city: String) {
    Text(
        text = if (city.isBlank()) "Set weather location" else "Weather unavailable",
        color = InkyColors.InkMuted,
        fontSize = 14.sp,
        textDecoration = if (city.isBlank()) TextDecoration.Underline else TextDecoration.None,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun Freshness(city: String, freshness: String?, centered: Boolean) {
    Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        Text(
            text = city,
            color = InkyColors.InkMuted,
            fontSize = 12.sp,
            textDecoration = TextDecoration.Underline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start
        )
        if (freshness != null) {
            Text(
                text = freshness,
                color = InkyColors.InkMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start
            )
        }
    }
}

private fun formatFreshness(
    fetchedAt: Long,
    now: ZonedDateTime,
    use24Hour: Boolean,
    locale: Locale,
    zone: ZoneId
): String {
    val fetched = Instant.ofEpochMilli(fetchedAt).atZone(zone)
    val datePart = if (fetched.toLocalDate() == now.toLocalDate()) "" else {
        fetched.format(DateTimeFormatter.ofPattern("MMM d, ", locale))
    }
    val timePart = fetched.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", locale))
    return "Forecast as of $datePart$timePart"
}

private fun temperature(celsius: Double, fahrenheit: Boolean): String {
    val degrees = if (fahrenheit) celsius * 9.0 / 5.0 + 32.0 else celsius
    return "${degrees.roundToInt()}°"
}

private enum class WeatherKind { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SLEET, SNOW, THUNDER, UNKNOWN }

private fun weatherKind(symbol: String): WeatherKind {
    val normalized = symbol.lowercase(Locale.ROOT)
    return when {
        "thunder" in normalized -> WeatherKind.THUNDER
        "sleet" in normalized -> WeatherKind.SLEET
        "snow" in normalized -> WeatherKind.SNOW
        "rain" in normalized -> WeatherKind.RAIN
        "fog" in normalized -> WeatherKind.FOG
        "partlycloudy" in normalized || "fair" in normalized -> WeatherKind.PARTLY_CLOUDY
        "cloudy" in normalized -> WeatherKind.CLOUDY
        "clearsky" in normalized -> WeatherKind.CLEAR
        else -> WeatherKind.UNKNOWN
    }
}

private fun weatherDescription(symbol: String): String {
    val showers = "showers" in symbol.lowercase(Locale.ROOT)
    return when (weatherKind(symbol)) {
        WeatherKind.CLEAR -> "Clear"
        WeatherKind.PARTLY_CLOUDY -> "Partly cloudy"
        WeatherKind.CLOUDY -> "Cloudy"
        WeatherKind.FOG -> "Fog"
        WeatherKind.RAIN -> if (showers) "Rain showers" else "Rain"
        WeatherKind.SLEET -> if (showers) "Sleet showers" else "Sleet"
        WeatherKind.SNOW -> if (showers) "Snow showers" else "Snow"
        WeatherKind.THUNDER -> "Thunderstorms"
        WeatherKind.UNKNOWN -> "Forecast"
    }
}

@Composable
private fun WeatherIcon(symbol: String, size: Dp, describe: Boolean) {
    val kind = remember(symbol) { weatherKind(symbol) }
    val isNight = symbol.lowercase(Locale.ROOT).endsWith("_night")
    val accessibility = if (describe) {
        Modifier.semantics { contentDescription = weatherDescription(symbol) }
    } else {
        Modifier.clearAndSetSemantics {}
    }
    if (kind == WeatherKind.UNKNOWN) {
        Box(modifier = Modifier.size(size).then(accessibility), contentAlignment = Alignment.Center) {
            Text("—", color = InkyColors.Ink, fontSize = 18.sp)
        }
        return
    }
    Canvas(modifier = Modifier.size(size).then(accessibility)) {
        val factor = this.size.minDimension / 64f
        scale(factor, factor, pivot = Offset.Zero) {
            when (kind) {
                WeatherKind.CLEAR -> if (isNight) drawMoon(32f, 32f, 17f) else drawSun(32f, 32f, 15f)
                WeatherKind.PARTLY_CLOUDY -> {
                    if (isNight) drawMoon(43f, 19f, 12f) else drawSun(43f, 19f, 10f)
                    drawCloud()
                }
                WeatherKind.CLOUDY -> drawCloud()
                WeatherKind.FOG -> {
                    listOf(18f, 27f, 36f, 45f).forEach { y ->
                        drawLine(InkyColors.Ink, Offset(8f, y), Offset(56f, y), 3f, StrokeCap.Round)
                    }
                }
                WeatherKind.RAIN, WeatherKind.SLEET, WeatherKind.SNOW, WeatherKind.THUNDER -> {
                    translate(top = -7f) { drawCloud() }
                    when (kind) {
                        WeatherKind.RAIN -> listOf(19f, 32f, 45f).forEach { x ->
                            drawLine(InkyColors.Ink, Offset(x, 51f), Offset(x - 4f, 59f), 3f, StrokeCap.Round)
                        }
                        WeatherKind.SNOW -> listOf(18f, 32f, 46f).forEach { x -> drawFlake(x, 55f) }
                        WeatherKind.SLEET -> {
                            drawLine(InkyColors.Ink, Offset(19f, 51f), Offset(15f, 59f), 3f, StrokeCap.Round)
                            drawFlake(32f, 55f)
                            drawLine(InkyColors.Ink, Offset(47f, 51f), Offset(43f, 59f), 3f, StrokeCap.Round)
                        }
                        WeatherKind.THUNDER -> {
                            val bolt = Path().apply {
                                moveTo(34f, 45f)
                                lineTo(25f, 56f)
                                lineTo(32f, 56f)
                                lineTo(29f, 63f)
                                lineTo(42f, 52f)
                                lineTo(35f, 52f)
                                close()
                            }
                            drawPath(bolt, InkyColors.Ink)
                        }
                        else -> Unit
                    }
                }
                WeatherKind.UNKNOWN -> Unit
            }
        }
    }
}

private fun DrawScope.drawSun(x: Float, y: Float, radius: Float) {
    drawCircle(InkyColors.Ink, radius, Offset(x, y), style = Stroke(3f))
    repeat(8) { i ->
        val angle = i * PI / 4
        val start = radius + 4f
        val end = radius + 8f
        drawLine(
            InkyColors.Ink,
            Offset(x + cos(angle).toFloat() * start, y + sin(angle).toFloat() * start),
            Offset(x + cos(angle).toFloat() * end, y + sin(angle).toFloat() * end),
            3f,
            StrokeCap.Round
        )
    }
}

private fun DrawScope.drawMoon(x: Float, y: Float, radius: Float) {
    val moon = Path().apply {
        moveTo(x + radius * .48f, y - radius)
        cubicTo(x - radius * .8f, y - radius * .9f, x - radius * 1.1f, y + radius * .65f, x, y + radius)
        cubicTo(x + radius * .65f, y + radius * 1.15f, x + radius * 1.04f, y + radius * .62f, x + radius, y + radius * .2f)
        cubicTo(x + radius * .1f, y + radius * .5f, x - radius * .25f, y - radius * .1f, x + radius * .48f, y - radius)
        close()
    }
    drawPath(moon, InkyColors.Ink, style = Stroke(width = 3f))
}

private fun DrawScope.drawCloud() {
    val cloud = Path().apply {
        moveTo(15f, 52f)
        cubicTo(8f, 52f, 4f, 48f, 4f, 42f)
        cubicTo(4f, 35f, 9f, 31f, 16f, 31f)
        cubicTo(18f, 23f, 25f, 19f, 32f, 19f)
        cubicTo(41f, 19f, 47f, 25f, 48f, 32f)
        cubicTo(55f, 31f, 60f, 35f, 60f, 42f)
        cubicTo(60f, 48f, 56f, 52f, 49f, 52f)
        close()
    }
    drawPath(cloud, InkyColors.Paper)
    drawPath(cloud, InkyColors.Ink, style = Stroke(width = 3f))
}

private fun DrawScope.drawFlake(x: Float, y: Float) {
    drawLine(InkyColors.Ink, Offset(x - 3f, y), Offset(x + 3f, y), 2.5f, StrokeCap.Round)
    drawLine(InkyColors.Ink, Offset(x, y - 3f), Offset(x, y + 3f), 2.5f, StrokeCap.Round)
}
