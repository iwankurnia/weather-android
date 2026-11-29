package com.iwankurnia.weather.domain

import com.iwankurnia.weather.data.source.MetarParser
import com.iwankurnia.weather.data.source.MetarReport
import com.iwankurnia.weather.data.source.OmDay
import com.iwankurnia.weather.data.source.OmHour
import com.iwankurnia.weather.data.source.OmQuarter
import com.iwankurnia.weather.data.source.OpenMeteoForecast
import com.iwankurnia.weather.data.source.OpenMeteoParser
import com.iwankurnia.weather.data.source.fixture
import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.Place
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotMergerTest {

    private val today = LocalDate.of(2026, 11, 1)
    private val jakarta = Place("Kemayoran", -6.16, 106.85, "Asia/Jakarta")

    /** 11:30 in Jakarta. */
    private val fetchedAt = Instant.parse("2026-11-01T04:30:00Z")

    private fun at(dayOffset: Long, hour: Int): LocalDateTime = today.plusDays(dayOffset).atTime(hour, 0)

    /**
     * Hourly from yesterday 00:00 for 11 days, 30° (humidity 75%, dew point 24°) except 12:00
     * today, which is 32°; ten days from today with sunrise 05:30 and sunset 17:45.
     */
    private fun om(
        quarters: List<OmQuarter> = emptyList(),
        edit: (OmHour) -> OmHour = { it },
    ): OpenMeteoForecast {
        val first = at(-1, 0)
        val hours = (0 until 11 * 24).map { i ->
            val t = first.plusHours(i.toLong())
            edit(
                OmHour(
                    time = t,
                    temperatureC = if (t == at(0, 12)) 32.0 else 30.0,
                    apparentC = if (t == at(0, 12)) 35.0 else 33.0,
                    humidityPct = 75,
                    weatherCode = 2,
                    condition = Condition.PARTLY_CLOUDY,
                    rainChancePct = 10,
                    precipitationMm = 0.5,
                    visibilityM = 20_000.0,
                    uvIndex = 6.0,
                    dewPointC = 24.0,
                    windKmh = 10.0,
                    windFromDeg = 90,
                    gustKmh = 20.0,
                    isDay = t.hour in 6..17,
                ),
            )
        }
        val days = (0 until 10L).map { d ->
            OmDay(
                today.plusDays(d), 25.0, 33.0, 80, Condition.RAIN, 70, 4.0 + d, 9.0,
                LocalTime.of(5, 30), LocalTime.of(17, 45),
            )
        }
        return OpenMeteoForecast(
            zoneId = "Asia/Jakarta",
            hours = hours,
            days = days,
            modelledUsAqi = 163,
            quarters = quarters,
            hourlyAqi = mapOf(at(0, 12) to 140),
        )
    }

    private fun metar(
        observedAt: Instant = Instant.parse("2026-11-01T04:00:00Z"),
        temperatureC: Double = 33.0,
        dewPointC: Double? = 25.0,
        distanceKm: Double = 8.0,
        condition: Condition? = Condition.CLOUDY,
    ) = MetarReport(
        "WIHH", "Jakarta/Halim", -6.27, 106.89, observedAt, temperatureC, dewPointC,
        windFromDeg = 200, windKmh = 7.4, gustKmh = null, visibilityKm = 8.0, condition = condition, distanceKm = distanceKm,
    )

    private fun merge(
        om: OpenMeteoForecast = om(),
        metar: MetarReport? = null,
        place: Place = jakarta,
        at: Instant = fetchedAt,
        air: AirQuality? = null,
    ) = SnapshotMerger.merge(place, om, metar, air, at)

    @Test
    fun merge_withoutStation_nowIsTheBlendInterpolated() {
        val s = merge()

        // 11:30 sits halfway between 30° at 11:00 and 32° at 12:00.
        assertEquals(31.0, s.now.temperatureC, 1e-9)
        assertEquals(34.0, s.now.feelsLikeC, 1e-9)
        assertEquals(75, s.now.humidityPct)
        assertEquals(Condition.PARTLY_CLOUDY, s.now.condition)
        assertEquals(10.0, s.now.windKmh, 1e-9)
        assertTrue(s.now.isDay)
        assertNull(s.observation)
    }

    @Test
    fun merge_freshNearbyStation_setsNowAndFadesOverThreeHours() {
        // Station at 11:00 local says 33°, the models said 30°: 3° warmer.
        val s = merge(metar = metar())

        assertEquals(34.0, s.now.temperatureC, 1e-9) // 31 + 3
        assertEquals(37.0, s.now.feelsLikeC, 1e-9) // 34 + 3
        // Dew point 24 + 1 = 25 at 34° → humidity from the dew point.
        assertEquals(relativeHumidityPct(34.0, 25.0), s.now.humidityPct)
        assertEquals(Condition.CLOUDY, s.now.condition)
        assertEquals(7.4, s.now.windKmh, 1e-9)
        assertEquals(200, s.now.windFromDeg)
        assertEquals("WIHH", s.observation?.stationId)

        fun hour(h: Int) = s.hours.single { it.time == at(0, h) }
        // 12:00 is half an hour ahead: 5/6 of the difference remains.
        assertEquals(32.0 + 3.0 * (1 - 0.5 / 3), hour(12).temperatureC, 1e-9)
        // 14:00 (2.5 h ahead): 1/6 remains; 15:00 (3.5 h): none.
        assertEquals(30.0 + 3.0 * (1 - 2.5 / 3), hour(14).temperatureC, 1e-9)
        assertEquals(30.0, hour(15).temperatureC, 1e-9)
        // Hours already past are left as the models had them.
        assertEquals(30.0, hour(10).temperatureC, 1e-9)
        assertEquals(75, hour(10).humidityPct)
    }

    @Test
    fun merge_staleOrDistantStation_isIgnored() {
        val old = merge(metar = metar(observedAt = Instant.parse("2026-11-01T02:50:00Z")))
        assertNull(old.observation)
        assertEquals(31.0, old.now.temperatureC, 1e-9)

        val far = merge(metar = metar(distanceKm = 30.0))
        assertNull(far.observation)

        // Up to ten minutes "ahead" is clock skew and still used.
        assertNotNull(merge(metar = metar(observedAt = Instant.parse("2026-11-01T04:35:00Z"))).observation)
    }

    @Test
    fun merge_stationWithoutConditionOrDewPoint_keepsTheModels() {
        val s = merge(metar = metar(condition = null, dewPointC = null))

        assertEquals(Condition.PARTLY_CLOUDY, s.now.condition)
        assertEquals(34.0, s.now.temperatureC, 1e-9)
        assertEquals(relativeHumidityPct(34.0, 24.0), s.now.humidityPct)
    }

    @Test
    fun merge_stepsAreHourlyFromNowAndTheFirstAgreesWithTheHero() {
        val s = merge(metar = metar())

        assertEquals(24, s.steps.size)
        assertEquals(at(0, 11), s.steps.first().time)
        assertEquals(at(1, 10), s.steps.last().time)
        assertEquals(s.now.temperatureC, s.steps.first().temperatureC, 1e-9)
        assertEquals(s.now.condition, s.steps.first().condition)
        assertFalse(s.steps.single { it.time == at(0, 20) }.isDay)
    }

    @Test
    fun merge_daysDetailsAndSeries() {
        val s = merge()

        assertEquals(10, s.days.size)
        assertEquals(today, s.days.first().date)
        assertEquals(4.0, s.days.first().rainMm!!, 1e-9)
        assertEquals(9.0, s.days.first().uvMax!!, 1e-9)
        assertEquals(LocalTime.of(17, 45), s.days.first().sunset)
        assertEquals(33.0, s.todayHighC, 1e-9)
        assertEquals(25.0, s.todayLowC, 1e-9)

        assertEquals(5.0, s.details.rainTomorrowMm!!, 1e-9)
        assertEquals(24 * 0.5, s.details.rainLast24hMm!!, 1e-9)
        assertEquals(6.0, s.details.uvIndex!!, 1e-9)
        assertEquals(24.0, s.details.dewPointC!!, 1e-9)
        assertEquals(LocalTime.of(5, 30), s.details.sunrise)

        assertEquals(11 * 24, s.hours.size)
        assertEquals(140, s.hours.single { it.time == at(0, 12) }.usAqi)
        assertNull(s.hours.single { it.time == at(0, 13) }.usAqi)
        assertEquals(163, s.air?.usAqi)
        assertTrue(s.air!!.modelled)
    }

    @Test
    fun merge_todaysHighAndLowIncludeNow() {
        val s = merge(metar = metar(temperatureC = 38.0))
        assertEquals(s.now.temperatureC, s.todayHighC, 1e-9)
    }

    @Test
    fun merge_stationAirBeatsTheModel() {
        val station = AirQuality(156, "Jakarta Selatan", "Ministry of Environment", modelled = false)
        assertEquals(station, merge(air = station).air)
    }

    @Test
    fun merge_summaryPrefersTheNextRainLine() {
        val dry = merge(om = om(edit = { it.copy(rainChancePct = 0) }))
        assertEquals("Dry for the next few hours.", dry.summary)

        val quarters = (0 until 12).map { i ->
            OmQuarter(at(0, 11).plusMinutes(15L * i), if (i >= 4) 0.8 else 0.0)
        }
        // Rain from 12:00, now 11:30.
        assertEquals("Rain starting in about 30 minutes.", merge(om = om(quarters)).summary)
    }

    @Test
    fun merge_usesThePlacesTimeZone() {
        // The same instant is 13:30 in Tokyo and 04:30 in London.
        val tokyo = merge(place = jakarta.copy(zoneId = "Asia/Tokyo"))
        assertEquals(at(0, 13), tokyo.steps.first().time)

        val london = merge(place = jakarta.copy(zoneId = "Europe/London"))
        assertEquals(at(0, 4), london.steps.first().time)
        assertFalse(london.now.isDay)
    }

    @Test
    fun merge_lateEveningCrossesMidnight() {
        // 23:30 local: the row runs into tomorrow and "today" is still today.
        val s = merge(at = Instant.parse("2026-11-01T16:30:00Z"))
        assertEquals(at(0, 23), s.steps.first().time)
        assertEquals(at(1, 0), s.steps[1].time)
        assertEquals(today, s.days.first().date)
        assertFalse(s.now.isDay)
    }

    @Test
    fun merge_realJakartaResponses() {
        val om = OpenMeteoParser.parse(fixture("openmeteo_multi_jakarta.json"), fixture("openmeteo_air_hourly.json"))
        val metar = MetarParser.nearest(fixture("metar_jakarta.json"), -6.2088, 106.8456, METAR_MAX_KM)
        // 23:20 in Jakarta, 20 minutes after Halim's 16:00Z report.
        val s = SnapshotMerger.merge(
            Place("Menteng", -6.2088, 106.8456, om.zoneId), om, metar, null, Instant.parse("2026-11-29T16:20:00Z"),
        )

        assertEquals("WIHH", s.observation?.stationId)
        assertEquals(LocalDateTime.of(2026, 11, 29, 23, 0), s.steps.first().time)
        assertFalse(s.now.isDay)
        // Halim said 26° and 89%; the corrected "now" must stay close to that.
        assertEquals(26.0, s.now.temperatureC, 1.0)
        assertEquals(89.0, s.now.humidityPct.toDouble(), 4.0)
        assertEquals(Condition.CLEAR, s.now.condition)
        assertEquals(10, s.days.size)
        assertEquals(150, s.air?.usAqi)
    }

    @Test(expected = IllegalArgumentException::class)
    fun merge_noHours_throws() {
        merge(om = om().copy(hours = emptyList()))
    }
}
