package com.iwankurnia.weather.ui.detail

import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.HourForecast
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.model.WeatherSnapshot
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailContentTest {
    private val today = LocalDate.of(2026, 11, 1)
    private val now = today.atTime(12, 41)

    /**
     * Two days of hours: hot and dry until 14:00 today, storms 14:00–17:00 (heaviest at 15:00),
     * UV above 3 from 09:00 to 14:00 peaking at 11 at 12:00, AQI worst at 08:00. Tomorrow is
     * dry and cooler, with no AQI.
     */
    private val snapshot: WeatherSnapshot = run {
        val hours = (0 until 48).map { i ->
            val t = today.atStartOfDay().plusHours(i.toLong())
            val h = t.hour
            val tomorrow = i >= 24
            val storm = !tomorrow && h in 14..16
            HourForecast(
                time = t,
                temperatureC = if (tomorrow) 28.0 else if (h in 10..13) 33.0 else 28.0,
                feelsLikeC = if (!tomorrow && h == 12) 39.5 else 31.0,
                humidityPct = if (h == 13) 59 else if (storm) 93 else 75,
                dewPointC = 24.0,
                condition = if (storm) Condition.THUNDERSTORM else Condition.PARTLY_CLOUDY,
                isDay = h in 6..17,
                rainChancePct = if (storm) 85 else 10,
                rainMm = if (!storm) 0.0 else if (h == 15) 6.0 else 3.0,
                uvIndex = when (h) { 12 -> 11.0; in 9..13 -> 6.0; else -> 1.0 },
                windKmh = if (h == 15) 25.0 else 10.0,
                windFromDeg = 315,
                gustKmh = if (h == 15) 38.0 else 15.0,
                usAqi = if (tomorrow) null else if (h == 8) 160 else 90,
            )
        }
        SampleData.dayPartlyCloudy.copy(hours = hours)
    }

    private fun detail(kind: DetailKind, date: LocalDate = today) = dayDetail(kind, snapshot, date, now)

    @Test
    fun conditions_todayShowsNowAndTheStorms() {
        val d = detail(DetailKind.CONDITIONS)
        assertEquals("33°", d.headline)
        assertEquals("Partly cloudy", d.caption)
        assertEquals("H 34° · L 25° · Feels like 39°", d.detail)
        assertEquals("Very hot, feeling like 40° around 12:00. Thunderstorms likely from about 14:00.", d.summary)
        assertEquals(24, d.hours.size)
    }

    @Test
    fun conditions_otherDayShowsHighAndLow() {
        val d = detail(DetailKind.CONDITIONS, today.plusDays(1))
        assertEquals("33° / 25°", d.headline)
        assertEquals("Warmest around 00:00 at 28°. No rain expected.", d.summary)
    }

    @Test
    fun uv_peakAndProtectionWindow() {
        val d = detail(DetailKind.UV)
        assertEquals("11", d.headline) // the sample's current UV
        assertEquals("Extreme", d.caption)
        assertEquals("Now · peaks at 11 around 12:00", d.detail)
        assertEquals("Use sun protection 09:00–14:00", d.banner)
        assertEquals("Extreme around midday, peaking at 11 at about 12:00.", d.summary)
    }

    @Test
    fun air_stationTodayForecastOtherDays() {
        val d = detail(DetailKind.AIR)
        assertEquals("156", d.headline)
        assertEquals("Unhealthy", d.caption)
        assertEquals("Station reading · Jakarta Selatan", d.detail)
        assertEquals("Unhealthy at its worst around 08:00 (160); best around 00:00 (90).", d.summary)
        assertTrue(d.credit.startsWith("Air quality: World Air Quality Index Project, Ministry of Environment"))

        // Tomorrow has no AQI, so the strip leaves it out.
        assertEquals(listOf(today), availableDates(DetailKind.AIR, snapshot).filter { it <= today.plusDays(1) })
        assertEquals(10, availableDates(DetailKind.RAINFALL, snapshot).size)

        val modelled = snapshot.copy(air = AirQuality(98, null, "Open-Meteo (CAMS)", modelled = true))
        assertEquals("Modelled for now", dayDetail(DetailKind.AIR, modelled, today, now).detail)
    }

    @Test
    fun humidity_values() {
        val d = detail(DetailKind.HUMIDITY)
        assertEquals("72%", d.headline)
        // SampleData's current dew point is 27°.
        assertEquals("Oppressive", d.caption)
        assertEquals("The dew point is 27° right now.", d.detail)
        assertEquals("Humidity from 59% around 13:00 to 93% around 14:00. Oppressive overall.", d.summary)
        assertEquals("Comfortable", dewComfort(12.0))
        assertEquals("Dry", dewComfort(4.0))
    }

    @Test
    fun wind_beaufortAndGusts() {
        val d = detail(DetailKind.WIND)
        assertEquals("12 km/h", d.headline)
        assertEquals("From NW · gusts 20 km/h", d.caption)
        assertEquals("Force 3 · Gentle breeze", d.detail)
        assertEquals("Strongest around 15:00 at 25 km/h from NW. Gusts up to 38 km/h around 15:00.", d.summary)
        assertEquals(0 to "Calm", beaufort(0.5))
        assertEquals(12 to "Hurricane", beaufort(130.0))
    }

    @Test
    fun rainfall_totalBannerAndSummary() {
        val d = detail(DetailKind.RAINFALL)
        assertEquals("12 mm", d.headline) // no daily total in the sample, so the hours: 3 + 6 + 3
        assertEquals("Expected today · up to 40% chance", d.caption)
        assertEquals("Next rain expected around 14:00", d.banner)
        assertEquals("Rain from about 14:00, heaviest around 15:00 (6 mm). Easing by 17:00.", d.summary)

        val tomorrow = detail(DetailKind.RAINFALL, today.plusDays(1))
        assertEquals("No rain expected", tomorrow.banner)
        assertEquals("Dry all day.", tomorrow.summary)

        val soon = snapshot.copy(summary = "Rain starting in about 20 minutes.")
        assertEquals("Rain starting in about 20 minutes", dayDetail(DetailKind.RAINFALL, soon, today, now).banner)
    }

    @Test
    fun sun_todayAndFacts() {
        val d = detail(DetailKind.SUN)
        // SampleData's day row has no sun times, so the solar calculation fills in.
        assertTrue(d.caption, d.caption.startsWith("Sunset · sunrise was 05:"))
        assertEquals(6, d.facts.size)
        assertEquals("First light", d.facts[2].first)
        assertTrue(d.facts[5].second, d.facts[5].second.endsWith("longer") || d.facts[5].second == "Same length")
        assertTrue(d.summary.startsWith("Solar noon at 11:"))
    }

    @Test
    fun dayHeading_todayAndOther() {
        assertEquals("Today · Sunday 1 November", dayHeading(today, today))
        assertEquals("Monday 2 November", dayHeading(today.plusDays(1), today))
    }

    @Test
    fun aheadLimitsTodaysLookToTheComingHours() {
        // At 18:30 the storms are over: no more rain today.
        val evening = dayDetail(DetailKind.RAINFALL, snapshot, today, LocalDateTime.of(today, java.time.LocalTime.of(18, 30)))
        assertEquals("No rain expected for the rest of today", evening.banner)
    }

    @Test
    fun wind_calmSaysItOnce() {
        val calm = snapshot.copy(now = snapshot.now.copy(windKmh = 0.0))
        val d = dayDetail(DetailKind.WIND, calm, today, now)
        assertEquals("Calm", d.headline)
        assertEquals("", d.caption)
        assertEquals("Force 0 · no wind right now", d.detail)
    }

    @Test
    fun humidity_comfortFollowsTheShownDewPoint() {
        // 23.6° shows as 24°, so it reads "Oppressive", not "Muggy".
        assertEquals("Oppressive", dewComfort(23.6))
        assertEquals("Muggy", dewComfort(23.4))
    }

    @Test
    fun rainfall_currentHourCountsOnlyIfTheHeroShowsRain() {
        // 14:20, the storm hour is under way but the hero (SampleData) shows partly cloudy:
        // the next rainy hour after it is 15:00.
        assertEquals("Next rain expected around 15:00", dayDetail(DetailKind.RAINFALL, snapshot, today, today.atTime(14, 20)).banner)
        // With the hero showing rain, the current hour counts.
        val raining = snapshot.copy(now = snapshot.now.copy(condition = Condition.RAIN))
        assertEquals("Next rain expected around 14:00", dayDetail(DetailKind.RAINFALL, raining, today, today.atTime(14, 20)).banner)
        // Conditions uses the same rule.
        assertTrue(dayDetail(DetailKind.CONDITIONS, snapshot, today, today.atTime(14, 20)).summary.endsWith("Thunderstorms likely from about 15:00."))
    }
}
