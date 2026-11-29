package com.iwankurnia.weather.data

import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.HourForecast
import com.iwankurnia.weather.model.Observation
import com.iwankurnia.weather.model.SampleData
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SnapshotCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val full = SampleData.dayPartlyCloudy.copy(
        hours = listOf(
            HourForecast(
                LocalDateTime.of(2026, 11, 1, 13, 0), 33.0, 39.0, 72, 27.0, Condition.PARTLY_CLOUDY, true,
                20, 0.0, 9.5, 12.0, 315, 20.0, usAqi = 156,
            ),
        ),
        observation = Observation("WIHH", "Jakarta/Halim", Instant.parse("2026-11-01T05:30:00Z"), 7.6),
    )

    @Test
    fun cache_emptyWhenNoFile() = runTest {
        assertNull(SnapshotCache(File(tmp.root, "cache.json")).snapshot())
    }

    @Test
    fun cache_roundTripsEverySnapshotField() = runTest {
        val file = File(tmp.root, "cache.json")
        SnapshotCache(file).save(PlaceTarget.Current.key, full)

        assertEquals(full, SnapshotCache(file).snapshot())
        assertFalse(File(tmp.root, "cache.json.tmp").exists())
    }

    @Test
    fun cache_keepsOnePerPlace() = runTest {
        val file = File(tmp.root, "cache.json")
        val bandung = PlaceTarget.Saved("b1", "Bandung", -6.9, 107.6)
        SnapshotCache(file).save(PlaceTarget.Current.key, SampleData.dayPartlyCloudy)
        SnapshotCache(file).save(bandung.key, SampleData.nightRain)

        val cache = SnapshotCache(file)
        assertEquals(SampleData.dayPartlyCloudy, cache.snapshot())
        assertEquals(SampleData.nightRain, cache.snapshot(bandung.key))
        assertNull(cache.snapshot("saved:gone"))

        cache.retainOnly(setOf(PlaceTarget.Current.key))
        assertNull(SnapshotCache(file).snapshot(bandung.key))
        assertEquals(SampleData.dayPartlyCloudy, SnapshotCache(file).snapshot())
    }

    @Test
    fun cache_versionOneFile_readsAsEmpty() = runTest {
        // What 1.0 wrote: one snapshot with a BMKG source and a kelurahan code.
        val file = File(tmp.root, "cache.json")
        file.writeText("""{"version":1,"snapshot":{"source":"BMKG"},"bmkg":null}""")
        assertNull(SnapshotCache(file).snapshot())

        // Saving over it works.
        SnapshotCache(file).save(PlaceTarget.Current.key, SampleData.nightRain)
        assertEquals(SampleData.nightRain, SnapshotCache(file).snapshot())
    }

    @Test
    fun cache_corruptFile_readsAsEmpty() = runTest {
        val file = File(tmp.root, "cache.json")
        file.writeText("{not json")
        assertNull(SnapshotCache(file).snapshot())
    }
}
