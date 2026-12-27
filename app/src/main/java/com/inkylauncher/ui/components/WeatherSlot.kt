package com.inkylauncher.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.inkylauncher.data.WeatherReport
import com.inkylauncher.data.WeatherRepository
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun WeatherSlot(hourly: Boolean, now: LocalDateTime) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val repository = remember(context) { WeatherRepository(context) }
    var location by remember { mutableStateOf(readWeatherLocation(context)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val place = location
    var report by remember(place?.lat, place?.lon) { mutableStateOf<WeatherReport?>(null) }

    LaunchedEffect(place, lifecycle, repository) {
        if (place == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            report = withContext(Dispatchers.IO) { repository.cached(place.lat, place.lon) }
            while (true) {
                // The repository enforces provider expiry and throttles network requests.
                report = repository.refresh(place.lat, place.lon) ?: report
                delay(15 * 60_000L)
            }
        }
    }

    WeatherWidget(
        hourly = hourly,
        now = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        report = report,
        city = place?.city.orEmpty(),
        fahrenheit = place?.fahrenheit ?: true,
        onSettings = { editing = true }
    )
    if (editing) {
        WeatherSettingsDialog(
            onDismiss = { editing = false },
            onSave = {
                location = it
                editing = false
            }
        )
    }
}
