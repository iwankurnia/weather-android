package com.iwankurnia.weather.data

import com.iwankurnia.weather.model.SampleData
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlacesStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val file get() = File(tmp.root, "places.json")

    private fun store(cache: SnapshotCache? = null) = PlacesStore(file, cache)

    @Test
    fun store_emptyWhenNoFile() = runTest {
        val state = store().load()

        assertEquals(emptyList<SavedPlace>(), state.places)
        assertEquals(CURRENT_PLACE_ID, state.lastShown)
        assertEquals(PlaceTarget.Current, state.lastShownTarget)
    }

    @Test
    fun store_addsInOrderAndRoundTrips() = runTest {
        val first = store()
        val bandung = first.add("Bandung", "West Java, Indonesia", -6.92222, 107.60694)
        val london = first.add("London", "England, United Kingdom", 51.50853, -0.12574)

        assertEquals(listOf(bandung, london), first.state.value.places)
        assertTrue(bandung.id.isNotBlank() && bandung.id != london.id)
        assertFalse(File(tmp.root, "places.json.tmp").exists())

        val reread = store().load()
        assertEquals(listOf(bandung, london), reread.places)
        assertEquals("West Java, Indonesia", reread.places.first().region)
    }

    @Test
    fun store_addKeepsAGivenId() = runTest {
        val place = store().add("Bandung", "West Java, Indonesia", -6.92222, 107.60694, id = "preview-1")

        assertEquals("preview-1", place.id)
        assertEquals(PlaceTarget.Saved("preview-1", "Bandung", -6.92222, 107.60694), place.target)
    }

    @Test
    fun store_addingTheSamePlaceTwiceKeepsOne() = runTest {
        val s = store()
        val first = s.add("Bandung", "West Java, Indonesia", -6.92222, 107.60694)
        val again = s.add("Bandung", "West Java, Indonesia", -6.92230, 107.60700)

        assertEquals(first, again)
        assertEquals(1, s.state.value.places.size)
    }

    @Test
    fun store_removeDropsPlaceAndItsSnapshot() = runTest {
        val cache = SnapshotCache(File(tmp.root, "cache.json"))
        val s = store(cache)
        val a = s.add("Bandung", "West Java, Indonesia", -6.9, 107.6)
        val b = s.add("London", "England, United Kingdom", 51.5, -0.1)
        cache.save(PlaceTarget.Current.key, SampleData.dayPartlyCloudy)
        cache.save(a.target.key, SampleData.nightRain)
        cache.save(b.target.key, SampleData.nightRain)
        s.setLastShown(a.id)

        s.remove(a.id)

        assertEquals(listOf(b), s.state.value.places)
        // The removed place was on screen, so the app falls back to the current location.
        assertEquals(CURRENT_PLACE_ID, s.state.value.lastShown)
        assertNull(cache.snapshot(a.target.key))
        assertNotNull(cache.snapshot(b.target.key))
        assertNotNull(cache.snapshot(PlaceTarget.Current.key))
        assertEquals(listOf(b), store().load().places)
    }

    @Test
    fun store_pruneCacheDropsSnapshotsOfUnsavedPlaces() = runTest {
        val cache = SnapshotCache(File(tmp.root, "cache.json"))
        val s = store(cache)
        val kept = s.add("London", "England, United Kingdom", 51.5, -0.1)
        cache.save(kept.target.key, SampleData.nightRain)
        cache.save("saved:preview", SampleData.nightRain)

        s.pruneCache()

        assertNull(cache.snapshot("saved:preview"))
        assertNotNull(cache.snapshot(kept.target.key))
    }

    @Test
    fun store_reorders() = runTest {
        val s = store()
        val a = s.add("A", "", 1.0, 1.0)
        val b = s.add("B", "", 2.0, 2.0)
        val c = s.add("C", "", 3.0, 3.0)

        s.reorder(listOf(c.id, a.id, b.id))
        assertEquals(listOf(c, a, b), s.state.value.places)
        assertEquals(listOf(c, a, b), store().load().places)

        // Unknown ids are ignored and places left out keep their place at the end.
        s.reorder(listOf("nope", b.id))
        assertEquals(listOf(b, c, a), s.state.value.places)
    }

    @Test
    fun store_setLastShown() = runTest {
        val s = store()
        val a = s.add("A", "", 1.0, 1.0)

        assertTrue(s.setLastShown(a.id))
        assertFalse(s.setLastShown(a.id))
        assertFalse(s.setLastShown("gone"))
        assertEquals(a.id, s.state.value.lastShown)
        assertEquals(a.target, s.state.value.lastShownTarget)

        val reread = store().load()
        assertEquals(a.id, reread.lastShown)
        assertTrue(store().setLastShown(CURRENT_PLACE_ID))
        assertEquals(PlaceTarget.Current, store().load().lastShownTarget)
    }

    @Test
    fun store_corruptFileReadsAsEmptyAndRecovers() = runTest {
        file.writeText("{ not json")
        val s = store()

        assertEquals(PlacesState(), s.load())

        val a = s.add("A", "", 1.0, 1.0)
        assertEquals(listOf(a), store().load().places)
    }

    @Test
    fun store_skipsBrokenEntries() = runTest {
        file.writeText(
            """{"version":1,"lastShown":"x","places":[
              {"id":"ok","name":"Bandung","region":"West Java, Indonesia","latitude":-6.9,"longitude":107.6},
              {"id":"","name":"No id","region":"","latitude":1.0,"longitude":1.0},
              {"id":"ok","name":"Duplicate","region":"","latitude":2.0,"longitude":2.0},
              {"id":"far","name":"Off the map","region":"","latitude":123.0,"longitude":1.0}
            ]}""",
        )

        val state = store().load()

        assertEquals(listOf("ok"), state.places.map { it.id })
        // The last-shown id no longer matches a place, so it reads as the current location.
        assertEquals(PlaceTarget.Current, state.lastShownTarget)
    }

    @Test
    fun store_inMemoryWithoutFile() = runTest {
        val s = PlacesStore(file = null)
        val a = s.add("A", "", 1.0, 1.0)

        assertEquals(listOf(a), s.load().places)
    }
}
