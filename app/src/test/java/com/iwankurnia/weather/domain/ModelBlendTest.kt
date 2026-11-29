package com.iwankurnia.weather.domain

import com.iwankurnia.weather.model.Condition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelBlendTest {
    @Test
    fun median_oddEvenAndMissing() {
        assertEquals(29.7, ModelBlend.median(listOf(28.8, 28.7, 29.7, 32.6, 30.0))!!, 1e-9)
        assertEquals(2.5, ModelBlend.median(listOf(4.0, 1.0, null, 2.0, 3.0))!!, 1e-9)
        assertEquals(5.65, ModelBlend.median(listOf(5.65, null, null))!!, 1e-9)
        assertNull(ModelBlend.median(listOf(null, null)))
        assertNull(ModelBlend.median(emptyList()))
        assertEquals(1.0, ModelBlend.median(listOf(1.0, Double.NaN))!!, 1e-9)
    }

    @Test
    fun mode_mostCommonWins() {
        val votes = listOf(Condition.RAIN, Condition.RAIN, Condition.RAIN, Condition.CLOUDY, Condition.RAIN)
        assertEquals(Condition.RAIN, ModelBlend.mode(votes, Condition.CLOUDY))
    }

    @Test
    fun mode_tieGoesToPreferredThenToTheMoreSevere() {
        val tie = listOf(Condition.CLEAR, Condition.RAIN, Condition.CLEAR, Condition.RAIN, null)
        assertEquals(Condition.CLEAR, ModelBlend.mode(tie, preferred = Condition.CLEAR))
        assertEquals(Condition.RAIN, ModelBlend.mode(tie, preferred = Condition.CLOUDY))
        assertEquals(Condition.RAIN, ModelBlend.mode(tie, preferred = null))
        assertNull(ModelBlend.mode(listOf(null, null), Condition.CLEAR))
    }

    @Test
    fun direction_isAVectorAverageWeightedBySpeed() {
        // 350° and 10° average to north, not south.
        assertEquals(0, ModelBlend.direction(listOf(350.0, 10.0), listOf(5.0, 5.0)))
        // A strong east wind outweighs a light west one.
        assertEquals(90, ModelBlend.direction(listOf(90.0, 270.0), listOf(20.0, 2.0)))
        // The Jakarta fixture's 13:00 hour (checked by hand: 20°).
        assertEquals(
            20,
            ModelBlend.direction(listOf(328.0, 43.0, 358.0, 54.0, 45.0), listOf(6.5, 7.9, 25.2, 11.1, 13.2)),
        )
        assertEquals(180, ModelBlend.direction(listOf(null, 180.0), listOf(null, null)))
        assertNull(ModelBlend.direction(listOf(null), listOf(3.0)))
    }

    @Test
    fun direction_exactlyOpposite_fallsBackToTheFirst() {
        assertEquals(90, ModelBlend.direction(listOf(90.0, 270.0), listOf(5.0, 5.0)))
    }
}
