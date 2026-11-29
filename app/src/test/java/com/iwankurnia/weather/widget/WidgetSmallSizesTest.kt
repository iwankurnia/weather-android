package com.iwankurnia.weather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSmallSizesTest {

    @Test
    fun iconBackdrop_alwaysSetsTheIconOff() {
        // Over the wallpaper: the dark disc, day or night, in the widget and its preview alike.
        assertEquals(IconBackdrop.SHADOW, iconBackdropFor(widgetTextStyle(0), night = false))
        assertEquals(IconBackdrop.SHADOW, iconBackdropFor(widgetTextStyle(40), night = true))
        // On the light surface the white cloud needs the accent disc; the dark surface does not.
        assertEquals(IconBackdrop.TINT, iconBackdropFor(widgetTextStyle(100), night = false))
        assertEquals(IconBackdrop.TINT, iconBackdropFor(widgetTextStyle(41), night = false))
        assertEquals(IconBackdrop.NONE, iconBackdropFor(widgetTextStyle(100), night = true))
    }

    @Test
    fun oneRowLayouts_shedThePillBeforeItClips() {
        assertTrue(largeRowShowsFeels(390f))
        assertFalse(largeRowShowsFeels(200f))
        assertTrue(sceneRowShowsFeels(260f))
        assertFalse(sceneRowShowsFeels(200f))
        assertTrue(stripShowsFeels(250f))
        assertFalse(stripShowsFeels(150f))
        assertTrue(smallRowFeelsAsPill(240f))
        assertFalse(smallRowFeelsAsPill(150f))
    }

    @Test
    fun shortWidgets_tightenAndDropTheIcon() {
        assertTrue(isCompactRow(50f))
        assertFalse(isCompactRow(90f))
        assertTrue(smallMiniShowsIcon(100f))
        assertFalse(smallMiniShowsIcon(55f))
    }
}
