package com.inkylauncher.ui.components

import android.content.Context
import android.location.Address
import android.location.Geocoder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.inkylauncher.data.WeatherRepository
import com.inkylauncher.ui.theme.InkyColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val WEATHER_LOCATION_PREFS = "weather_location"
private const val KEY_CITY = "city"
private const val KEY_DESCRIPTION = "description"
private const val KEY_LATITUDE = "latitude"
private const val KEY_LONGITUDE = "longitude"
private const val KEY_FAHRENHEIT = "fahrenheit"

data class WeatherLocation(
    val city: String,
    val lat: Double,
    val lon: Double,
    val fahrenheit: Boolean
)

/** Returns null until a valid location has been saved. */
fun readWeatherLocation(context: Context): WeatherLocation? {
    val preferences = context.getSharedPreferences(WEATHER_LOCATION_PREFS, Context.MODE_PRIVATE)
    val city = preferences.getString(KEY_CITY, null)?.trim().orEmpty()
    val latitude = preferences.getString(KEY_LATITUDE, null)?.toDoubleOrNull()
    val longitude = preferences.getString(KEY_LONGITUDE, null)?.toDoubleOrNull()
    if (city.isEmpty() || latitude == null || longitude == null || !validCoordinates(latitude, longitude)) {
        return null
    }
    return WeatherLocation(city, latitude, longitude, preferences.getBoolean(KEY_FAHRENHEIT, true))
}

private fun saveWeatherLocation(context: Context, location: WeatherLocation, description: String) {
    context.getSharedPreferences(WEATHER_LOCATION_PREFS, Context.MODE_PRIVATE).edit()
        .putString(KEY_CITY, location.city)
        .putString(KEY_DESCRIPTION, description)
        .putString(KEY_LATITUDE, location.lat.toString())
        .putString(KEY_LONGITUDE, location.lon.toString())
        .putBoolean(KEY_FAHRENHEIT, location.fahrenheit)
        .apply()
}

private fun validCoordinates(latitude: Double, longitude: Double): Boolean =
    latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0

private data class WeatherPlace(
    val city: String,
    val description: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Device geocoders are optional and can return more than one place for a name. The caller
 * presents the returned places for selection instead of silently choosing the first match.
 */
private suspend fun findWeatherPlaces(context: Context, query: String): List<WeatherPlace> {
    if (!Geocoder.isPresent()) throw IOException("Geocoder unavailable")
    val addresses = withTimeoutOrNull(15_000L) {
        suspendCancellableCoroutine<List<Address>> { continuation ->
            try {
                Geocoder(context, Locale.getDefault()).getFromLocationName(
                    query,
                    8,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (continuation.isActive) continuation.resume(addresses.toList())
                        }

                        override fun onError(errorMessage: String?) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(IOException(errorMessage ?: "Geocoder failed"))
                            }
                        }
                    }
                )
            } catch (error: Exception) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    } ?: throw IOException("Geocoder timed out")

    return addresses.mapNotNull { address ->
        if (!address.hasLatitude() || !address.hasLongitude() ||
            !validCoordinates(address.latitude, address.longitude)
        ) return@mapNotNull null
        val name = sequenceOf(address.locality, address.subAdminArea, address.featureName, query)
            .first { !it.isNullOrBlank() }!!.trim()
        val description = listOf(name, address.adminArea, address.countryName)
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .joinToString(", ")
        WeatherPlace(name, description, address.latitude, address.longitude)
    }.distinctBy { Triple(it.description, it.latitude, it.longitude) }
}

