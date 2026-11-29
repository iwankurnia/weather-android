package com.iwankurnia.weather.widget

/**
 * Layouts the 4×2 widget switches between as it is resized: one row when short (4×1), a
 * narrower card without the condition text (3×2), the agreed card (4×2), and a roomier card
 * with bigger type and the forecast summary when there is space (4×3 and up).
 */
internal enum class LargeLayout { ROW, NARROW, STANDARD, ROOMY }

/**
 * Layouts the 2×2 widget switches between: icon and temperature only (1×1, or one cell wide),
 * a single row (2×1 and wider), the agreed card (2×2), and bigger type with today's high and
 * low (3×3 and up).
 */
internal enum class SmallLayout { MINI, ROW, STANDARD, ROOMY }

/**
 * Below this size (dp) a widget is one cell tall or wide. The two-row cards need about 120 dp,
 * and one Pixel-launcher cell is ~103 dp, so the cut-off sits just above that.
 */
private const val ONE_ROW_MAX_DP = 120f

internal fun largeLayoutFor(widthDp: Float, heightDp: Float): LargeLayout = when {
    heightDp < ONE_ROW_MAX_DP -> LargeLayout.ROW
    widthDp < 240f -> LargeLayout.NARROW
    widthDp >= 270f && heightDp >= 170f -> LargeLayout.ROOMY
    else -> LargeLayout.STANDARD
}

internal fun smallLayoutFor(widthDp: Float, heightDp: Float): SmallLayout = when {
    widthDp < ONE_ROW_MAX_DP -> SmallLayout.MINI
    heightDp < ONE_ROW_MAX_DP -> SmallLayout.ROW
    widthDp >= 170f && heightDp >= 170f -> SmallLayout.ROOMY
    else -> SmallLayout.STANDARD
}

/*
 * Small sizes. Every widget can be resized down to about one cell (40–50 dp), smaller than the
 * one-row layouts were drawn for, so they shed parts in a fixed order rather than clip them.
 */

/** One-row layouts shorter than this (dp) tighten their padding and type so nothing is clipped. */
private const val COMPACT_ROW_MAX_DP = 64f

internal fun isCompactRow(heightDp: Float): Boolean = heightDp < COMPACT_ROW_MAX_DP

/** The large widget's one-row layout keeps the "feels like" pill only where it fits beside the time. */
internal fun largeRowShowsFeels(widthDp: Float): Boolean = widthDp >= 290f

/** The scene widget's one-row layout has no icon, so its pill fits a little narrower. */
internal fun sceneRowShowsFeels(widthDp: Float): Boolean = widthDp >= 250f

/** The strip keeps the pill down to about two cells wide; the summary goes first ([stripShowsSummary]). */
internal fun stripShowsFeels(widthDp: Float): Boolean = widthDp >= 200f

/** The small widget's one-row layout swaps the pill for plain "Feels 39°" text when narrow. */
internal fun smallRowFeelsAsPill(widthDp: Float): Boolean = widthDp >= 200f

/** The small widget's one-cell layout drops the icon when too short for icon and temperature. */
internal fun smallMiniShowsIcon(heightDp: Float): Boolean = heightDp >= 76f
