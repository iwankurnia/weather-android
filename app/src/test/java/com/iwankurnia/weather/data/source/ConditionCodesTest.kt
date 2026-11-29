package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.model.Condition
import org.junit.Assert.assertEquals
import org.junit.Test

class ConditionCodesTest {
    @Test
    fun conditionCodes_wmoTable() {
        val clearSky = 10_000.0
        val expectations = buildMap {
            put(0, Condition.CLEAR)
            put(1, Condition.PARTLY_CLOUDY)
            put(2, Condition.PARTLY_CLOUDY)
            put(3, Condition.CLOUDY)
            put(45, Condition.HAZE)
            put(48, Condition.HAZE)
            (51..67).forEach { put(it, Condition.RAIN) }
            (80..82).forEach { put(it, Condition.RAIN) }
            (95..99).forEach { put(it, Condition.THUNDERSTORM) }
            put(71, Condition.CLOUDY)
            put(999, Condition.CLOUDY)
        }
        expectations.forEach { (code, expected) ->
            assertEquals("WMO $code", expected, wmoCondition(code, clearSky, raining = false))
        }
    }

    @Test
    fun conditionCodes_wmoLowVisibilityWithoutRain_isHaze() {
        assertEquals(Condition.HAZE, wmoCondition(3, 4000.0, raining = false))
        assertEquals(Condition.HAZE, wmoCondition(0, 4999.0, raining = false))
    }

    @Test
    fun conditionCodes_wmoLowVisibilityWhileRaining_keepsCode() {
        assertEquals(Condition.CLOUDY, wmoCondition(3, 4000.0, raining = true))
        assertEquals(Condition.RAIN, wmoCondition(61, 2000.0, raining = false))
        assertEquals(Condition.CLOUDY, wmoCondition(3, 5000.0, raining = false))
        assertEquals(Condition.CLOUDY, wmoCondition(3, null, raining = false))
    }

    @Test
    fun conditionCodes_metarWeatherWinsOverCloud() {
        assertEquals(Condition.THUNDERSTORM, metarCondition("TSRA", "BKN", 8.0))
        assertEquals(Condition.THUNDERSTORM, metarCondition("-TSRA BR", "SCT", 3.0))
        assertEquals(Condition.RAIN, metarCondition("-RA", "FEW", 10.0))
        assertEquals(Condition.RAIN, metarCondition("SHRA", "SCT", 10.0))
        assertEquals(Condition.RAIN, metarCondition("DZ", "OVC", 10.0))
        assertEquals(Condition.HAZE, metarCondition("HZ", "FEW", 6.0))
        assertEquals(Condition.HAZE, metarCondition("BR", "SCT", 4.0))
        assertEquals(Condition.CLOUDY, metarCondition("-SN", "OVC", 3.0))
    }

    @Test
    fun conditionCodes_metarVicinityIsIgnored() {
        assertEquals(Condition.PARTLY_CLOUDY, metarCondition("VCSH", "SCT", 10.0))
        assertEquals(Condition.CLEAR, metarCondition("VCTS", "FEW", 10.0))
    }

    @Test
    fun conditionCodes_metarCloudCover() {
        listOf("SKC", "CLR", "NSC", "NCD", "CAVOK", "FEW").forEach {
            assertEquals(it, Condition.CLEAR, metarCondition(null, it, 10.0))
        }
        assertEquals(Condition.PARTLY_CLOUDY, metarCondition(null, "SCT", 10.0))
        assertEquals(Condition.CLOUDY, metarCondition(null, "BKN", 10.0))
        assertEquals(Condition.CLOUDY, metarCondition("", "OVC", 10.0))
    }

    @Test
    fun conditionCodes_metarLowVisibilityDry_isHaze_andNothingKnown_isNull() {
        // Jakarta often reports 4–5 km in haze without a weather group.
        assertEquals(Condition.HAZE, metarCondition(null, "FEW", 4.0))
        assertEquals(Condition.CLEAR, metarCondition(null, "FEW", 8.0))
        assertEquals(null, metarCondition(null, null, null))
        assertEquals(null, metarCondition(null, "OVX?", 10.0))
    }
}
