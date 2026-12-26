package com.slatelauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CalendarEventItem(
    val id: Long,
    val title: String,
    val timeLabel: String,
    val dayLabel: String,
    val allDay: Boolean
)

sealed interface CalendarState {
    data object PermissionMissing : CalendarState
    data class Loaded(val events: List<CalendarEventItem>) : CalendarState
}

class CalendarRepository(private val context: Context) {
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun loadUpcoming(limit: Int = 4): CalendarState {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return CalendarState.PermissionMissing

        val nowMs = System.currentTimeMillis()
        val endMs = nowMs + 48L * 60L * 60L * 1000L
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, nowMs)
        ContentUris.appendId(uriBuilder, endMs)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY
        )

        val events = buildList {
            runCatching {
                context.contentResolver.query(
                    uriBuilder.build(),
                    projection,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                    val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                    val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                    val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                    while (cursor.moveToNext() && size < limit) {
                        val id = cursor.getLong(idIdx)
                        val title = cursor.getString(titleIdx)?.takeIf { it.isNotBlank() } ?: "(No title)"
                        val beginMs = cursor.getLong(beginIdx)
                        val allDay = cursor.getInt(allDayIdx) == 1
                        val zoned = Instant.ofEpochMilli(beginMs).atZone(zone)
                        val dayLabel = when (zoned.toLocalDate()) {
                            today -> "Today"
                            today.plusDays(1) -> "Tomorrow"
                            else -> zoned.format(DateTimeFormatter.ofPattern("EEE"))
                        }
                        val timeLabel = if (allDay) "All day" else zoned.format(timeFormatter)
                        add(CalendarEventItem(id, title, timeLabel, dayLabel, allDay))
                    }
                }
            }
        }
        return CalendarState.Loaded(events)
    }
}
