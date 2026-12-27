package com.inkylauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class WeatherRepositoryTest {
    @Test
    fun `parse temperatures, timestamps and symbols from hourly forecast`() {
        val report = parseWeatherForecast(
            """
            {
              "properties": {
                "timeseries": [
                  {
                    "time": "2026-12-27T15:00:00Z",
                    "data": {
                      "instant": { "details": { "air_temperature": 12.5 } },
                      "next_1_hours": { "summary": { "symbol_code": "partlycloudy_day" } },
                      "next_6_hours": { "summary": { "symbol_code": "cloudy" } }
                    }
                  },
                  {
                    "time": "2026-12-27T16:00:00Z",
                    "data": {
                      "instant": { "details": { "air_temperature": -2.1 } },
                      "next_6_hours": { "summary": { "symbol_code": "snow" } }
                    }
                  }
                ]
              }
            }
            """.trimIndent(),
            fetchedAt = 42L
        )

        assertEquals(
            WeatherReport(42L, listOf(
                WeatherHour(Instant.parse("2026-12-27T15:00:00Z").toEpochMilli(), 12.5, "partlycloudy_day"),
                WeatherHour(Instant.parse("2026-12-27T16:00:00Z").toEpochMilli(), -2.1, "snow")
            )),
            report
        )
    }

    @Test
    fun `skip invalid entries and retain valid temperature without a symbol`() {
        val report = parseWeatherForecast(
            """
            {"properties":{"timeseries":[
              {"time":"not-a-date", "data":{"instant":{"details":{"air_temperature":8}}}},
              {"time":"2026-12-27T15:00:00Z", "data":{"instant":{"details":{}}}},
              {"time":"2026-12-27T16:00:00Z", "data":{"instant":{"details":{"air_temperature":9}}}},
              {"time":"2026-12-27T16:00:00Z", "data":{"instant":{"details":{"air_temperature":10}}}}
            ]}}
            """.trimIndent(), 123L
        )
        assertEquals(WeatherReport(123L, listOf(
            WeatherHour(Instant.parse("2026-12-27T16:00:00Z").toEpochMilli(), 9.0, "")
        )), report)
        assertNull(parseWeatherForecast("{}", 123L))
        assertNull(parseWeatherForecast("invalid", 123L))
    }

    @Test
    fun `cache survives a round trip with metadata and an offline forecast`() {
        val entry = WeatherCacheEntry(
            report = WeatherReport(42L, listOf(WeatherHour(1000L, -2.5, "clearsky_night"))),
            nextRequestAt = 55L,
            lastModified = "Sun, 27 Dec 2026 08:30:00 GMT"
        )
        assertEquals(entry, decodeWeatherCache(encodeWeatherCache(entry)))
        assertEquals(WeatherCacheEntry(), decodeWeatherCache("garbage"))
        assertEquals(WeatherCacheEntry(nextRequestAt = 5L), decodeWeatherCache(encodeWeatherCache(WeatherCacheEntry(nextRequestAt = 5L))))
    }

    @Test
    fun `coordinates are validated and truncated to four decimal places`() {
        assertEquals(WeatherCoordinates("30.2671", "-97.7430"), weatherCoordinates(30.26719, -97.74309))
        assertEquals(WeatherCoordinates("0.0000", "0.0000"), weatherCoordinates(-0.00001, 0.0))
        assertNull(weatherCoordinates(90.1, 0.0))
        assertNull(weatherCoordinates(0.0, -181.0))
        assertNull(weatherCoordinates(Double.NaN, 0.0))
    }

    @Test
    fun `next request uses longest provider expiration and minimum interval`() {
        val now = 100_000L
        assertEquals(now + MIN_REQUEST_INTERVAL_MS, nextWeatherRequestAt(now, now, 0L, null, 0L))
        val laterExpiry = now + MIN_REQUEST_INTERVAL_MS + 5000
        assertEquals(laterExpiry, nextWeatherRequestAt(now, now, laterExpiry, "public, max-age=60", 0L))
        assertEquals(now + 6 * 60 * 60 * 1000L, nextWeatherRequestAt(now, now, 0L, "public, max-age=\"21600\"", 0L))
        assertEquals(now + MIN_REQUEST_INTERVAL_MS, nextWeatherRequestAt(now, now, 0L, "max-age=14400", 7200L))
    }
}