@Composable
fun WeatherSettingsDialog(
    onDismiss: () -> Unit,
    onSave: (WeatherLocation) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    val previous = remember { readWeatherLocation(context) }
    val previousDescription = remember {
        context.getSharedPreferences(WEATHER_LOCATION_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DESCRIPTION, previous?.city).orEmpty()
    }
    var city by remember { mutableStateOf(previous?.city.orEmpty()) }
    var latitude by remember { mutableStateOf(previous?.lat?.toString().orEmpty()) }
    var longitude by remember { mutableStateOf(previous?.lon?.toString().orEmpty()) }
    var fahrenheit by remember { mutableStateOf(previous?.fahrenheit ?: true) }
    var manualCoordinates by remember { mutableStateOf(!Geocoder.isPresent()) }
    var selected by remember {
        mutableStateOf(previous?.let { WeatherPlace(it.city, previousDescription, it.lat, it.lon) })
    }
    var results by remember { mutableStateOf<List<WeatherPlace>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var searchVersion by remember { mutableIntStateOf(0) }
    val maxHeight = (LocalConfiguration.current.screenHeightDp - 48).coerceAtLeast(200).dp

    fun clearSearch() {
        searchVersion += 1
        searchJob?.cancel()
        searching = false
        results = emptyList()
        searchError = null
    }

    fun openLink(url: String) {
        linkError = null
        runCatching { uriHandler.openUri(url) }
            .onFailure { linkError = "No app is available to open this link." }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .imePadding()
                .heightIn(max = maxHeight)
                .background(InkyColors.Paper, RoundedCornerShape(3.dp))
                .border(1.5.dp, InkyColors.Ink, RoundedCornerShape(3.dp))
                .padding(16.dp)
        ) {
            Text("Weather settings", color = InkyColors.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!manualCoordinates) {
                    WeatherTextField("City", city, { value ->
                        city = value
                        selected = null
                        latitude = ""
                        longitude = ""
                        validationError = null
                        clearSearch()
                    })
                    InkyOutlinedButton(if (searching) "Searching…" else "Find city") {
                        val query = city.trim()
                        clearSearch()
                        validationError = null
                        if (query.isEmpty()) {
                            searchError = "Enter a city to search."
                        } else {
                            searching = true
                            val activeSearch = searchVersion
                            searchJob = coroutineScope.launch {
                                try {
                                    val matches = findWeatherPlaces(context, query)
                                    if (searchVersion == activeSearch) {
                                        results = matches
                                        if (matches.isEmpty()) searchError = "No places found. Try another search."
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    if (searchVersion == activeSearch) {
                                        searchError = "City search is unavailable. Try again or enter coordinates."
                                    }
                                } finally {
                                    if (searchVersion == activeSearch) searching = false
                                }
                            }
                        }
                    }
                    searchError?.let { WeatherMessage(it) }
                    if (results.isNotEmpty()) {
                        Text("Choose a location", color = InkyColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        results.forEach { place ->
                            Text(
                                place.description,
                                color = InkyColors.Ink,
                                fontSize = 15.sp,
                                modifier = Modifier.fillMaxWidth().border(1.dp, InkyColors.RuleSoft).clickable {
                                    selected = place
                                    city = place.city
                                    latitude = place.latitude.toString()
                                    longitude = place.longitude.toString()
                                    results = emptyList()
                                    validationError = null
                                }.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 12.dp)
                            )
                        }
                    }
                    selected?.let { WeatherMessage("Selected location · ${it.description}") }
                } else {
                    WeatherTextField("Location name", city, { city = it; validationError = null })
                    WeatherTextField("Latitude", latitude, { latitude = it; validationError = null })
                    WeatherTextField("Longitude", longitude, { longitude = it; validationError = null })
                }
                Text(
                    if (manualCoordinates) "Search for a city" else "Enter coordinates",
                    color = InkyColors.Ink,
                    fontSize = 14.sp,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable {
                        clearSearch()
                        manualCoordinates = !manualCoordinates
                        if (!manualCoordinates) selected = null
                        validationError = null
                    }.padding(vertical = 4.dp)
                )
                Text("Temperature", color = InkyColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TemperatureOption("°F", fahrenheit, Modifier.weight(1f)) { fahrenheit = true }
                    TemperatureOption("°C", !fahrenheit, Modifier.weight(1f)) { fahrenheit = false }
                }
                WeatherMessage("City search uses your device’s location search service. Weather requests send your selected coordinates to MET Norway.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Weather data from ", color = InkyColors.InkMuted, fontSize = 12.sp)
                    Text(
                        "MET Norway",
                        color = InkyColors.Ink,
                        fontSize = 12.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { openLink(WeatherRepository.ATTRIBUTION_URL) }
                    )
                    Text(" · ", color = InkyColors.InkMuted, fontSize = 12.sp)
                    Text(
                        "CC BY 4.0",
                        color = InkyColors.Ink,
                        fontSize = 12.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { openLink(WeatherRepository.LICENSE_URL) }
                    )
                }
                linkError?.let { WeatherMessage(it) }
            }
            validationError?.let {
                Spacer(Modifier.height(8.dp))
                WeatherMessage(it)
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                InkyOutlinedButton("Cancel", modifier = Modifier.heightIn(min = 48.dp), onClick = onDismiss)
                Spacer(Modifier.width(10.dp))
                InkySolidButton("Save", modifier = Modifier.heightIn(min = 48.dp)) {
                    val place = if (manualCoordinates) {
                        val lat = latitude.trim().replace('−', '-').replace(',', '.').toDoubleOrNull()
                        val lon = longitude.trim().replace('−', '-').replace(',', '.').toDoubleOrNull()
                        when {
                            city.isBlank() -> {
                                validationError = "Enter a location name."
                                null
                            }
                            lat == null || lon == null || !validCoordinates(lat, lon) -> {
                                validationError = "Enter a latitude from −90 to 90 and longitude from −180 to 180."
                                null
                            }
                            else -> WeatherPlace(city.trim(), city.trim(), lat, lon)
                        }
                    } else {
                        selected.also { if (it == null) validationError = "Find and select a city." }
                    }
                    if (place != null) {
                        val location = WeatherLocation(place.city, place.latitude, place.longitude, fahrenheit)
                        saveWeatherLocation(context, location, place.description)
                        onSave(location)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherTextField(label: String, value: String, onValueChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = InkyColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            cursorBrush = SolidColor(InkyColors.Ink),
            textStyle = TextStyle(color = InkyColors.Ink, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
                .border(1.dp, InkyColors.Ink, RoundedCornerShape(2.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun WeatherMessage(message: String) {
    Text(message, color = InkyColors.InkMuted, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
private fun TemperatureOption(label: String, selected: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    Box(
        modifier = modifier
            .border(1.dp, InkyColors.Ink, RoundedCornerShape(2.dp))
            .background(if (selected) InkyColors.Ink else InkyColors.Paper, RoundedCornerShape(2.dp))
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) InkyColors.Paper else InkyColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
