package com.iwankurnia.weather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scene widget's moon and stars keep out of the text (audit 16). */
class SceneSkyTest {

    private val text = SceneText(
        area = "Pasar Manggis",
        today = "Partly cloudy · H26° L26°",
        temperature = "26°",
        feels = "Feels 27°",
        staleHint = null,
        summary = "Rain likely from around 02:00.",
    )

    /** Design units: the scene is 150 tall and as wide as the widget's shape. */
    private fun units(widthDp: Float, heightDp: Float) = widthDp * 150f / heightDp to 150f

    @Test
    fun moon_staysAtTheMockupSpotWithNoText() {
        assertEquals(263f to 35f, sceneMoonCentre(310f, 150f, emptyList()))
    }

    @Test
    fun moon_movesOffAZone_andGoesWhenNothingIsFree() {
        val topRight = SceneZone(0.6f, 0f, 1f, 0.5f)
        val (x, y) = requireNotNull(sceneMoonCentre(310f, 150f, listOf(topRight)))
        assertFalse(topRight.touchesCircle(x, y, 15f, 310f, 150f))
        assertNull(sceneMoonCentre(310f, 150f, listOf(SceneZone(0f, 0f, 1f, 1f))))
    }

    @Test
    fun textZones_coverTheLabelsTheClockAndThePill() {
        val zones = sceneTextZones(widthDp = 330f, heightDp = 150f, fontScale = 1f, text = text)
        // Area, today, time, date, temperature, pill.
        assertEquals(6, zones.size)
        val (w, h) = units(330f, 150f)
        // A point on the "Partly cloudy · H26° L26°" label, and one on the "Feels" pill.
        assertTrue(zones.any { it.touchesCircle(w - 30f, 22f, 1f, w, h) })
        assertTrue(zones.any { it.touchesCircle(w - 40f, 104f, 1f, w, h) })
        // The roomy card adds the summary along the bottom.
        assertEquals(7, sceneTextZones(360f, 225f, 1f, text).size)
        // One row: time, temperature and pill.
        assertEquals(3, sceneTextZones(330f, 100f, 1f, text).size)
        assertTrue(sceneTextZones(0f, 100f, 1f, text).isEmpty())
    }

    @Test
    fun moonAndStars_neverTouchText_atTheUsualSizes() {
        val sizes = listOf(330f to 150f, 360f to 225f, 250f to 130f, 300f to 100f, 390f to 190f, 330f to 150f)
        for ((index, size) in sizes.withIndex()) {
            val (widthDp, heightDp) = size
            val fontScale = if (index == sizes.lastIndex) 1.3f else 1f
            val zones = sceneTextZones(widthDp, heightDp, fontScale, text)
            val (w, h) = units(widthDp, heightDp)
            val moon = sceneMoonCentre(w, h, zones)
            if (index < 2) assertNotNull("moon at $size", moon)
            moon?.let { (x, y) -> assertTrue("moon at $size", zones.none { it.touchesCircle(x, y, 15f, w, h) }) }
            for ((x, y, r) in sceneStars(w, h, zones, moon)) {
                assertTrue("star at $size", zones.none { it.touchesCircle(x, y, r, w, h) })
            }
        }
    }

    @Test
    fun stars_dropTheOneOnThePill() {
        // The mockup's star at 88% across, 66% down landed in the "Feels" pill on a 4×2 scene.
        val zones = sceneTextZones(360f, 225f, 1f, text)
        val (w, h) = units(360f, 225f)
        val stars = sceneStars(w, h, zones, moon = null)
        assertTrue(stars.size < 5)
        assertEquals(5, sceneStars(w, h, emptyList(), moon = null).size)
    }
}
